package org.signalk.voice;

import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.*;
import java.net.*;
import java.util.UUID;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;

final class SignalK {
    static final String PATH="/signalk/v1/api/vessels/self/voice/command";
    static final String KEY="boaty.device";
    private final SharedPreferences prefs;

    SignalK(SharedPreferences p) { prefs=p; }

    static String origin(String raw) {
        URI u=URI.create(raw.trim());
        String scheme=u.getScheme();
        if (!("https".equals(scheme)||"http".equals(scheme)) || u.getHost()==null ||
            u.getRawUserInfo()!=null || u.getRawQuery()!=null || u.getRawFragment()!=null ||
            !u.getPath().matches("/?") || u.getPort()>65535 || u.getPort()==0)
            throw new IllegalArgumentException();
        return scheme+"://"+u.getRawAuthority();
    }

    private static SecretKey key() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(KEY)) return (SecretKey)ks.getKey(KEY,null);
        KeyGenerator gen=KeyGenerator.getInstance("AES","AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes("GCM").setEncryptionPaddings("NoPadding").build());
        return gen.generateKey();
    }

    private void save(String host,String token) throws Exception {
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE,key());
        c.updateAAD(host.getBytes("UTF-8"));
        String secret=Base64.encodeToString(c.getIV(),2)+"."+Base64.encodeToString(c.doFinal(token.getBytes("UTF-8")),2);
        if(!prefs.edit().putString("secret",secret).remove("pending").commit()) throw new IOException();
    }

    private String token(String host) throws Exception {
        String[] parts=prefs.getString("secret","").split("[.]");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(parts[0],2)));
        c.updateAAD(host.getBytes("UTF-8"));
        return new String(c.doFinal(Base64.decode(parts[1],2)),"UTF-8");
    }

    static JSONObject call(String url,String method,JSONObject body,String auth) throws Exception {
        return call(url,method,body,auth,null);
    }
    static JSONObject call(String url,String method,JSONObject body,String auth,short[] pcm) throws Exception {
        HttpURLConnection h=(HttpURLConnection)new URL(url).openConnection(Proxy.NO_PROXY);
        try {
            h.setConnectTimeout(5000);
            h.setReadTimeout(pcm==null?7000:120000);
            h.setUseCaches(false);
            h.setInstanceFollowRedirects(false);
            h.setRequestMethod(method);
            h.setRequestProperty("Accept","application/json");
            if(auth!=null) h.setRequestProperty("Authorization","Bearer "+auth);
            if(pcm!=null) {
                String boundary="boaty-"+UUID.randomUUID();
                String part="--"+boundary+"\r\nContent-Disposition: form-data; name=";
                byte[] head=(part+"\"command\"\r\n\r\n"+body.toString()+"\r\n"+part+
                    "\"audio\"; filename=\"command.wav\"\r\nContent-Type: audio/wav\r\n\r\n").getBytes("UTF-8");
                byte[] tail=("\r\n--"+boundary+"--\r\n").getBytes("US-ASCII");
                h.setDoOutput(true);
                h.setFixedLengthStreamingMode(head.length+44+pcm.length*2+tail.length);
                h.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);
                try(OutputStream out=h.getOutputStream()){
                    out.write(head);
                    Samples.writeWav(out,pcm);
                    out.write(tail);
                }
            } else if(body!=null) {
                byte[] bytes=body.toString().getBytes("UTF-8");
                h.setDoOutput(true);
                h.setFixedLengthStreamingMode(bytes.length);
                h.setRequestProperty("Content-Type","application/json");
                try(OutputStream out=h.getOutputStream()){out.write(bytes);}
            }
            int code=h.getResponseCode();
            if(code<200||code>=300) {
                JSONObject error = new JSONObject().put("failure",code);
                try(InputStream in=h.getErrorStream()){
                    if(in!=null) {
                        byte[] buf=new byte[4096];
                        int count=0,n;
                        while(count<buf.length && (n=in.read(buf,count,buf.length-count))>0) count+=n;
                        String reason=new JSONObject(new String(buf,0,count,"UTF-8")).optString("message","");
                        error.put("message",reason.substring(0,Math.min(240,reason.length())));
                    }
                } catch(Exception ignored) {}
                return error;
            }
            ByteArrayOutputStream data=new ByteArrayOutputStream();
            try(InputStream in=h.getInputStream()){
                byte[] b=new byte[2048];
                for(int n;(n=in.read(b))!=-1;){
                    if(data.size()+n>65536) throw new IOException();
                    data.write(b,0,n);
                }
            }
            return new JSONObject(data.toString("UTF-8"));
        } finally {h.disconnect();}
    }

    String reloadVocabulary(String raw) {
        try {
            String host=origin(raw);
            if(!host.equals(prefs.getString("paired","")) || !prefs.contains("secret"))
                return "Pair this server first";
            JSONObject obj=call(host+"/plugins/signalk-voice-commands/vocabulary","GET",null,token(host));
            if(obj.has("failure")) return "Vocabulary HTTP "+obj.getInt("failure")+" • previous list retained";
            org.json.JSONArray items=obj.getJSONArray("phrases");
            org.json.JSONArray wake=obj.optJSONArray("wake");
            if(wake!=null){
                if(wake.length()<1||wake.length()>30)throw new IOException();
                for(int j=0;j<wake.length();j++)
                    if(!wake.getString(j).matches("[a-z][a-z ']{1,59}"))throw new IOException();
            }
            String rev=obj.getString("revision");
            if(obj.getInt("schema")!=1 || !rev.matches("[a-f0-9]{12}") || items.length()<1 || items.length()>1800)
                throw new IOException();
            for(int i=0;i<items.length();i++)
                if(!items.getString(i).matches("[a-z][a-z ']{0,119}")) throw new IOException();
            if(!host.equals(prefs.getString("paired","")) || !prefs.contains("secret")) return "Pairing changed";
            prefs.edit().putLong("checked",System.currentTimeMillis()).putInt("aisCount",obj.optInt("aisCount",-1)).apply();
            if(rev.equals(prefs.getString("grammarId","")) && host.equals(prefs.getString("grammarHost","")))
                return "Vocabulary unchanged";
            if(!prefs.edit().putLong("updated",System.currentTimeMillis()).putString("wakeList",wake==null?null:wake.toString()).putString("grammarHost",host).putString("grammar",items.toString())
                .putString("grammarId",rev).commit()) return "Vocabulary storage failed";
            return "Saved "+items.length()+" phrases • "+rev+" • ready when idle";
        } catch(Exception e) { return "Reload failed • previous list retained • "+e.getClass().getSimpleName(); }
    }

    String run(String host,String command) {
        return run(host,command,java.time.Instant.now().toString());
    }

    String run(String host,String command,String issued) {
        return run(host,command,issued,null,0,"","");
    }
    String run(String host,String command,String issued,short[] pcm,long decode,String revision,String missing) {
        try {
            if(command==null) {
                prefs.edit().remove("upload").remove("grammarHost").remove("grammar").remove("grammarId").remove("voiceDevice").remove("secret").remove("pending").remove("paired").commit();
                return "Forgot local access. Revoke old device in Signal K.";
            }
            host=origin(host);
            if(!host.equals(prefs.getString("paired",host))) return "Forget old server first";
            if(command.isEmpty()) {
                if(prefs.contains("secret")) return "Already paired • tap Probe";
                String href=prefs.getString("pending","");
                if(href.isEmpty()) {
                    String id=UUID.randomUUID().toString();
                    JSONObject req=new JSONObject().put("clientId",id).put("permissions","readwrite")
                        .put("description","Boaty Android "+id.substring(0,6));
                    JSONObject response=call(host+"/signalk/v1/access/requests","POST",req,null);
                    if(response.has("failure")) return "Request HTTP "+response.getInt("failure");
                    href=response.getString("href");
                    if(!href.matches("/signalk/v1/(access/)?requests/[a-zA-Z0-9-]+")) return "Unexpected approval path";
                    prefs.edit().putString("paired",host).putString("voiceDevice",id).putString("pending",href).commit();
                    return "Approve Boaty Android "+id.substring(0,6)+" in Signal K, then tap Check";
                }
                JSONObject reply=call(host+href,"GET",null,null);
                if(reply.has("failure")) return "Check HTTP "+reply.getInt("failure")+" • if expired, forget and retry";
                if("PENDING".equals(reply.optString("state"))) return "Awaiting approval • tap Check after approval";
                JSONObject access=reply.optJSONObject("accessRequest");
                if(access==null) access=reply;
                if(!access.has("token")||access.isNull("token")||access.optString("token").isEmpty())
                    return "No grant • forget and retry";
                save(host,access.getString("token"));
                return "Paired • tap Probe";
            }
            if(!prefs.contains("secret")) return "Local only • request access first";
            String device=prefs.getString("voiceDevice",null);
            if(device==null){
                device="boaty-"+UUID.randomUUID();
                if(!prefs.edit().putString("voiceDevice",device).commit()) return "Cannot save device ID";
            }
            JSONObject value=new JSONObject().put("id",UUID.randomUUID().toString())
                .put("text",command.contains("[unk]")?"boaty recognition failure":command).put("deviceId",device).put("issuedAt",issued);
            String auth=token(host);
            JSONObject result;
            if(pcm==null)result=call(host+PATH,"PUT",new JSONObject().put("value",value),auth);
            else {
                if(!prefs.getBoolean("upload",false))return "Audio disabled";
                value.put("text",command).put("decodeMs",decode).put("revision",revision);
                if(!missing.isEmpty())value.put("unsupported",new org.json.JSONArray(missing));
                result=call(host+"/plugins/signalk-voice-commands/audio","POST",value,auth,pcm);
            }
            String request=result.optString("requestId","");
            for(int i=0;i<170 && "PENDING".equals(result.optString("state"));i++){
                if(!request.matches("[a-zA-Z0-9-]+")) break;
                Thread.sleep(650);
                result=call(host+"/signalk/v1/requests/"+request,"GET",null,auth);
            }
            int code=result.optInt("failure",result.optInt("statusCode",0));
            return "Response   "+code+" "+result.optString("state","")+" "+result.optString("message","");
        } catch(Exception e) { return "Signal K • "+e.getClass().getSimpleName(); }
    }
}
