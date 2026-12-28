package com.hudcenter.app
import org.junit.Test
import org.junit.Assert.*
class BootPolicyTest {
    @Test fun firstSignalAndNewBoot() {
        assertTrue(BootPolicy.accept(4,3,5000,2000,true))
        assertTrue(BootPolicy.accept(5,4,6000,5000,false))
    }
    @Test fun mixedSignalsOnce() {
        assertFalse(BootPolicy.accept(4,4,20000,10000,true))
        assertFalse(BootPolicy.accept(4,4,20000,10000,false))
        assertFalse(BootPolicy.accept(4,4,200000,10000,false))
    }
    @Test fun laterWakeOrClockReset() {
        assertTrue(BootPolicy.accept(4,4,200000,10000,true))
        assertTrue(BootPolicy.accept(-1,-1,2000,10000,false))
    }
}