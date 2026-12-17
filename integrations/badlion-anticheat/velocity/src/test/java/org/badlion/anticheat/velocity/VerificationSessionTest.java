package org.badlion.anticheat.velocity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VerificationSessionTest {
    @Test void takesEachChallengeOnceAndRefusesLateCompletion() {
        var session = new VerificationSession(1_000, Long.MAX_VALUE);
        assertNull(session.nextChallenge(30_999));
        var nonce = session.nextChallenge(31_000);
        assertNotNull(nonce);
        assertArrayEquals(nonce, session.takeChallenge(31_500));
        assertNull(session.takeChallenge(31_500));
        assertFalse(session.renew(46_000, Long.MAX_VALUE));
        assertFalse(session.valid(46_000));
    }

    @Test void renewsOnlyWhenBothProfilesAndTheSessionAreStillValid() {
        var session = new VerificationSession(1_000, 32_000);
        assertNotNull(session.nextChallenge(31_000));
        assertNotNull(session.takeChallenge(31_100));
        assertTrue(session.renew(31_500, 60_000));
        assertEquals(60_000, session.expiresAt());
        assertNull(session.nextChallenge(60_000));
        assertFalse(session.renew(60_000, 90_000));

        var expired = new VerificationSession(1_000, 32_000);
        expired.nextChallenge(31_000);
        expired.takeChallenge(31_100);
        assertFalse(expired.renew(32_000, 60_000));
    }
}
