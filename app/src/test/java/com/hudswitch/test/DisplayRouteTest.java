package com.hudswitch.test;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class DisplayRouteTest {
    DisplayRoute hud = new DisplayRoute(4,"WIFI:HUD",true);
    DisplayRoute other = new DisplayRoute(5,"EXTERNAL:rear",false);
    @Test public void losingHudNeverMovesToRear() {
        assertEquals(-1, DisplayRoute.select(Arrays.asList(other),4,hud.key,true));
        assertEquals(-1, DisplayRoute.select(Arrays.asList(other),-1,hud.key,false));
    }
    @Test public void reconnectAndInitialChoice() {
        assertEquals(4,DisplayRoute.select(Arrays.asList(other,hud),-1,null,false));
        assertEquals(4,DisplayRoute.select(Arrays.asList(other,hud),-1,hud.key,false));
        assertEquals(5,DisplayRoute.select(Arrays.asList(other,hud),5,other.key,true));
    }
    @Test public void ambiguousOrReusedId() {
        DisplayRoute second = new DisplayRoute(6,hud.key,true);
        assertEquals(-1,DisplayRoute.select(Arrays.asList(second,hud),-1,hud.key,false));
        assertEquals(-1,DisplayRoute.select(Arrays.asList(other),5,hud.key,true));
    }
    @Test public void duplicateOnlyRetriesFailures() {
        List<String> list = new ArrayList<>(Arrays.asList("maps","player"));
        DisplayRoute.recordReturn(list,"maps",false);
        DisplayRoute.recordReturn(list,"player",true);
        assertEquals(Collections.singletonList("maps"),list);
        DisplayRoute.recordReturn(list,"maps",true);
        assertTrue(list.isEmpty());
    }
}