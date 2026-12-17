package org.polyfrost.oneconfig.internal.ui;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.polyfrost.oneconfig.api.event.v1.EventManager;
import org.polyfrost.oneconfig.api.event.v1.events.KeyInputEvent;
import org.polyfrost.oneconfig.api.event.v1.events.MouseInputEvent;
import org.polyfrost.oneconfig.api.event.v1.events.TickEvent;
import org.polyfrost.oneconfig.api.ui.v1.keybind.KeybindManager;
import org.polyfrost.oneconfig.api.ui.v1.keybind.OneConfigKeybind;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KeybindTransitionsTest {
    @Test
    void keyboardTapBetweenTicksFiresOnceAndReleases() {
        List<Boolean> transitions = new ArrayList<>();
        OneConfigKeybind binding = new OneConfigKeybind(new int[]{75}, null, (byte) 0, 0L, down -> {
            transitions.add(down);
            return true;
        });
        KeybindManager.register(binding);
        try {
            EventManager.INSTANCE.post(new KeyInputEvent(75, (char) 0, KeyInputEvent.PRESSED));
            EventManager.INSTANCE.post(new KeyInputEvent(75, (char) 0, KeyInputEvent.REPEAT));
            EventManager.INSTANCE.post(new KeyInputEvent(75, (char) 0, KeyInputEvent.RELEASED));
            EventManager.INSTANCE.post(TickEvent.End.INSTANCE);
            assertEquals(List.of(true, false), transitions);
        } finally {
            KeybindManager.unregister(binding);
        }
    }

    @Test
    void mouseTapBetweenTicksFiresOnceAndReleases() {
        List<Boolean> transitions = new ArrayList<>();
        OneConfigKeybind binding = new OneConfigKeybind(null, new int[]{2}, (byte) 0, 0L, down -> {
            transitions.add(down);
            return true;
        });
        KeybindManager.register(binding);
        try {
            EventManager.INSTANCE.post(new MouseInputEvent(2, MouseInputEvent.PRESSED));
            EventManager.INSTANCE.post(new MouseInputEvent(2, MouseInputEvent.RELEASED));
            EventManager.INSTANCE.post(TickEvent.End.INSTANCE);
            assertEquals(List.of(true, false), transitions);
        } finally {
            KeybindManager.unregister(binding);
        }
    }
}
