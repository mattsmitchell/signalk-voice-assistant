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
        if (!endpoint.isEmpty() && !endpoint.matches("https?://[^ ]+")) {
            url.setError("Use a full HTTP or HTTPS address"); return;
        }
        prefs.edit().putString("wake",phrase).putString("url",endpoint).apply();
        startForegroundService(new Intent(this,Listener.class).setAction(action));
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
        label("BOATY    /    OFFLINE VOICE     0.1.0",18);
        state = label("",25);
        level = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        panel.addView(level);
        LinearLayout row = new LinearLayout(this);
        panel.addView(row);
        button(row,"Listen / save",()->listen("start"));
        button(row,"Talk once",()->listen("talk"));
        button(row,"Stop",()->stopService(new Intent(this,Listener.class)));
        label("Wake phrase  •  Match the words shown in the transcript",15);
        wake = field("Wake phrase",prefs.getString("wake","hey boaty"));
        label("Optional Node-RED test URL  •  Leave blank for local only",15);
        url = field("https://…",prefs.getString("url",""));
        history = label("",19);
        if (checkSelfPermission(RECORD_AUDIO)!=0) requestPermissions(new String[]{RECORD_AUDIO},1);
    }
    protected void onResume() { super.onResume(); ui.post(refresh); }
    protected void onPause() { ui.removeCallbacks(refresh); super.onPause(); }
}
