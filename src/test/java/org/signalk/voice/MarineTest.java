package org.signalk.voice;
import org.junit.Test;
import static org.junit.Assert.*;
public class MarineTest {
 @Test public void vocabulary() {
    assertEquals(10,Marine.phrases(false).size());
    assertEquals(291,Marine.phrases(true).size());
    assertTrue(Marine.phrases(true).contains("port alternator current"));
    assertTrue(Marine.phrases(true).contains("check the sea zone"));
    assertEquals("",Marine.prefix("[unk]"));
    assertEquals("",Marine.prefix("on galley"));
    assertEquals("hey boson",Marine.prefix("hey boson turn on salon lights"));
 }
}