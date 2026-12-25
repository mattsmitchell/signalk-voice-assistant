package org.signalk.voice;

import android.content.Context;
import android.net.Uri;
import org.json.*;
import java.io.*;
import java.nio.*;
import java.util.UUID;
import java.util.zip.*;

final class Samples {
    static void writeWav(OutputStream out,short[] pcm) throws IOException {
        int count=pcm.length;
                ByteBuffer h=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
                h.put("RIFF".getBytes("US-ASCII")).putInt(36+count*2).put("WAVEfmt ".getBytes("US-ASCII"));
                h.putInt(16).putShort((short)1).putShort((short)1).putInt(16000).putInt(32000);
                h.putShort((short)2).putShort((short)16).put("data".getBytes("US-ASCII")).putInt(count*2);
                out.write(h.array());
                ByteBuffer b=ByteBuffer.allocate(count*2).order(ByteOrder.LITTLE_ENDIAN);
                for(int i=0;i<count;i++) b.putShort(pcm[i]);
                out.write(b.array());
    }
    static File dir(Context c) { return new File(c.getFilesDir(),"samples"); }
    static synchronized void save(Context c, short[] pcm, JSONArray results, long wallMs, long elapsedMs,String expected,String revision) throws Exception {
        int count=pcm.length;
        File d=dir(c);
        if(!d.exists() && !d.mkdirs()) throw new IOException("Cannot create samples directory");
        File[] files=d.listFiles((f,n)->n.endsWith(".json"));
        if(files!=null && files.length>=100) throw new IOException("100 samples reached; export and clear");
        String id=UUID.randomUUID().toString();
        File wav=new File(d,id+".wav"), json=new File(d,id+".json");
        try {
            try(OutputStream out=new FileOutputStream(wav)) {
                writeWav(out,pcm);
            }
            JSONObject obj=new JSONObject().put("id",id).put("version","0.6.0").put("results",results)
                .put("capturedAt",java.time.Instant.ofEpochMilli(wallMs).toString())
                .put("sampleRate",16000).put("channels",1).put("format","pcm_s16le")
                .put("audioMs",count/16.0)
                .put("comparisonMs",elapsedMs).put("vocabularyRevision",revision).put("expectedText",expected==null?JSONObject.NULL:expected)
                .put("wav",wav.getName());
            try(Writer out=new OutputStreamWriter(new FileOutputStream(json),"UTF-8")) { out.write(obj.toString(2)); }
        } catch(Exception e) { wav.delete(); json.delete(); throw e; }
    }
    static synchronized void export(Context c,Uri uri) throws IOException {
        File[] files=dir(c).listFiles((f,n)->n.endsWith(".json") || n.endsWith(".wav"));
        if(files==null || files.length==0) throw new IOException("No samples");
        try(OutputStream raw=c.getContentResolver().openOutputStream(uri,"wt")) {
            if(raw==null) throw new IOException("Cannot open destination");
            try(ZipOutputStream zip=new ZipOutputStream(raw)) {
                byte[] buf=new byte[8192];
                for(File f:files) {
                    zip.putNextEntry(new ZipEntry(f.getName()));
                    try(InputStream in=new FileInputStream(f)) {
                        int n; while((n=in.read(buf))!=-1) zip.write(buf,0,n);
                    }
                    zip.closeEntry();
                }
            }
        }
    }
    static synchronized void clear(Context c) {
        File[] files=dir(c).listFiles();
        if(files!=null) for(File f:files) f.delete();
    }
}
