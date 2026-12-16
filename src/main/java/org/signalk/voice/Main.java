package org.signalk.voice;

import android.app.*;
import android.os.*;
import android.widget.*;
import android.content.*;
import android.view.*;
import android.graphics.Color;
import static android.Manifest.permission.RECORD_AUDIO;

public class Main extends Activity {
    LinearLayout panel;
    SharedPreferences prefs;
    EditText wake, url;
    Spinner engine;
    CheckBox live, shortContext, record;
    TextView state, history;
    ProgressBar level;
    final Handler ui = new Handler(Looper.getMainLooper());
    final Runnable refresh = new Runnable() {
        public void run() {
            state.setText(Listener.status);
            history.setText(Listener.logText);
            level.setProgress(Listener.peak);
            ui.postDelayed(this,150);
        }
    };
    TextView label(String s,int size) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(size);
        v.setTextColor(Color.rgb(109,229,208));
        panel.addView(v);
        return v;
    }
    EditText field(String name,String value) {
        EditText e = new EditText(this);
        e.setSingleLine();
        e.setHint(name);
        e.setText(value);
        panel.addView(e);
        return e;
    }
    void button(LinearLayout row,String title,Runnable action) {
        Button b = new Button(this);
        b.setText(title);
        b.setOnClickListener(v -> action.run());
        row.addView(b,new LinearLayout.LayoutParams(0,-2,1));
    }
    static final java.util.concurrent.ExecutorService pairing=java.util.concurrent.Executors.newSingleThreadExecutor();
    public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("voice",0);
        ScrollView scroll = new ScrollView(this);
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(48,28,48,28);
        panel.setBackgroundColor(Color.rgb(8,25,42));
        scroll.setFillViewport(true); scroll.addView(panel);
        setContentView(scroll);
        label("BOATY    /    MARINE TEST     0.4.0",18);
        state = label("",25);
        level = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        panel.addView(level);
        label("Offline comparison • no Signal K commands",16);
        label("Hey, Okay or Hello + Bosun, Boatswain or Sugar Shack",15);
        record=new CheckBox(this);
        record.setText("Save WAV + three transcripts locally (100 clips max)");
        record.setOnCheckedChangeListener((v,checked)->stopService(new Intent(this,Listener.class)));
        panel.addView(record);
        LinearLayout row=new LinearLayout(this);
        panel.addView(row);
        button(row,"Listen",()->{
            if(checkSelfPermission(RECORD_AUDIO)!=0) { requestPermissions(new String[]{RECORD_AUDIO},1); return; }
            startForegroundService(new Intent(this,Listener.class).putExtra("record",record.isChecked()));
        });
        button(row,"Stop",()->stopService(new Intent(this,Listener.class)));
        label("Say one phrase, then wait for all three results. Stop before exporting.",15);
        LinearLayout exports=new LinearLayout(this);
        panel.addView(exports);
        button(exports,"Export ZIP",()->{
            stopService(new Intent(this,Listener.class));
            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/zip").putExtra(Intent.EXTRA_TITLE,"Boaty-Marine.zip");
            startActivityForResult(i,42);
        });
        button(exports,"Clear samples",()->new AlertDialog.Builder(this)
            .setMessage("Delete all locally recorded samples?")
            .setPositiveButton("Delete",(d,w)->{stopService(new Intent(this,Listener.class)); Samples.clear(this);})
            .setNegativeButton("Cancel",null).show());
        history = label("",19);
        if (checkSelfPermission(RECORD_AUDIO)!=0) requestPermissions(new String[]{RECORD_AUDIO},1);
    }
    protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==42 && result==RESULT_OK && data!=null && data.getData()!=null) {
            pairing.execute(()->{
                try { Samples.export(this,data.getData()); Listener.note("ZIP exported"); }
                catch(Exception e) { Listener.note("Export failed • "+e.getMessage()); }
            });
        }
    }
    protected void onResume() { super.onResume(); ui.post(refresh); }
    protected void onPause() { ui.removeCallbacks(refresh); super.onPause(); }
}
