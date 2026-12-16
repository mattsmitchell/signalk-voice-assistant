package org.signalk.voice;

import java.util.Arrays;

// 100 ms blocks at 16 kHz. Never execute a fragment of an overlong utterance.
final class SpeechWindow {
    private final short[] pcm=new short[16000*15];
    private int used, quiet, voiced;
    private final int[] levels=new int[30];
    private int cursor,count;
    int rms,threshold,rejected;
    String info() {
        return (discard?"Recovering":voiced>0?"Speech":"Waiting")+" • RMS "+rms+" / "+threshold+" • rejected "+rejected;
    }
    private boolean discard;
    short[] accept(short[] block) {
        long energy=0;
        for(short v:block) energy+=(long)v*v;
        rms=(int)Math.sqrt(energy/(double)block.length);
        levels[cursor++ % levels.length]=rms;
        count=Math.min(count+1,levels.length);
        int[] sorted=Arrays.copyOf(levels,count);
        Arrays.sort(sorted);
        int floor=sorted[count/5];
        threshold=Math.max(85,(int)(floor*1.75));
        boolean sound=rms>threshold;
        if(sound) quiet=0; else quiet++;
        if(discard) {
            if(quiet>=7) discard=false;
            return null;
        }
        if(used+block.length>pcm.length) {
            used=voiced=0;
            rejected++; discard=true;
            return null;
        }
        System.arraycopy(block,0,pcm,used,block.length);
        used+=block.length;
        if(sound) voiced++;
        if(voiced==0) {
            
            if(used>8000) {
                System.arraycopy(pcm,used-8000,pcm,0,8000);
                used=8000;
            }
        } else if(quiet>=7) {
            if(voiced<2) rejected++;
            short[] result=voiced>=2 ? Arrays.copyOf(pcm,used) : null;
            used=voiced=0;
            return result;
        }
        return null;
    }
}
