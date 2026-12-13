package org.signalk.voice;

import org.junit.Test;
import static org.junit.Assert.*;

public class GateTest {
    @Test public void alternatives() {
        Gate gate = new Gate();
        String names="okay sugar, okay sugar shack, hey sugar shack";
        assertEquals("turn on salon lights", gate.accept(names,"okay sugar shack turn on salon lights",1,false));
        assertNull(gate.accept(names,"skip",2,false));
        assertEquals("", gate.accept(names,"hey sugar shack",3,false));
        assertEquals("pause", gate.accept(names,"pause",4000,false));
        assertNull(gate.accept(names,"pause",4010,false));
    }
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
