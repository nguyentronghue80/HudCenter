package com.hudswitch.test;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class HudFlowTest {
    @Test public void duplicateBringsVisibleAppBackLast() {
        List<String> stack = Arrays.asList("Maps","Music","Player");
        assertEquals(Arrays.asList("Music","Player","Maps"),HudFlow.returnOrder(stack,"Maps"));
        assertEquals("Maps",stack.get(0));
    }
    @Test public void appLaunchedFromHudIsIncluded() {
        assertEquals(Arrays.asList("Maps","New"),HudFlow.returnOrder(Collections.singletonList("Maps"),"New"));
    }
    @Test public void retryLeavesCompletedAppsAlone() {
        assertEquals(Collections.singletonList("Player"),HudFlow.returnOrder(Collections.singletonList("Player"),null));
    }
    @Test public void recentWinsAndFallbackIsNext() {
        assertEquals(Arrays.asList("Recent","Maps"),HudFlow.candidates("Recent","Maps",a -> true));
    }
    @Test public void removedOrMissingRecent() {
        assertEquals(Collections.singletonList("Maps"),HudFlow.candidates("Gone","Maps","Maps"::equals));
        assertEquals(Collections.singletonList("Maps"),HudFlow.candidates(null,"Maps",a -> true));
        assertTrue(HudFlow.candidates(null,null,a -> true).isEmpty());
        assertTrue(HudFlow.candidates("A","B",a -> false).isEmpty());
    }
    @Test public void sameAppOnlyOnce() {
        assertEquals(Collections.singletonList("Maps"),HudFlow.candidates("Maps","Maps",a -> true));
    }
    @Test public void homeDoesNotInterruptVisibleMap() {
        HudFlow f = new HudFlow();
        assertFalse(f.recover(0,true,false));
        assertFalse(f.recover(1000,true,false));
    }
    @Test public void restoreOnlyOnceThenRearmAfterLeavingHome() {
        HudFlow f = new HudFlow();
        assertFalse(f.recover(0,true,true));
        assertFalse(f.recover(300,true,true));
        assertTrue(f.recover(600,true,true));
        assertFalse(f.recover(1200,true,true));
        assertFalse(f.recover(1400,false,true));
        assertFalse(f.recover(1700,true,true));
        assertTrue(f.recover(2300,true,true));
    }
    @Test public void explicitHomePreventsDuplicateRestore() {
        HudFlow f = new HudFlow();
        f.restored(800);
        assertFalse(f.recover(1600,true,true));
        f.reset();
        assertFalse(f.recover(1700,true,true));
        assertTrue(f.recover(2300,true,true));
    }
    @Test public void transientHomeAndModeSwitch() {
        HudFlow f = new HudFlow();
        assertFalse(f.recover(0,true,true));
        assertFalse(f.recover(600,false,true));
        assertFalse(f.recover(800,true,true));
        f.reset();
        assertFalse(f.recover(2000,true,true));
    }
}