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
    static final String PATH="/signalk/v1/api/vessels/self/commands/voiceAssistant/command";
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
        HttpURLConnection h=(HttpURLConnection)new URL(url).openConnection(Proxy.NO_PROXY);
        try {
            h.setConnectTimeout(5000);
            h.setReadTimeout(7000);
            h.setUseCaches(false);
            h.setInstanceFollowRedirects(false);
            h.setRequestMethod(method);
            h.setRequestProperty("Accept","application/json");
            if(auth!=null) h.setRequestProperty("Authorization","Bearer "+auth);
            if(body!=null) {
                byte[] bytes=body.toString().getBytes("UTF-8");
                h.setDoOutput(true);
                h.setFixedLengthStreamingMode(bytes.length);
                h.setRequestProperty("Content-Type","application/json");
                try(OutputStream out=h.getOutputStream()){out.write(bytes);}
            }
            int code=h.getResponseCode();
            if(code<200||code>=300) return new JSONObject().put("failure",code);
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

    String run(String host,String command) {
        try {
            if(command==null) {
                prefs.edit().remove("secret").remove("pending").remove("paired").commit();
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
                    prefs.edit().putString("paired",host).putString("pending",href).commit();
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
            JSONObject result=call(host+PATH,"PUT",new JSONObject().put("value",command),token(host));
            if(result.has("failure")) return "PUT HTTP "+result.getInt("failure");
            return "PUT "+result.optString("state","unknown")+" "+result.optInt("statusCode",0)+" • check Node-RED Debug";
        } catch(Exception e) { return "Signal K • "+e.getClass().getSimpleName(); }
    }
}
