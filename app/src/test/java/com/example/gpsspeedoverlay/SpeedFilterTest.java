package com.example.gpsspeedoverlay;
import org.junit.Test;
import static org.junit.Assert.*;
public class SpeedFilterTest {
    private final SpeedFilter<Double> filter = new SpeedFilter<>((a,b)->Math.abs(b-a));
    private static final double NONE = Double.NaN;
    private double feed(long now,long time,double pos,double error,double mps) {
        filter.accept(now*1000000,time*1000000,pos,error,mps,NONE);
        return filter.value(now*1000000);
    }
    @Test public void outOfOrderAndDuplicateStop() {
        assertEquals(72,feed(10000,10000,0,5,20),0.01);
        assertEquals(72,feed(10100,9000,0,5,0),0.01);
        assertEquals(72,feed(10200,10000,0,5,0),0.01);
        assertEquals(0,feed(11000,11000,20,5,0),0.01);
    }
    @Test public void staleAndFuture() {
        assertTrue(Double.isNaN(feed(20000,10000,0,5,20)));
        assertTrue(Double.isNaN(feed(20000,20001,0,5,20)));
        assertTrue(Double.isNaN(feed(20000,16500,0,5,20)));
    }
    @Test public void timeoutMeasuredAtFix() {
        feed(12000,10000,0,5,20);
        assertEquals(1500,filter.remainingMs(12000000000L));
        assertTrue(Double.isNaN(filter.value(13500000000L)));
        assertEquals(36,feed(14500,14500,30,4,10),0.01);
    }
    @Test public void inaccurateAnchorCannotProduce180() {
        feed(10000,10000,0,80,0);
        assertEquals(0,feed(11000,11000,50,5,NONE),0.01);
        assertEquals(36,feed(12000,12000,60,5,NONE),0.01);
    }
    @Test public void missingAccuracyAndJitter() {
        assertTrue(Double.isNaN(feed(1000,1000,0,NONE,NONE)));
        assertTrue(Double.isNaN(feed(2000,2000,50,5,NONE)));
        assertTrue(Double.isNaN(feed(3000,3000,52,5,NONE)));
        assertTrue(Double.isNaN(feed(4000,4000,100,50,NONE)));
    }
    @Test public void jumpAndRecovery() {
        feed(1000,1000,0,3,NONE);
        assertTrue(Double.isNaN(feed(2000,2000,120,3,NONE)));
        assertEquals(36,feed(3000,3000,20,3,NONE),0.01);
        assertEquals(36,feed(4000,4000,140,3,120),0.01);
    }
    @Test public void signalLossDoesNotReviveOldSample() {
        feed(10000,10000,0,3,20);
        filter.clear();
        assertTrue(Double.isNaN(feed(10500,9500,0,3,20)));
    }
    @Test public void jumpFromStopEvenWithOptimisticAccuracy() {
        feed(1000,1000,0,3,0);
        assertEquals(0,feed(2000,2000,50,3,NONE),0.01);
        assertEquals(36,feed(3000,3000,20,3,NONE),0.01);
    }
    @Test public void delayedFixCantStretchTimeout() {
        feed(10000,10000,0,3,20);
        feed(13000,9000,0,3,0);
        assertEquals(500,filter.remainingMs(13000000000L));
        assertTrue(Double.isNaN(filter.value(13500000000L)));
    }
}
