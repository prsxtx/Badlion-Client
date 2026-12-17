package org.polyfrost.polyplus.client.admin.timing

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class TimerLedgerTest {
    private val running=TimerLedger.Provider {true}
    private fun frame(timer: TimerLedger,ticks: Int): Int {
        var index=0
        while(index<timer.frameTicks(ticks,index)){timer.tickRequests();timer.playerTick();index++;check(index<100)}
        return index
    }
    @Test fun `vanilla frames advance real time without accumulating balance`() {
        val t=TimerLedger();assertEquals(3f,t.scaleFrame(3f));assertEquals(3,frame(t,3))
        assertEquals(0f,t.balance);assertEquals(3.0,t.realTicks);assertFalse(t.isHeld)
    }
    @Test fun `slowing saves real time and faster ticks spend it`() {
        val t=TimerLedger();t.requestSpeed(running,.5f,1);assertEquals(1f,t.scaleFrame(2f));frame(t,1)
        assertEquals(1f,t.balance);assertEquals(2.0,t.realTicks)
        t.requestSpeed(running,2f,1);assertEquals(2f,t.scaleFrame(1f));frame(t,2)
        assertEquals(0f,t.balance);assertEquals(3.0,t.realTicks)
    }
    @Test fun `a hold advances incoming time and freezes interpolation without running ticks`() {
        val t=TimerLedger();t.hold(running,3);t.scaleFrame(1f)
        assertEquals(0,frame(t,1));assertTrue(t.isHeld);assertEquals(1, t.heldWithin(0))
        assertEquals(0,frame(t,2));assertEquals(3f,t.balance);assertEquals(3.0,t.realTicks)
        assertEquals(1,frame(t,1));assertFalse(t.isHeld);assertEquals(3,t.heldWithin(1))
    }
    @Test fun `bursts run within the same frame and consume no additional real time`() {
        val t=TimerLedger();t.hold(running,3);frame(t,3)
        assertEquals(2,t.burst(2,0..3));assertEquals(3,frame(t,1))
        assertEquals(1f,t.balance);assertEquals(4.0,t.realTicks)
    }
    @Test fun `holds precede bursts and reserving a burst cannot overspend the same balance`() {
        val t=TimerLedger();t.hold(running,2);frame(t,2)
        assertEquals(2,t.burst(20,0..3));assertEquals(0,t.burst(1,0..3))
        t.hold(running,1);assertEquals(2,frame(t,1));assertEquals(1f,t.balance);assertEquals(3.0,t.realTicks)
    }
    @Test fun `requests honor priority expiry replacement and immediate provider revocation`() {
        val t=TimerLedger();var live=true;val high=TimerLedger.Provider {live}
        t.requestSpeed(running,.5f,1);t.requestSpeed(high,3f,2);assertEquals(3f,t.speed)
        t.requestSpeed(high,2f,2);assertEquals(2f,t.speed);live=false;assertEquals(.5f,t.speed)
        t.tickRequests();assertEquals(.5f,t.speed);t.tickRequests();assertEquals(1f,t.speed)
        t.hold(high,5);assertEquals(1,frame(t,1));assertFalse(t.isHeld)
    }
    @Test fun `hold cancellation and history retain only the last twenty executed ticks`() {
        val t=TimerLedger();t.hold(running,7);t.hold(running,0);assertEquals(1,frame(t,1))
        t.hold(running,2);frame(t,2);frame(t,1);assertEquals(2,t.heldWithin(20))
        repeat(20){frame(t,1)};assertEquals(0,t.heldWithin(100))
    }
    @Test fun `balanced requests and resets restore vanilla while retaining monotonic session time`() {
        val t=TimerLedger();assertFalse(t.requestBalanced(running,2f,1,0..3))
        assertTrue(t.requestBalanced(running,.5f,1,0..3));t.scaleFrame(2f);frame(t,1)
        assertTrue(t.requestBalanced(running,2f,1,0..3));t.hold(running,2);t.burst(2,-2..3)
        val before=t.realTicks;t.reset();assertEquals(0f,t.balance);assertEquals(1f,t.speed);assertFalse(t.isHeld)
        t.scaleFrame(1f);assertEquals(1,frame(t,1));assertEquals(before+1,t.realTicks)
        assertThrows(IllegalArgumentException::class.java){t.requestSpeed(running,Float.NaN,1)}
    }
}
