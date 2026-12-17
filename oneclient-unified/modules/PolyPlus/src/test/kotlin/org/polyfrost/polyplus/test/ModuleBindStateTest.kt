package org.polyfrost.polyplus.client.admin.input

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ModuleBindStateTest {
    @Test fun `toggle changes only on press while hold changes on release`() {
        val state = ModuleBindState()
        assertTrue(state.press("Toggle", false, 0)); assertTrue(state.release("Toggle", true, 1, false))
        assertFalse(state.press("Toggle", true, 2)); assertFalse(state.release("Toggle", false, 3, false))
        assertTrue(state.press("Hold", false, 4)); assertFalse(state.release("Hold", true, 5, false))
    }
    @Test fun `smart keyboard uses repeat events to distinguish tap from hold`() {
        val state = ModuleBindState()
        assertTrue(state.press("Smart", false, 0)); assertTrue(state.release("Smart", true, 99, false))
        assertTrue(state.press("Smart", true, 100)); assertFalse(state.release("Smart", true, 199, false))
        state.press("Smart", false, 200); state.repeat(); assertFalse(state.release("Smart", true, 300, false))
    }
    @Test fun `smart mouse uses the exact upstream two hundred millisecond boundary`() {
        val state = ModuleBindState()
        state.press("Smart", false, 0); assertTrue(state.release("Smart", true, 199, true))
        state.press("Smart", false, 200); assertFalse(state.release("Smart", true, 400, true))
        state.press("Smart", true, 500); assertFalse(state.release("Smart", true, 600, true))
    }
    @Test fun `reset prevents a stale release from toggling a new account`() {
        val state = ModuleBindState(); state.press("Smart", false, 0); state.reset()
        assertFalse(state.held()); assertFalse(state.release("Smart", false, 10, false))
        assertThrows(IllegalArgumentException::class.java) { state.press("Invalid", false, 0) }
    }
}
