package com.hudswitch.test;
import org.junit.Test;
import static org.junit.Assert.*;

public class VietDataTest {
    private String read(String... labels) {
        VietData d = new VietData();
        for (String s:labels) d.add(null,s);
        return d.display();
    }
    @Test public void labeled() {
        assertEquals("Giới hạn 80 km/h\nCamera 350 m",read("Giới hạn tốc độ: 80 km/h","Camera tốc độ 350 m"));
        assertEquals("Camera 1200 m",read("Camera phạt nguội: 1,2 km"));
        assertEquals("Giới hạn 60 km/h",read("Tốc độ tối đa 60"));
    }
    @Test public void knownId() {
        VietData d=new VietData();
        d.add("pkg:id/tv_speed_limit","50");
        assertEquals("Giới hạn 50 km/h",d.display());
    }
    @Test public void unknown() {
        for (String s:new String[]{"80","80 km/h","Tốc độ xe 80","Giới hạn tiếp theo 50","Camera","Giới hạn 999","Camera 350 km"})
            assertEquals("",read(s));
    }
    @Test public void conflicts() {
        assertEquals("",read("Speed limit 80","Speed limit 60"));
        assertEquals("",read("Giới hạn 60","Camera","300 m"));
    }
    @Test public void sourcePolicy() {
        for(int mode=0;mode<3;mode++) assertFalse(VietData.usePhoto(mode,0,0));
        assertTrue(VietData.usePhoto(0,2,1));
        assertFalse(VietData.usePhoto(0,2,2));
        assertFalse(VietData.usePhoto(1,1,0));
        assertTrue(VietData.usePhoto(2,1,1));
    }
}