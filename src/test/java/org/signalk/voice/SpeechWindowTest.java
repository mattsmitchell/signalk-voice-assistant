package org.signalk.voice;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;

public class SpeechWindowTest {
    final SpeechWindow window=new SpeechWindow();
    short[] feed(int rms) {
        short[] b=new short[1600];
        Arrays.fill(b,(short)rms);
        return window.accept(b);
    }
    @Test public void silenceAndClicksAreIgnored() {
        for(int i=0;i<30;i++) assertNull(feed(i==10?500:20));
    }
    @Test public void oneClipWithPrerollAndShortPause() {
        for(int i=0;i<12;i++) assertNull(feed(0));
        for(int i=0;i<6;i++) assertNull(feed(i==2?0:600));
        for(int i=0;i<6;i++) assertNull(feed(0));
        assertEquals(18*1600,feed(0).length);
        assertNull(feed(0));
    }
    @Test public void continuousBackgroundThenQuietWake() {
        for(int i=0;i<200;i++) assertNull(feed(180));
        for(int i=0;i<4;i++) assertNull(feed(350));
        for(int i=0;i<6;i++) assertNull(feed(180));
        assertNotNull(feed(180));
    }
    @Test public void longSoundIsDiscardedUntilQuiet() {
        for(int i=0;i<200;i++) assertNull(feed(800));
        for(int i=0;i<10;i++) assertNull(feed(0));
        assertNull(feed(800));
        assertNull(feed(800));
        for(int i=0;i<6;i++) assertNull(feed(0));
        assertNotNull(feed(0));
    }
}
