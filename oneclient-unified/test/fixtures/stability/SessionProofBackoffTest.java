package org.polyfrost.polyplus.client.network.http;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

public final class SessionProofBackoffTest {
    public static void main(String[] args) {
        UUID account = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        AtomicLong time = new AtomicLong(Long.MAX_VALUE - TimeUnit.SECONDS.toNanos(12));
        SessionProofBackoff retry = new SessionProofBackoff(time::get);
        assert !retry.paused(account, "first");
        for (int seconds : new int[]{30,60,120,240,300,300,300,300}) {
            retry.failed(account, "first", true);
            for (int i = 0; i < 673; i++) assert retry.paused(account, "first");
            assert !retry.paused(other, "first");
            assert !retry.paused(account, "new");
            time.addAndGet(TimeUnit.SECONDS.toNanos(seconds) - 1);
            assert retry.paused(account, "first");
            time.incrementAndGet();
            assert !retry.paused(account, "first");
        }
        for (int seconds : new int[]{2,4,8,16,32,60,60}) {
            retry.failed(account, "new", false);
            assert retry.paused(account, "new");
            time.addAndGet(TimeUnit.SECONDS.toNanos(seconds) - 1);
            assert retry.paused(account, "new");
            time.incrementAndGet();
            assert !retry.paused(account, "new");
        }
        retry.failed(account, "new", true);
        retry.succeeded();
        assert !retry.paused(account, "new");
        retry.failed(account, "new", false);
        time.addAndGet(TimeUnit.SECONDS.toNanos(2));
        assert !retry.paused(account, "new");
    }
}
