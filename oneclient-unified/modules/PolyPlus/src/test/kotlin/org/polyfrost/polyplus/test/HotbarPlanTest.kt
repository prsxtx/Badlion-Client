package org.polyfrost.polyplus.client.admin.inventory

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class HotbarPlanTest {
    @Test fun `scaffold can take over a tool lease without exposing the server slot to the hotbar`() {
        val plan = HotbarPlan()
        val tool = Any(); val scaffold = Any()
        assertTrue(plan.select(tool, 5, 20, 3))
        assertEquals(5, plan.serverSlot(3)); assertEquals(3, plan.clientSlot(3))
        assertTrue(plan.select(scaffold, 7, 1, 8))
        assertEquals(7, plan.serverSlot(8)); assertEquals(3, plan.clientSlot(8))
        plan.reset(tool)
        assertTrue(plan.modifiedBy(scaffold))
        plan.reset(scaffold)
        assertFalse(plan.modified); assertEquals(8, plan.serverSlot(8)); assertEquals(8, plan.clientSlot(8))
    }

    @Test fun `renewed requests extend the lease and an idle lease resets at the upstream boundary`() {
        val plan = HotbarPlan(); val owner = Any()
        plan.select(owner, 4, 2, 0)
        repeat(100) { plan.tick(); assertTrue(plan.modified); plan.select(owner, 4, 2, 0) }
        plan.tick(); plan.tick(); assertTrue(plan.modified)
        plan.tick(); assertFalse(plan.modified)
    }

    @Test fun `cancelled requests preserve the existing owner's lease and its deadline`() {
        val plan = HotbarPlan(); val owner = Any(); val rejected = Any()
        plan.select(owner, 4, 1, 0); plan.tick()
        assertFalse(plan.select(rejected, 8, 100, 0) { _, _ -> false })
        assertEquals(4, plan.serverSlot(0)); assertTrue(plan.modifiedBy(owner))
        plan.tick(); assertFalse(plan.modified)
    }

    @Test fun `world changes clear both the owner and the saved client selection`() {
        val plan = HotbarPlan(); val owner = Any()
        plan.select(owner, 4, 100, 2); plan.clear()
        assertFalse(plan.modifiedBy(owner)); assertEquals(7, plan.clientSlot(7))
        plan.select(owner, 1, 0, 7); plan.tick(); assertFalse(plan.modified)
    }

    @Test fun `invalid indices cannot replace an active lease`() {
        val plan = HotbarPlan(); val owner = Any()
        plan.select(owner, 4, 1, 0)
        assertThrows(IllegalArgumentException::class.java) { plan.select(owner, 9, 20, 0) }
        assertThrows(IllegalArgumentException::class.java) { plan.select(owner, -1, 20, 0) }
        assertEquals(4, plan.serverSlot(0))
    }
}
