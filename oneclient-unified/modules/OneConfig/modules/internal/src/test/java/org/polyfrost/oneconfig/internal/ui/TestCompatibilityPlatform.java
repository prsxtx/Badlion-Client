/*
 * This file is part of OneConfig.
 * OneConfig - Next Generation Config Library for Minecraft: Java Edition
 * Copyright (C) 2021~2024 Polyfrost.
 *   <https://polyfrost.org> <https://github.com/Polyfrost/>
 *
 * DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS FILE HEADER.
 *
 *   OneConfig is licensed under the terms of version 3 of the GNU Lesser
 * General Public License as published by the Free Software Foundation, AND
 * under the Additional Terms Applicable to OneConfig, as published by Polyfrost,
 * either version 1.0 of the Additional Terms, or (at your option) any later
 * version.
 *
 *   This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 *   You should have received a copy of the GNU Lesser General Public
 * License.  If not, see <https://www.gnu.org/licenses/>. You should
 * have also received a copy of the Additional Terms Applicable
 * to OneConfig, as published by Polyfrost. If not, see
 * <https://polyfrost.org/legal/oneconfig/additional-terms>
 */

package org.polyfrost.oneconfig.internal.ui;

import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.polyfrost.oneconfig.api.platform.v1.CompatibilityPlatform;
import org.polyfrost.oneconfig.api.platform.v1.Keys;
import org.polyfrost.oneconfig.api.platform.v1.ModInfo;
import org.polyfrost.oneconfig.api.platform.v1.Options;

public final class TestCompatibilityPlatform implements CompatibilityPlatform {
    private static final Keys TEST_KEYS = new Keys() {
        @Override public String keyName(int key) { return Integer.toString(key); }
        @Override public String mouseName(int button) { return Integer.toString(button); }
        @Override public int getKeyA() { return 'A'; }
        @Override public int getKeyC() { return 'C'; }
        @Override public int getKeyD() { return 'D'; }
        @Override public int getKeyE() { return 'E'; }
        @Override public int getKeyF() { return 'F'; }
        @Override public int getKeyH() { return 'H'; }
        @Override public int getKeyL() { return 'L'; }
        @Override public int getKeyR() { return 'R'; }
        @Override public int getKeyV() { return 'V'; }
        @Override public int getKeyX() { return 'X'; }
        @Override public int getKeyY() { return 'Y'; }
        @Override public int getKeyZ() { return 'Z'; }
        @Override public int getKeyDelete() { return 261; }
        @Override public int getKeyLeftShift() { return 340; }
        @Override public int getKeyRightShift() { return 344; }
        @Override public int getKeyLeftControl() { return 341; }
        @Override public int getKeyRightControl() { return 345; }
        @Override public int getKeyLeftAlt() { return 342; }
        @Override public int getKeyRightAlt() { return 346; }
        @Override public int getKeyLeftSuper() { return 343; }
        @Override public int getKeyRightSuper() { return 347; }
        @Override public int getMouseButtonLeft() { return 0; }
    };

    @Override
    public void displayChatMessage(Component text) {
    }

    @Override
    public Set<ModInfo> getMods() {
        return Set.of();
    }

    @Override
    public boolean isDevelopment() {
        return true;
    }

    @Override
    public String version() {
        return "test";
    }

    @Override
    public String loader() {
        return "test";
    }

    @Override
    public Options options() {
        throw new UnsupportedOperationException("no game options in tests");
    }

    @Override
    public Keys keys() {
        return TEST_KEYS;
    }

    @Override
    public long windowHandle() {
        return 0L;
    }

    @Override
    public int fps() {
        return 0;
    }

    @Override
    public String resolveComponent(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    @Override
    public Object wrapPlatformComponent(Object component) {
        return component;
    }
}
