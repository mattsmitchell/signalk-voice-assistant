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
    void listen(String action) {
        if (checkSelfPermission(RECORD_AUDIO)!=0) {
            requestPermissions(new String[]{RECORD_AUDIO},1);
            return;
        }
        String phrase = wake.getText().toString().trim();
        String endpoint = url.getText().toString().trim();
        if (phrase.isEmpty()) { wake.setError("Enter a wake phrase"); return; }
        try { if (!endpoint.isEmpty()) endpoint=SignalK.origin(endpoint); } catch(Exception e) {
            url.setError("Use a full HTTP or HTTPS address"); return;
        }
        if(live.isChecked() && (!prefs.contains("secret") || !endpoint.equals(prefs.getString("paired","")))) {
            url.setError("Pair with this server first or turn off live commands"); return;
        }
        prefs.edit().putBoolean("recordSamples",record.isChecked()).putBoolean("shortContext",shortContext.isChecked()).putInt("engine",engine.getSelectedItemPosition()).putString("wake",phrase).putString("server",endpoint).apply();
        startForegroundService(new Intent(this,Listener.class).setAction(action).putExtra("live",live.isChecked()));
    }
    static final java.util.concurrent.ExecutorService pairing=java.util.concurrent.Executors.newSingleThreadExecutor();
    void connect(String action) {
        String host=url.getText().toString().trim();
        if(action!=null) {
            try { SignalK.origin(host); } catch(Exception e) { url.setError("Use server origin only"); return; }
            prefs.edit().putString("server",host).apply();
        }
        Listener.note("Signal K • working…");
        pairing.execute(()->Listener.note(new SignalK(prefs).run(host,action)));
    }
    public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("voice",0);
        ScrollView scroll = new ScrollView(this);
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(48,28,48,28);
        panel.setBackgroundColor(Color.rgb(8,25,42));
        scroll.addView(panel);
        setContentView(scroll);
        label("BOATY    /    OFFLINE VOICE     0.3.2",18);
        state = label("",25);
        level = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        panel.addView(level);
        label("Engine  •  Stop before changing models",15);
        engine=new Spinner(this);
        engine.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,
            new String[]{"Whisper base.en","Whisper tiny.en","Vosk US"}));
        engine.setSelection(prefs.getInt("engine",0));
        panel.addView(engine);
        shortContext=new CheckBox(this);
        shortContext.setText("Short Whisper context (faster trial)");
        shortContext.setChecked(prefs.getBoolean("shortContext",true));
        shortContext.setOnCheckedChangeListener((v,checked)->stopService(new Intent(this,Listener.class)));
        panel.addView(shortContext);
        record=new CheckBox(this);
        record.setText("Record WAV + JSON locally (up to 100 samples)");
        record.setChecked(prefs.getBoolean("recordSamples",false));
        record.setOnCheckedChangeListener((v,checked)->stopService(new Intent(this,Listener.class)));
        panel.addView(record);
        live=new CheckBox(this);
        live.setText("Send live commands on Listen / Talk");
        live.setSaveEnabled(false);
        live.setChecked(Listener.sending);
        live.setOnCheckedChangeListener((v,checked)->stopService(new Intent(this,Listener.class)));
        panel.addView(live);
        LinearLayout row = new LinearLayout(this);
        panel.addView(row);
        button(row,"Listen / save",()->listen("start"));
        button(row,"Talk once",()->listen("talk"));
        button(row,"Stop",()->stopService(new Intent(this,Listener.class)));
        label("Wake phrases  •  Separate alternatives with commas",15);
        wake = field("Wake phrase",prefs.getString("wake","hey bosun, hey boson, hey boatswain, okay sugar shack"));
        label("Signal K server  •  HTTP sends tokens unencrypted. Trusted LAN only.",15);
        url = field("https://…",prefs.getString("server","http://10.10.10.124"));
        LinearLayout controls=new LinearLayout(this);
        panel.addView(controls);
        button(controls,"Request / Check",()->connect(""));
        button(controls,"Probe",()->connect("probe"));
        button(controls,"Forget",()->new AlertDialog.Builder(this).setMessage("Forget local access and stop listening?")
            .setPositiveButton("Forget",(dialog,id)->{stopService(new Intent(this,Listener.class));connect(null);})
            .setNegativeButton("Cancel",null).show());
        LinearLayout exports=new LinearLayout(this);
        panel.addView(exports);
        button(exports,"Export ZIP",()->{
            stopService(new Intent(this,Listener.class));
            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/zip").putExtra(Intent.EXTRA_TITLE,"Boaty-samples.zip");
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
