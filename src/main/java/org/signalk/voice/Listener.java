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
        logText = s.substring(0,Math.min(900,s.length()));
    }
    public int onStartCommand(Intent i,int flags,int id) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("mic","Microphone",NotificationManager.IMPORTANCE_LOW));
        startForeground(1,new Notification.Builder(this,"mic")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Boaty is listening")
            .setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE))
            .build());
        SharedPreferences prefs = getSharedPreferences("voice",0);
        int choice=prefs.getInt("engine",0);
        if(running && engine!=choice) { note("Stop first to switch engines"); return START_NOT_STICKY; }
        engine=choice;
        recordSamples=prefs.getBoolean("recordSamples",false);
        shortContext=prefs.getBoolean("shortContext",true);
        gate=new Gate();
        follow=0;
        generation++;
        sending=live=i.getBooleanExtra("live",false);
        phrase = prefs.getString("wake","hey boaty");
        endpoint = prefs.getString("server","");
        manualUntil = "talk".equals(i.getAction()) ? SystemClock.elapsedRealtime()+15000 : 0;
        if (!running) {
            running = true;
            audio.execute(this::capture);
        } else status = manualUntil > 0 ? "Speak now" : "Listening";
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
    void capture() {
        AudioRecord mic = null;
        try {
            if(engine!=2) { listenWhisper(); return; }
            status = "Loading English model…";
            File dir = new File(getFilesDir(),"english015");
            File ready = new File(getFilesDir(),"ready015");
            if (!ready.exists()) {
                copy("model",dir);
                ready.createNewFile();
            }
            try (Model model=new Model(dir.getPath()); Recognizer rec=new Recognizer(model,16000f)) {
                if (!running) return;
                mic = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,
                    AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(32000,AudioRecord.getMinBufferSize(16000,16,2)));
                mic.startRecording();
                short[] buf = new short[1600];
                short[] segment=new short[240000];
                int used=0;
                long processing=0, started=System.currentTimeMillis();
                boolean overflow=false;

                while (running) {
                    int n = mic.read(buf,0,buf.length);
                    if (!running) break;
                    if (n<=0) throw new IOException("Microphone error "+n);
                    int max=0;
                    for(int j=0;j<n;j++) max=Math.max(max,Math.abs((int)buf[j]));
                    peak=Math.min(100,max/80);
                    long now=SystemClock.elapsedRealtime();
                    status = "Vosk"+(live?" • live":" • preview")+(now<Math.max(follow,manualUntil) ? " • speak now" : " • listening");
                    if(recordSamples) {
                        if(used+n<=segment.length && !overflow) {
                            System.arraycopy(buf,0,segment,used,n); used+=n;
                        } else overflow=true;
                    }
                    long begin=SystemClock.elapsedRealtime();
                    boolean complete=rec.acceptWaveForm(buf,n);
                    processing+=SystemClock.elapsedRealtime()-begin;
                    if (!complete) continue;
                    long decode=SystemClock.elapsedRealtime();
                    String words=new JSONObject(rec.getResult()).optString("text","").trim();
                    processing+=SystemClock.elapsedRealtime()-decode;
                    note("Vosk "+processing+" ms • Heard   "+words);
                    if(recordSamples && !overflow && used>0 && !words.isEmpty())
                        saveSample("Vosk",segment,used,words,processing,processing,started);
                    used=0; processing=0; overflow=false; started=System.currentTimeMillis();
                    if (words.isEmpty()) continue;
                    heard(words,now,generation,0);
                }
            }
        } catch (Exception | LinkageError e) {
            if (running) { note("Error   "+e); stopSelf(); }
        } finally {
            if (mic!=null) mic.release();
        }
    }

    void saveSample(String name,short[] pcm,int n,String words,long decode,long latency,long wall) {
        try { Samples.save(this,name,pcm,n,words,decode,latency,wall); }
        catch(Exception e) { recordSamples=false; note("Recording stopped • "+e.getMessage()); }
    }
    static boolean repeated(String s) {
        String[] w=s.toLowerCase(java.util.Locale.US).split("\\s+");
        if(w.length<6) return false;
        for(int i=0;i+5<w.length;i++)
            if(w[i].equals(w[i+2]) && w[i].equals(w[i+4]) &&
               w[i+1].equals(w[i+3]) && w[i+1].equals(w[i+5])) return true;
        return false;
    }
    void heard(String words,long now,int session,long ms) {
        if(!running || generation!=session || words.isEmpty()) return;
        if(engine!=2) note("Whisper "+ms+" ms • Heard   "+words);
        String cleaned=words.replaceAll("[.,!?;:…—]+"," ").trim();
        if(cleaned.isEmpty()) return;
        if(words.length()>600 || repeated(cleaned)) { note("Repeated transcript ignored"); return; }
        if(ms>12000) { note("Too slow • ignored"); return; }
        String command=gate.accept(phrase,cleaned,now,now<manualUntil);
        if(command==null) return;
        manualUntil=follow=0;
        if(command.isEmpty()) { follow=now+6000; note("Wake phrase heard"); return; }
        String url=endpoint;
        boolean send=live && !url.isEmpty() && getSharedPreferences("voice",0).contains("secret");
        note((send?"Command   ":"Preview   ")+command);
        if(!send) return;
        String issued=java.time.Instant.now().minusMillis(ms).toString();
        network.execute(()->{
            if(running && generation==session && live)
                note(new SignalK(getSharedPreferences("voice",0)).run(url,command,issued));
        });
    }

    void listenWhisper() throws Exception {
        String model=engine==0?"base.en":"tiny.en";
        status="Loading "+model;
        File file=new File(getFilesDir(),model+".bin");
        if(!file.exists()) {
            File tmp=new File(getFilesDir(),"model.tmp");
            copy(model+".bin",tmp);
            if(!tmp.renameTo(file)) throw new IOException("Model install failed");
        }
        if(!running) return;
        try(Whisper w=new Whisper(file.getPath())) {
            AudioRecord mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,
                AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,
                Math.max(32000,AudioRecord.getMinBufferSize(16000,16,2)));
            ExecutorService worker=Executors.newSingleThreadExecutor();
            try {
                mic.startRecording();
                short[] frame=new short[1600];
                SpeechWindow window=new SpeechWindow();
                Future<?> job=null;
                int session=generation;
                while(running) {
                    int n=mic.read(frame,0,frame.length,AudioRecord.READ_BLOCKING);
                    if(n!=frame.length) throw new IOException("Audio read "+n);
                    if(session!=generation) { window=new SpeechWindow(); session=generation; }
                    int max=0;
                    for(short v:frame) max=Math.max(max,Math.abs((int)v));
                    peak=Math.min(100,max/80);
                    long now=SystemClock.elapsedRealtime();
                    if(job!=null && job.isDone()) { job.get(); job=null; }
                    status=model+(live?" • live":" • preview")+(job!=null?" • decoding":
                        now<Math.max(follow,manualUntil)?" • speak now":" • listening");
                    short[] clip=window.accept(frame);
                    if(clip==null) continue;
                    if(job!=null) { note("Busy • speech skipped"); continue; }
                    int ticket=session;
                    job=worker.submit(()->{
                        String text=w.transcribe(clip,shortContext);
                        long ms=SystemClock.elapsedRealtime()-now;
                        if(recordSamples) saveSample("Whisper "+model,clip,clip.length,text,ms,ms,System.currentTimeMillis()-ms-clip.length/16);
                        heard(text,now,ticket,ms);
                    });
                }
            } finally {
                mic.release();
                worker.shutdown();
                while(!worker.awaitTermination(1,TimeUnit.SECONDS)) {}
            }
        }
    }
}
