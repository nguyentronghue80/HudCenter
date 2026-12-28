package com.hudswitch.test;
import org.junit.Test;
import static org.junit.Assert.*;

public class SignCropTest {
    @Test public void samplePhoto() {
        SignCrop c = SignCrop.of(304,110,SignCrop.DEFAULTS);
        assertEquals(106,c.size);
        assertEquals(198,c.x); // clamp to the right edge: 304 - 106
        assertEquals(304,c.x+c.size);
        assertEquals(2,c.y);
        assertTrue(c.x>174); // center speed text is outside
    }
    @Test public void scaleIndependent() {
        for(int h: new int[]{36,72,144,240}) {
            SignCrop c=SignCrop.of(h*3,h,SignCrop.DEFAULTS);
            assertTrue(Math.abs(c.x+c.size/2f-2.49*h)<=1);
            assertTrue(c.x+c.size<=h*3);
        }
    }
    @Test public void edgeClamps() {
        for(int x:new int[]{0,50,100}) for(int y:new int[]{0,50,100})
            for(int diameter:new int[]{35,96,100}) {
                SignCrop c=SignCrop.of(241,81,new int[]{x,y,diameter,100});
                assertTrue(c.x>=0 && c.y>=0 && c.x+c.size<=241 && c.y+c.size<=81);
            }
    }
    @Test public void skipUnknownWindows() {
        assertNull(SignCrop.of(80,80,SignCrop.DEFAULTS));
        assertNull(SignCrop.of(1000,80,SignCrop.DEFAULTS));
        assertNull(SignCrop.of(0,0,SignCrop.DEFAULTS));
    }
    @Test public void upgradePolicy() {
        assertEquals(3,SignCrop.upgrade(0));
        assertEquals(1,SignCrop.upgrade(1));
        assertEquals(3,SignCrop.upgrade(2));
    }
}