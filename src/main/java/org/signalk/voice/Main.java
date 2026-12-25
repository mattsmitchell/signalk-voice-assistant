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
    TextView state, history, prompt;
    int step=0;
    void showStep() {
        prompt.setText(step>=Guide.items.length?"Complete • Export ZIP":(step+1)+" / 50 • "+Guide.prompt(step));
    }
    ProgressBar level;
    final Handler ui = new Handler(Looper.getMainLooper());
    final Runnable refresh = new Runnable() {
        public void run() {
            state.setText(Listener.status+"\n"+Listener.diagnostics+"\n"+Listener.refreshInfo);
            if(Listener.guidedDone>=0){step=Listener.guidedDone+1;Listener.guidedDone=-1;showStep();}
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
        scroll.setFillViewport(true); scroll.addView(panel);
        setContentView(scroll);
        label("BOATY    /    AUDIO TRIAL     0.6.0",18);
        state = label("",25);
        level = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        panel.addView(level);
        live=new CheckBox(this);
        live.setText("Live Marine commands • can operate equipment");
        live.setOnCheckedChangeListener((v,c)->stopService(new Intent(this,Listener.class)));
        panel.addView(live);
        CheckBox upload=new CheckBox(this);
        upload.setText("Send live command WAV to Signal K • may be forwarded to Groq • HTTP is unencrypted");
        upload.setChecked(prefs.getBoolean("upload",false));
        upload.setOnCheckedChangeListener((v,c)->{
            stopService(new Intent(this,Listener.class));
            prefs.edit().putBoolean("upload",c).apply();
        });
        panel.addView(upload);
        label("Signal K server  •  HTTP sends tokens unencrypted. Trusted LAN only.",15);
        url = field("https://…",prefs.getString("server","http://10.10.10.124"));
        LinearLayout controls=new LinearLayout(this);
        panel.addView(controls);
        button(controls,"Request / Check",()->connect(""));
        button(controls,"Probe",()->connect("probe"));
        button(controls,"Forget",()->new AlertDialog.Builder(this).setMessage("Forget local access and stop listening?")
            .setPositiveButton("Forget",(dialog,id)->{stopService(new Intent(this,Listener.class));connect(null);})
            .setNegativeButton("Cancel",null).show());

        label("Wake phrases from Signal K • see log after Listen",15);
        LinearLayout vocab=new LinearLayout(this);
        panel.addView(vocab);
        button(vocab,"Reload vocabulary",()->{
            if(!Listener.status.equals("Stopped")) {Listener.manual=true;Listener.note("Refresh requested");return;}
            String host=url.getText().toString().trim();
            Listener.note("Fetching vocabulary…");
            pairing.execute(()->Listener.note(new SignalK(prefs).reloadVocabulary(host)));
        });
        CheckBox auto=new CheckBox(this);
        button(vocab,"Use built-in",()->{
            auto.setChecked(false); Listener.manual=false;
            stopService(new Intent(this,Listener.class));
            pairing.execute(()->{
                prefs.edit().remove("grammar").remove("grammarHost").remove("grammarId").apply();
                Listener.note("Built-in vocabulary • tap Listen");
            });
        });
        auto.setText("Auto refresh while listening • minutes below");
        auto.setChecked(prefs.getBoolean("auto",true));
        auto.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean("auto",on).apply();if(on)Listener.manual=true;});
        panel.addView(auto);
        EditText minutes=field("Refresh minutes (1–60)",String.valueOf(prefs.getInt("minutes",5)));
        minutes.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        minutes.setOnFocusChangeListener((v,focus)->{
            if(!focus)try{int m=Math.max(1,Math.min(60,Integer.parseInt(minutes.getText().toString())));
                prefs.edit().putInt("minutes",m).apply();minutes.setText(""+m);
            }catch(Exception e){minutes.setText("5");}
        });
        record=new CheckBox(this);
        record.setText("Save WAV + results locally (100 clips max)");
        record.setOnCheckedChangeListener((v,checked)->stopService(new Intent(this,Listener.class)));
        panel.addView(record);
        LinearLayout row=new LinearLayout(this);
        panel.addView(row);
        button(row,"Listen",()->{
            if(checkSelfPermission(RECORD_AUDIO)!=0) { requestPermissions(new String[]{RECORD_AUDIO},1); return; }
            String host=url.getText().toString().trim();
            if(live.isChecked() && (!prefs.contains("secret") || !host.replaceFirst("/$","").equals(prefs.getString("paired","")))){
                Listener.note("Pair this server first"); return;
            }
            startForegroundService(new Intent(this,Listener.class).putExtra("live",live.isChecked()).putExtra("host",host).putExtra("record",record.isChecked()));
        });
        button(row,"4s mic test",()->{
            if(checkSelfPermission(RECORD_AUDIO)!=0) { requestPermissions(new String[]{RECORD_AUDIO},1); return; }
            stopService(new Intent(this,Listener.class));
            startForegroundService(new Intent(this,Listener.class).putExtra("sampleOnly",true).putExtra("record",record.isChecked()));
        });
        button(row,"Stop",()->stopService(new Intent(this,Listener.class)));
        label("Live uses Marine only. Say wake phrase and command together or within six seconds. Stop before exporting.",15);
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
        label("Guided test • saves WAV locally • offline • wait for Speak now",15);
        prompt=label("",20);showStep();
        LinearLayout guideRow=new LinearLayout(this);panel.addView(guideRow);
        button(guideRow,"Previous",()->{step=Math.max(0,step-1);showStep();});
        button(guideRow,"Record 6s",()->{
            if(step>=Guide.items.length)return;
            if(checkSelfPermission(RECORD_AUDIO)!=0){ requestPermissions(new String[]{RECORD_AUDIO},1);return; }
            stopService(new Intent(this,Listener.class));
            startForegroundService(new Intent(this,Listener.class).putExtra("guide",step));
        });
        button(guideRow,"Skip",()->{step=Math.min(Guide.items.length,step+1);showStep();});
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
