/* Timer / RequestHandler from LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later.
 * Native-independent, client-thread ledger. Hosts validate live authority before applying it.
 */
package org.polyfrost.polyplus.client.admin.timing

import java.util.PriorityQueue
import kotlin.math.min

class TimerLedger {
    class Provider(val running: () -> Boolean)
    private class Requests<T> {
        private data class Request<T>(val provider: Provider,val priority: Int,val value: T,val expires: Long)
        private val queue=PriorityQueue<Request<T>>(compareByDescending {it.priority})
        private var tick=0L
        fun advance() {tick++}
        fun set(provider: Provider,priority: Int,value: T,expiresIn: Int) {
            queue.removeIf {it.provider===provider};queue.add(Request(provider,priority,value,tick+expiresIn))
        }
        fun value(): T? {
            while(true) {
                val first=queue.peek()?:return null
                if(first.expires<=tick||!first.provider.running())queue.remove() else return first.value
            }
        }
        fun remove(provider: Provider) {queue.removeIf {it.provider===provider}}
        fun clear() {queue.clear();tick=0L}
    }
    private val speeds=Requests<Float>()
    private val holds=Requests<Unit>()
    var balance=0f;private set
    var realTicks=0.0;private set
    var bursting=false;private set
    private var frameSpeed=1f
    private var burstTicks=0
    private var heldTicks=0
    private var frameEnd=0
    private val history=IntArray(20)
    private var historyEnd=0
    val speed get()=speeds.value()?:1f
    val isHeld get()=heldTicks>0
    fun requestSpeed(provider: Provider,value: Float,priority: Int,resetAfterTicks: Int=1) {
        require(value.isFinite()&&value>0f&&resetAfterTicks>=0)
        speeds.set(provider,priority,value,resetAfterTicks+1)
    }
    fun tickRequests() {speeds.advance()}
    fun release(provider: Provider) {speeds.remove(provider);holds.remove(provider)}
    fun scaleFrame(delta: Float): Float {frameSpeed=speed;return delta*frameSpeed}
    fun within(range: IntRange): Float {balance=balance.coerceIn(range.first.toFloat(),range.last.toFloat());return balance}
    fun spendable(range: IntRange)=(within(range)-range.first).toInt()
    fun requestBalanced(provider: Provider,value: Float,priority: Int,range: IntRange): Boolean {
        val current=within(range)
        val allowed=when {value>1f->current>range.first;value<1f->current<range.last;else->true}
        if(allowed)requestSpeed(provider,value,priority)
        return allowed
    }
    fun hold(provider: Provider,ticks: Int=1) {holds.set(provider,0,Unit,ticks)}
    fun heldWithin(ticks: Int): Int {
        var sum=heldTicks
        for(back in 1..min(ticks,history.size))sum+=history[(historyEnd-back).mod(history.size)]
        return sum
    }
    fun burst(ticks: Int,range: IntRange): Int {
        val count=min(ticks,spendable(range)-burstTicks)
        if(count<=0)return 0
        burstTicks+=count;return count
    }
    /** Called at each evaluation of the vanilla frame's loop bound, including its final test. */
    fun frameTicks(ticks: Int,index: Int): Int {
        if(index==0){frameEnd=ticks;realTicks+=ticks/frameSpeed.toDouble()}
        var held=0
        while(index<frameEnd&&holds.value()!=null){holds.advance();frameEnd--;held++}
        if(held>0){balance+=held/frameSpeed;heldTicks+=held}
        bursting=burstTicks>0&&holds.value()==null
        if(bursting){burstTicks--;frameEnd++}
        if(index<frameEnd){history[historyEnd]=heldTicks;historyEnd=(historyEnd+1)%history.size;heldTicks=0}
        return frameEnd
    }
    fun playerTick(cancelled: Boolean=false) {
        if(!bursting)balance+=1f/frameSpeed
        if(!cancelled)balance-=1f
    }
    fun resetBalance(){balance=0f}
    fun reset() {
        balance=0f;burstTicks=0;heldTicks=0;frameEnd=0;frameSpeed=1f;bursting=false
        history.fill(0);historyEnd=0;speeds.clear();holds.clear()
        // realTicks is monotonic session time: only differences between readings are meaningful.
    }
}
