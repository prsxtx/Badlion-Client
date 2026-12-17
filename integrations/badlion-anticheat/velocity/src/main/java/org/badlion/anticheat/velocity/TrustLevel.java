package org.badlion.anticheat.velocity;

enum TrustLevel {
    UNVERIFIED, VERIFYING, CLIENT_VERIFIED, ENHANCED_VERIFIED, DEGRADED, EXPIRED, REJECTED;

    boolean admits(boolean enhancedRequired) {
        return this == ENHANCED_VERIFIED || (this == CLIENT_VERIFIED && !enhancedRequired);
    }

    static TrustLevel from(boolean authentic, boolean blocked, boolean freshList, boolean verifying,
                           boolean hasSession, boolean valid, boolean signed) {
        if (blocked || !authentic) return REJECTED;
        if (hasSession && !valid) return EXPIRED;
        if (!freshList) return DEGRADED;
        if (!hasSession) return verifying ? VERIFYING : UNVERIFIED;
        return signed ? ENHANCED_VERIFIED : CLIENT_VERIFIED;
    }
}
