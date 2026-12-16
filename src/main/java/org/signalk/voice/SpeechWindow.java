package org.signalk.voice;

import java.util.Arrays;

// 100 ms blocks at 16 kHz. Never execute a fragment of an overlong utterance.
final class SpeechWindow {
    private final short[] pcm=new short[16000*15];
    private int used, quiet, voiced;
    private double floor=60;
    private boolean discard;
    short[] accept(short[] block) {
        long energy=0;
        for(short v:block) energy+=(long)v*v;
        double rms=Math.sqrt(energy/(double)block.length);
        boolean sound=rms>Math.max(130,floor*2.6);
        if(sound) quiet=0; else quiet++;
        if(discard) {
            if(quiet>=7) discard=false;
            return null;
        }
        if(used+block.length>pcm.length) {
            used=voiced=0;
            discard=true;
            return null;
        }
        System.arraycopy(block,0,pcm,used,block.length);
        used+=block.length;
        if(sound) voiced++;
        if(voiced==0) {
            floor=0.92*floor+0.08*rms;
            if(used>8000) {
                System.arraycopy(pcm,used-8000,pcm,0,8000);
                used=8000;
            }
        } else if(quiet>=7) {
            short[] result=voiced>=2 ? Arrays.copyOf(pcm,used) : null;
            used=voiced=0;
            return result;
        }
        return null;
    }
}
