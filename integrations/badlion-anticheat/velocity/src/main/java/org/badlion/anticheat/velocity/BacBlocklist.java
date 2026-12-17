package org.badlion.anticheat.velocity;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Read-only snapshot. The proxy never receives a moderation credential. */
final class BacBlocklist {
    private static final int MAX_BYTES = 20_000 * 37;
    private static final long REFRESH_MS = 15_000;
    private static final long FRESH_MS = 60_000;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private long nextRefresh = System.nanoTime();
    private boolean refreshing;
    private volatile Snapshot snapshot = new Snapshot(Set.of(), 0);

    boolean available() {
        return System.currentTimeMillis() < freshUntil();
    }

    long freshUntil() {
        return snapshot.fetchedAt() + FRESH_MS;
    }

    boolean blocked(UUID account) {
        return snapshot.accounts().contains(account);
    }

    synchronized void refresh(URI url) {
        long now = System.nanoTime();
        if (refreshing || now - nextRefresh < 0) return;
        nextRefresh = now + TimeUnit.MILLISECONDS.toNanos(REFRESH_MS);
        refreshing = true;
        download(url, Duration.ofSeconds(7)).whenComplete((accounts, error) -> finishRefresh(accounts));
    }

    private synchronized void finishRefresh(Set<UUID> accounts) {
        if (accounts != null) snapshot = new Snapshot(accounts, System.currentTimeMillis());
        refreshing = false;
    }

    CompletableFuture<Set<UUID>> download(URI url, Duration timeout) {
        var request = HttpRequest.newBuilder(url).timeout(timeout).GET().build();
        var body = new BoundedBody();
        var download = http.sendAsync(request, response -> {
            String type = response.headers().firstValue("Content-Type").orElse("").split(";", 2)[0].trim();
            if (response.statusCode() != 200 || !type.equalsIgnoreCase("text/plain")) {
                body.fail(new IOException("Unexpected BAC blocklist response"));
            }
            return body;
        });
        return download.thenApply(response -> parse(new String(response.body(), StandardCharsets.US_ASCII)))
            .orTimeout(timeout.toMillis(), TimeUnit.MILLISECONDS)
            .whenComplete((accounts, error) -> {
                if (error == null) return;
                body.fail(error);
                download.cancel(true);
            });
    }

    private static final class BoundedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private final CompletableFuture<byte[]> result = new CompletableFuture<>();
        private final AtomicReference<Flow.Subscription> subscription = new AtomicReference<>();

        @Override public CompletableFuture<byte[]> getBody() { return result; }

        @Override public void onSubscribe(Flow.Subscription value) {
            subscription.set(value);
            if (result.isDone()) value.cancel();
            else value.request(Long.MAX_VALUE);
        }

        @Override public void onNext(List<ByteBuffer> buffers) {
            if (result.isDone()) return;
            for (ByteBuffer buffer : buffers) {
                if (buffer.remaining() > MAX_BYTES - bytes.size()) {
                    fail(new IOException("BAC blocklist exceeds the size limit"));
                    return;
                }
                byte[] chunk = new byte[buffer.remaining()];
                buffer.get(chunk);
                bytes.writeBytes(chunk);
            }
        }

        @Override public void onError(Throwable error) { fail(error); }
        @Override public void onComplete() { result.complete(bytes.toByteArray()); }

        private void fail(Throwable error) {
            result.completeExceptionally(error);
            Flow.Subscription active = subscription.get();
            if (active != null) active.cancel();
        }
    }

    static Set<UUID> parse(String text) {
        var accounts = new HashSet<UUID>();
        for (String line : text.lines().toList()) {
            UUID id = UUID.fromString(line);
            if (!id.toString().equals(line)) throw new IllegalArgumentException("Invalid BAC account UUID");
            accounts.add(id);
        }
        return Set.copyOf(accounts);
    }

    private record Snapshot(Set<UUID> accounts, long fetchedAt) {}
}
