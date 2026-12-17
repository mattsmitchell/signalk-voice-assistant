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
    int engine=-1;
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
        sampleOnly=i.getBooleanExtra("sampleOnly",false);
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
            recordSamples=i.getBooleanExtra("record",false);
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
    String grammar() throws Exception {
        SharedPreferences prefs=getSharedPreferences("voice",0);
        String host=prefs.getString("paired","");
        if(!host.isEmpty() && host.equals(prefs.getString("grammarHost","")) && prefs.contains("grammar")) {
            org.json.JSONArray items=new org.json.JSONArray(prefs.getString("grammar","[]"));
            note("Marine • "+items.length()+" phrases • "+prefs.getString("grammarId",""));
            for(String wake:Marine.phrases(false)) items.put(wake);
            return items.toString();
        }
        note("Marine • built-in vocabulary");
        return new org.json.JSONArray(Marine.phrases(true)).toString();
    }
    void capture() {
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
                 Recognizer standard=new Recognizer(model,16000f);
                 Recognizer wake=new Recognizer(model,16000f,new org.json.JSONArray(Marine.phrases(false)).toString());
                 Recognizer marine=new Recognizer(model,16000f,grammar())) {
                if(!running) return;
                mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,
                    AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(64000,AudioRecord.getMinBufferSize(16000,16,2)));
                mic.startRecording();
                SpeechWindow window=new SpeechWindow();
                short[] frame=new short[1600];
                int sequence=0,offset=0;
                short[] sample=new short[64000];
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
                        diagnostics="Mic test • "+offset/1600+" / 40";
                        if(offset<sample.length) continue;
                        clip=sample;
                    } else {
                        clip=window.accept(frame);
                        diagnostics=window.info()+" • clips "+(sequence+(clip==null?0:1));
                    }
                    if(clip==null) continue;
                    status=live?"LIVE • Marine":"Comparing three vocabularies";
                    long end=SystemClock.elapsedRealtime(), start=System.currentTimeMillis()-clip.length/16;
                    Recognizer[] engines={standard,wake,marine};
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
                            .put("decodeMs",ms).put("wakePrefix",Marine.prefix(text)));
                        lines.append(names[k]+" "+ms+" ms • "+(text.isEmpty()?"(empty)":text)+"\\n");
                    }
                    note(lines.toString().replace("\\n","\n")+"Clip "+sequence+" • "+clip.length/16+" ms audio\n");
                    if(live && running) {
                        String line=results.getJSONObject(0).getString("text");
                        long now=SystemClock.elapsedRealtime();
                        String cmd=gate.accept(String.join(",",Marine.phrases(false)).replace(",[unk]",""),line,now,false);
                        if(cmd!=null && cmd.isEmpty()) {
                            follow=now+6000;
                            note("Wake heard • speak now");
                        } else if(cmd!=null) {
                            follow=0;
                            if(cmd.contains("[unk]") || sending) note("Skipped • uncertain or busy");
                            else {
                                String issued=java.time.Instant.now().toString();
                                sending=true;
                                network.execute(()->{
                                    try { if(running) note(new SignalK(getSharedPreferences("voice",0)).run(endpoint,cmd,issued)); }
                                    finally { sending=false; }
                                });
                            }
                        }
                    }
                    if(recordSamples) {
                        try { Samples.save(this,clip,results,start,SystemClock.elapsedRealtime()-end); note("WAV saved"); }
                        catch(Exception ex) { recordSamples=false; note("Recording stopped • "+ex.getMessage()); }
                    }
                    if(sampleOnly) { stopSelf(); break; }
                }
            }
        } catch(Exception | LinkageError ex) {
            if(running) { note("Error • "+ex); stopSelf(); }
        } finally { if(mic!=null) mic.release(); }
    }
}

