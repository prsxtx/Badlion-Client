package org.badlion.anticheat.paper;

import java.util.Locale;

enum DetectionMode {
    DISABLED, OBSERVE, ALERT, REVIEW, ENFORCE;

    static DetectionMode parse(String value) {
        var mode = valueOf(value.trim().toUpperCase(Locale.ROOT));
        if (mode == ENFORCE) throw new IllegalArgumentException("BAC enforcement requires a calibrated and approved build");
        return mode;
    }
}
