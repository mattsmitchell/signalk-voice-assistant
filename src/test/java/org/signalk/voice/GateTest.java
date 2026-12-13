package org.signalk.voice;

import org.junit.Test;
import static org.junit.Assert.*;

public class GateTest {
    @Test public void music() {
        Gate gate = new Gate();
        assertNull(gate.accept("hey boaty","hey boatyard skip",1,false));
        assertEquals("skip this song",gate.accept("hey boaty","Hey Boaty skip this song",2,false));
    }
    @Test public void onceOnly() {
        Gate g = new Gate();
        assertEquals("",g.accept("hey","hey",1,false));
        assertEquals("battery",g.accept("hey","battery",2,false));
        assertNull(g.accept("hey","again",3,false));
        g.accept("hey","hey",4,false);
        assertNull(g.accept("hey","late",7000,false));
        assertEquals("test",g.accept("hey","test",8000,true));
    }
}
