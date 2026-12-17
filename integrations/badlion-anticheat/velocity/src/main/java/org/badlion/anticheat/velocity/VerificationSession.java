package org.badlion.anticheat.velocity;

import org.badlion.anticheat.IntegrityProtocol;

final class VerificationSession {
    static final long RECHECK_MS = 30_000;
    static final long RESPONSE_MS = 15_000;

    private long verifiedAt;
    private long profileExpiresAt;
    private long deadline;
    private byte[] nonce;
    private boolean processing;
    private boolean announced;
    private Profiles.Profile approval;

    VerificationSession(long now, long profileExpiresAt) {
        this.verifiedAt = now;
        this.profileExpiresAt = profileExpiresAt;
    }

    VerificationSession(long now, Profiles.Profile approval) {
        this(now, approval.expiresAt());
        this.approval = approval;
    }

    synchronized Profiles.Profile approval() {
        return approval;
    }

    synchronized long expiresAt() {
        long expiry = Math.min(profileExpiresAt, verifiedAt + RECHECK_MS + RESPONSE_MS);
        return nonce == null ? expiry : Math.min(deadline, expiry);
    }

    synchronized boolean valid(long now) {
        return now < expiresAt();
    }

    synchronized boolean announce() {
        if (announced) return false;
        announced = true;
        return true;
    }

    synchronized byte[] nextChallenge(long now) {
        if (nonce != null || !valid(now) || now < verifiedAt + RECHECK_MS) return null;
        nonce = IntegrityProtocol.challenge();
        deadline = now + RESPONSE_MS;
        return nonce.clone();
    }

    synchronized byte[] takeChallenge(long now) {
        if (nonce == null || processing || !valid(now)) return null;
        processing = true;
        return nonce.clone();
    }

    synchronized boolean renew(long now, long approvedUntil) {
        if (!processing || !valid(now) || now >= approvedUntil) return false;
        verifiedAt = now;
        profileExpiresAt = approvedUntil;
        nonce = null;
        processing = false;
        return true;
    }

    synchronized boolean renew(long now, Profiles.Profile profile) {
        if (!renew(now, profile.expiresAt())) return false;
        approval = profile;
        return true;
    }
}
