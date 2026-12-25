package org.signalk.voice;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import org.json.JSONObject;
import org.vosk.*;

public class Listener extends Service {
    static volatile String status = "Stopped", logText = "";
    static volatile int peak;
    static final ExecutorService audio = Executors.newSingleThreadExecutor();
    final ExecutorService network = Executors.newSingleThreadExecutor();
    static volatile boolean sending;
    volatile boolean running, live;
    static volatile String diagnostics=""; boolean sampleOnly;
    static volatile boolean manual;
    static volatile String refreshInfo="";
    static volatile int guidedDone=-1;
    int guide=-1;
    volatile boolean fetching;
    volatile long nextCheck;
    String loaded="";
    void checkVocabulary(SharedPreferences prefs,long now) {
        if(sampleOnly || fetching || (!manual && now<nextCheck))return;
        if(!manual && !prefs.getBoolean("auto",true))return;
        String host=prefs.getString("paired","");
        if(host.isEmpty()||!prefs.contains("secret"))return;
        manual=false;
        fetching=true;
        refreshInfo="Checking vocabulary";
        Main.pairing.execute(()->{
            try {
                String msg=new SignalK(prefs).reloadVocabulary(host);
                boolean ok=msg.startsWith("Saved")||msg.contains("unchanged");
                nextCheck=SystemClock.elapsedRealtime()+(ok?prefs.getInt("minutes",5)*60000L:60000L);
                refreshInfo=msg+" • AIS "+prefs.getInt("aisCount",0)+" • checked "+java.time.LocalTime.now().withNano(0);
            } finally {fetching=false;}
        });
    }
    boolean shortContext, recordSamples;
    volatile int generation;
    volatile Gate gate=new Gate();
    volatile long follow;
    volatile long manualUntil;
    volatile String phrase, endpoint;
    public IBinder onBind(Intent i) { return null; }
    static synchronized void note(String line) {
        String s = line + "\n" + logText;
        logText = s.substring(0,Math.min(5000,s.length()));
    }
    public int onStartCommand(Intent i,int flags,int id) {
        if(running) return START_NOT_STICKY;
        guide=i.getIntExtra("guide",-1);
        sampleOnly=guide>=0 || i.getBooleanExtra("sampleOnly",false);
        live=!sampleOnly && i.getBooleanExtra("live",false);
        endpoint=i.getStringExtra("host");
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("mic","Microphone",NotificationManager.IMPORTANCE_LOW));
        startForeground(1,new Notification.Builder(this,"mic")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(live?"Boaty Marine • LIVE":"Boaty Marine • preview")
            .setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE))
            .build());
        if(!running) {
            recordSamples=guide>=0 || i.getBooleanExtra("record",false);
            running=true;
            audio.execute(this::capture);
        }
        return START_NOT_STICKY;
    }
    public void onDestroy() {
        running = sending = false;
        network.shutdownNow();
        status = "Stopped";
        peak = 0;
        super.onDestroy();
    }
    void copy(String name,File out) throws IOException {
        String[] children = getAssets().list(name);
        if (children != null && children.length > 0) {
            out.mkdirs();
            for (String child:children) copy(name+"/"+child,new File(out,child));
        } else {
            try (InputStream in=getAssets().open(name); OutputStream dest=new FileOutputStream(out)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n=in.read(buf))>0) dest.write(buf,0,n);
            }
        }
    }
    static class Pair implements AutoCloseable {
        final Recognizer wake,marine;
        final String revision,choices,unsupported;
        static String missing(Model model,org.json.JSONArray items) {
            try {
                Object obj=model;
                if(!(obj instanceof com.sun.jna.PointerType))return "";
                com.sun.jna.Function lookup=com.sun.jna.NativeLibrary.getInstance("vosk").getFunction("vosk_model_find_word");
                java.util.TreeSet<String> words=new java.util.TreeSet<>();
                for(int i=0;i<items.length();i++)
                    for(String word:items.optString(i).split(" "))if(word.matches("[a-z']{1,32}"))words.add(word);
                org.json.JSONArray absent=new org.json.JSONArray();
                for(String word:words)if(lookup.invokeInt(new Object[]{((com.sun.jna.PointerType)obj).getPointer(),word})<0){
                    absent.put(word);
                    if(absent.length()>=100)break;
                }
                return absent.toString();
            }catch(Exception|LinkageError unavailable){return "";}
        }
        Pair(Model model,SharedPreferences prefs,boolean useSaved) throws Exception {
            java.util.Map<String,?> snapshot=prefs.getAll();
            boolean cached=useSaved && snapshot.containsKey("paired") && snapshot.get("paired").equals(snapshot.get("grammarHost")) && snapshot.containsKey("grammar");
            revision=cached?(String)snapshot.get("grammarId"):"";
            org.json.JSONArray list=cached && snapshot.containsKey("wakeList")?
                new org.json.JSONArray((String)snapshot.get("wakeList")):new org.json.JSONArray(Marine.phrases(false));
            java.util.ArrayList<String> names=new java.util.ArrayList<>();
            for(int i=0;i<list.length();i++)if(!list.getString(i).equals("[unk]"))names.add(list.getString(i));
            choices=String.join(",",names);
            org.json.JSONArray items=cached?new org.json.JSONArray((String)snapshot.get("grammar")):new org.json.JSONArray(Marine.phrases(true));
            int size=items.length();
            unsupported=missing(model,items);
            names.add("[unk]");
            if(cached)for(String name:names)items.put(name);
            wake=new Recognizer(model,16000f,new org.json.JSONArray(names).toString());
            try {marine=new Recognizer(model,16000f,items.toString());}
            catch(Exception e){wake.close();throw e;}
            note("Marine • "+size+" phrases • "+(cached?revision:"built-in")+" • wake: "+choices);
        }
        String prefix(String line) {
            String best="";
            for(String s:choices.split(","))if(s.length()>best.length() && (line.equals(s)||line.startsWith(s+" ")))best=s;
            return best;
        }
        public void close(){wake.close();marine.close();}
    }
    void capture() {
        SharedPreferences prefs=getSharedPreferences("voice",0);
        AudioRecord mic = null;
        try {
            status = "Loading English model…";
            File dir = new File(getFilesDir(),"english015");
            File ready = new File(getFilesDir(),"ready015");
            if (!ready.exists()) {
                copy("model",dir);
                ready.createNewFile();
            }
            try (Model model=new Model(dir.getPath());
                 Recognizer standard=new Recognizer(model,16000f)) {
                Pair pair;
                try { pair=new Pair(model,prefs,true); }
                catch(Exception bad){pair=new Pair(model,prefs,false);}
                loaded=pair.revision;
                try {
                long idle=SystemClock.elapsedRealtime();
                if(!running) return;
                mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,
                    AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(64000,AudioRecord.getMinBufferSize(16000,16,2)));
                mic.startRecording();
                SpeechWindow window=new SpeechWindow();
                short[] frame=new short[1600];
                int sequence=0,offset=0;
                short[] sample=new short[guide>=0?96000:64000];
                while(running) {
                    status=live?(SystemClock.elapsedRealtime()<follow?"LIVE • Speak now":"LIVE • Listening for wake phrase"):recordSamples?"Listening • recording":"Listening • preview";
                    int n=mic.read(frame,0,frame.length,AudioRecord.READ_BLOCKING);
                    if(!running) break;
                    if(n!=frame.length) throw new IOException("Audio read "+n);
                    int max=0;
                    for(short v:frame) max=Math.max(max,Math.abs((int)v));
                    peak=Math.min(100,max/80);
                    short[] clip;
                    if(sampleOnly) {
                        System.arraycopy(frame,0,sample,offset,n);
                        offset+=n;
                        diagnostics="Speak now • "+offset/1600+" / "+sample.length/1600;
                        if(offset<sample.length) continue;
                        clip=sample;
                    } else {
                        clip=window.accept(frame);
                        diagnostics=window.info()+" • clips "+(sequence+(clip==null?0:1));
                    }
                    long tick=SystemClock.elapsedRealtime();
                    checkVocabulary(prefs,tick);
                    String pending=prefs.getString("grammarId","");
                    if(sending || tick<follow || clip!=null || !window.info().startsWith("Waiting")) idle=tick;
                    if(!sampleOnly && !pending.equals(loaded)) {
                        diagnostics+=" • update pending";
                        if(tick-idle>=10000 && running) {
                            try {
                                Pair replacement=new Pair(model,prefs,true);
                                Pair previous=pair;
                                pair=replacement;
                                loaded=pair.revision; gate=new Gate();
                                previous.close();
                                note("Applied vocabulary "+loaded);
                            } catch(Exception ex){ note("Keeping previous recognizer"); }
                            idle=tick;
                        }
                    }
                    if(clip==null) continue;
                    status=live?"LIVE • Marine":"Comparing three vocabularies";
                    long end=SystemClock.elapsedRealtime(), start=System.currentTimeMillis()-clip.length/16;
                    Recognizer[] engines={standard,pair.wake,pair.marine};
                    String[] names={"Vosk Standard","Vosk Wake","Vosk Marine"};
                    org.json.JSONArray results=new org.json.JSONArray();
                    StringBuilder lines=new StringBuilder();
                    sequence++;
                    for(int k=live?2:0;k<3;k++) {
                        long t=SystemClock.elapsedRealtimeNanos();
                        Recognizer rec=engines[k];
                        StringBuilder words=new StringBuilder();
                        short[] block=new short[1600];
                        for(int off=0;off<clip.length;off+=block.length) {
                            System.arraycopy(clip,off,block,0,block.length);
                            if(rec.acceptWaveForm(block,block.length))
                                words.append(new JSONObject(rec.getResult()).optString("text")).append(" ");
                        }
                        words.append(new JSONObject(rec.getFinalResult()).optString("text"));
                        long ms=(SystemClock.elapsedRealtimeNanos()-t)/1000000;
                        String text=words.toString().trim();
                        results.put(new JSONObject().put("engine",names[k]).put("text",text)
                            .put("decodeMs",ms).put("wakePrefix",pair.prefix(text)));
                        lines.append(names[k]+" "+ms+" ms • "+(text.isEmpty()?"(empty)":text)+"\\n");
                    }
                    note(lines.toString().replace("\\n","\n")+"Clip "+sequence+" • "+clip.length/16+" ms audio\n");
                    if(live && running) {
                        String line=results.getJSONObject(0).getString("text");
                        long now=SystemClock.elapsedRealtime();
                        String cmd=gate.accept(pair.choices,line,now,false);
                        if(cmd!=null && cmd.isEmpty()) {
                            follow=now+6000;
                            note("Wake heard • speak now");
                        } else if(cmd!=null) {
                            follow=0;
                            if(sending) note("Skipped • uncertain or busy");
                            else {
                                String issued=java.time.Instant.now().toString();
                                final short[] wav=getSharedPreferences("voice",0).getBoolean("upload",false)?clip:null;
                                final long decode=results.getJSONObject(0).getLong("decodeMs");
                                final String revision=loaded, missing=pair.unsupported;
                                sending=true;
                                network.execute(()->{
                                    try { if(running) note(new SignalK(getSharedPreferences("voice",0)).run(endpoint,cmd,issued,wav,decode,revision,missing)); }
                                    finally { sending=false; }
                                });
                            }
                        }
                    }
                    if(recordSamples) {
                        try { Samples.save(this,clip,results,start,SystemClock.elapsedRealtime()-end,guide>=0?Guide.prompt(guide):null,loaded); if(guide>=0) guidedDone=guide; note("WAV saved"); }
                        catch(Exception ex) { recordSamples=false; note("Recording stopped • "+ex.getMessage()); }
                    }
                    if(sampleOnly) { stopSelf(); break; }
                }
                } finally { pair.close(); }
            }
        } catch(Exception | LinkageError ex) {
            if(running) { note("Error • "+ex); stopSelf(); }
        } finally { if(mic!=null) mic.release(); }
    }
}
