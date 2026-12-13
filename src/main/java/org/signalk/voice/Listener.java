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
    volatile boolean running;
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
        running = false;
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
                Gate gate = new Gate();
                long follow = 0;
                while (running) {
                    int n = mic.read(buf,0,buf.length);
                    if (!running) break;
                    if (n<=0) throw new IOException("Microphone error "+n);
                    int max=0;
                    for(int j=0;j<n;j++) max=Math.max(max,Math.abs((int)buf[j]));
                    peak=Math.min(100,max/80);
                    long now=SystemClock.elapsedRealtime();
                    status = now<Math.max(follow,manualUntil) ? "Speak now" : "Listening for "+phrase;
                    if (!rec.acceptWaveForm(buf,n)) continue;
                    String words=new JSONObject(rec.getResult()).optString("text","").trim();
                    if (words.isEmpty()) continue;
                    String command=gate.accept(phrase,words,now,now<manualUntil);
                    note("Heard   "+words);
                    if (command==null) continue;
                    manualUntil=0;
                    follow=0;
                    if (command.isEmpty()) { follow=now+6000; note("Wake phrase heard"); continue; }
                    note("Command   "+command);
                    String url=endpoint;
                    String issued=java.time.Instant.now().toString();
                    if (running && !url.isEmpty()) network.execute(()->note(new SignalK(getSharedPreferences("voice",0)).run(url,command,issued)));
                }
            }
        } catch (Exception | LinkageError e) {
            if (running) { note("Error   "+e); stopSelf(); }
        } finally {
            if (mic!=null) mic.release();
        }
    }
}
