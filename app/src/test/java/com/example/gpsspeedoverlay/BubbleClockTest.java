package com.example.gpsspeedoverlay;

import org.junit.Test;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import static org.junit.Assert.assertEquals;

public class BubbleClockTest {
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    @Test public void localMidnight() {
        assertEquals("23:59", BubbleClock.format(Instant.parse("2026-12-28T16:59:59Z"), VN));
        assertEquals("00:00", BubbleClock.format(Instant.parse("2026-12-28T17:00:00Z"), VN));
    }
    @Test public void followsBoxZone() {
        Instant t = Instant.parse("2026-12-28T01:05:42Z");
        assertEquals("08:05", BubbleClock.format(t,VN));
        assertEquals("01:05", BubbleClock.format(t,ZoneOffset.UTC));
    }
    @Test public void noSecondsOrAmPm() {
        assertEquals("12:00", BubbleClock.format(Instant.parse("2026-12-28T05:00:00Z"), VN));
        assertEquals("18:07", BubbleClock.format(Instant.parse("2026-12-28T11:07:59Z"), VN));
    }
    @Test public void everyMinuteOfDay() {
        Instant start = Instant.parse("2026-12-27T17:00:00Z");
        for (int i=0;i<1440;i++) {
            String value = BubbleClock.format(start.plusSeconds(i*60L),VN);
            assertEquals(5,value.length());
            assertEquals(':',value.charAt(2));
            assertEquals(i/60,Integer.parseInt(value.substring(0,2)));
            assertEquals(i%60,Integer.parseInt(value.substring(3)));
        }
    }
}
