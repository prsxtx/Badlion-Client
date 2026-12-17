/* Connection-bound incoming snapshot queue, adapted from LiquidBounce BlinkManager.
 * CCBlueX (c) 2015 - 2026; GPL-3.0-or-later.
 */
package org.polyfrost.polyplus.client.admin.backtrack

/** Draining removes a batch atomically; native dispatch happens outside the lock. */
class IncomingPacketBuffer<T>(private val limit: Int=4096) {
    data class Entry<T>(val packet: T,val timestamp: Long)
    private val queue=ArrayDeque<Entry<T>>()
    private var connection: Any?=null;private var listener: Any?=null;private var world: Any?=null
    init {require(limit>0)}
    @Synchronized fun context(connection: Any?,listener: Any?,world: Any?) {
        if(this.connection!==connection||this.listener!==listener||this.world!==world)queue.clear()
        this.connection=connection;this.listener=listener;this.world=world
    }
    @Synchronized fun add(connection: Any,listener: Any,world: Any,packet: T,now: Long): Boolean {
        if(this.connection!==connection||this.listener!==listener||this.world!==world||queue.size>=limit)return false
        queue.addLast(Entry(packet,now));return true
    }
    @Synchronized fun drain(connection: Any,listener: Any,world: Any,until: Long=Long.MAX_VALUE): List<T> {
        // A late callback from an old connection cannot erase the new connection's queue.
        if(this.connection!==connection||this.listener!==listener||this.world!==world)return emptyList()
        val out=ArrayList<T>()
        while(queue.firstOrNull()?.timestamp?.let {it<=until}==true)out+=queue.removeFirst().packet
        return out
    }
    @Synchronized fun clear() {queue.clear()}
    @Synchronized fun size()=queue.size
}
