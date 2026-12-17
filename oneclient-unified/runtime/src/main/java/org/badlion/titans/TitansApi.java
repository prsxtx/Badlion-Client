package org.badlion.titans;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Collection;
import java.util.HexFormat;
import java.util.Set;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.ExecutionException;

/**
 * Version-independent adaptation of Titans CosmeticApi (CC0-1.0).
 * Minecraft credentials stay inside the platform SessionJoiner, never in a service request.
 */
public final class TitansApi implements AutoCloseable {
    @FunctionalInterface public interface SessionJoiner { void join(String serverId) throws Exception; }
    public static final class Failure extends IOException {
        private final int status;
        private final long retryAfterMillis;
        Failure(int status, long retryAfterMillis) { super("Cosmetics service HTTP " + status); this.status = status; this.retryAfterMillis = retryAfterMillis; }
        public int status() { return status; }
        public long retryAfterMillis() { return retryAfterMillis; }
    }
    private static final int MAX_RESPONSE = 512 * 1024;
    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(8);
    private final URI root;
    private final UUID account;
    private final String name;
    private final SessionJoiner joiner;
    private final ExecutorService executor;
    private final HttpClient http;
    private volatile boolean closed;
    private volatile String token;
    private long expiresNanos;

    public TitansApi(String endpoint, UUID account, String name, SessionJoiner joiner) {
        root = endpoint(endpoint);
        if (account == null || name == null || !name.matches("[A-Za-z0-9_]{1,16}")) throw new IllegalArgumentException("Invalid Minecraft identity");
        this.account = account; this.name = name; this.joiner = joiner;
        executor = Executors.newCachedThreadPool(task -> { Thread thread = new Thread(task, "Badlion-Cosmetics-HTTP"); thread.setDaemon(true); return thread; });
        http = HttpClient.newBuilder().executor(executor).connectTimeout(Duration.ofSeconds(4)).followRedirects(HttpClient.Redirect.NEVER).build();
    }

    public static URI endpoint(String value) {
        URI uri;
        try { uri = URI.create(value.trim()); } catch (RuntimeException invalid) { throw new IllegalArgumentException("Invalid service address"); }
        String host = uri.getHost();
        boolean local = "localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host) || "[::1]".equals(host) || "::1".equals(host);
        if (host == null || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null
                || !("https".equalsIgnoreCase(uri.getScheme()) || local && "http".equalsIgnoreCase(uri.getScheme()))
                || uri.getPort() == 0 || uri.getPort() > 65535) throw new IllegalArgumentException("Use an HTTPS service address");
        return URI.create(uri.toString().replaceAll("/+$", "") + "/");
    }

    public UUID accountId() { return account; }
    public JsonObject catalog() throws Exception { return request("GET", "v1/catalog", null, false); }
    public JsonObject staffCosmetics(JsonObject body) throws Exception { return authenticated("POST", "v1/staff-cosmetics", body); }
    public ServerAccount account() throws Exception { return ServerAccount.verified(authenticated("GET", "v1/account", null), account, name); }
    public ServerPremium premiumAccount(ServerAccount authority) throws Exception {
        if(authority==null||!authority.uuid().equals(account)||!authority.fresh())throw new IllegalArgumentException("Current account authority required");
        JsonObject body=new JsonObject();body.addProperty("action","dashboard");
        return ServerPremium.verified(premium(body),authority);
    }
    public JsonObject snapshot(Collection<UUID> players) throws Exception {
        if (players.size() > 128) throw new IllegalArgumentException("At most 128 visible players");
        JsonArray ids = new JsonArray(); for (UUID id : players) ids.add(new com.google.gson.JsonPrimitive(id.toString()));
        JsonObject body = new JsonObject(); body.add("uuids", ids);
        return request("POST", "v1/profiles", body, false);
    }
    public void publish(JsonObject selection) throws Exception { authenticated("PUT", "v1/profile", selection); }
    public JsonObject cosmeticActivity(Collection<UUID> players, String cursor) throws Exception {
        if (players.isEmpty() || players.size() > 1024) throw new IllegalArgumentException("Invalid activity subscription size");
        JsonArray ids = new JsonArray();
        for (UUID id : players) ids.add(new com.google.gson.JsonPrimitive(id.toString()));
        JsonObject body = new JsonObject();
        body.add("uuids", ids);
        body.addProperty("cursor", cursor);
        return request("POST", "v1/cosmetic-activity", body, false);
    }
    public void withdraw() throws Exception {
        if (token == null) return;
        try { request("DELETE", "v1/profile", null, true); }
        catch (Failure failed) { if (failed.status != 401) throw failed; token = null; }
    }
    public JsonObject friends() throws Exception { return authenticated("GET", "v1/friends", null); }
    /** Withdraw cached presence without initiating a new Minecraft session proof during shutdown. */
    public void offline() throws Exception {
        if (token == null) return;
        try { request("DELETE", "v1/friends/presence", null, true); }
        catch (Failure failed) { if (failed.status != 401) throw failed; token = null; }
    }
    public JsonObject friendAction(String method, String route, JsonObject body) throws Exception {
        if (!Set.of("v1/friends/request", "v1/friends/respond", "v1/friends/link", "v1/friends/block", "v1/friends/presence").contains(route)
                || !Set.of("POST", "PUT", "DELETE").contains(method)) throw new IllegalArgumentException("Invalid friend action");
        if (route.equals("v1/friends/presence") && method.equals("DELETE")) { offline(); return new JsonObject(); }
        return authenticated(method, route, body);
    }
    public JsonObject sprays(JsonObject body) throws Exception { return authenticated("POST", "v1/sprays", body); }
    public JsonObject community(JsonObject body) throws Exception { return authenticated("POST", "v1/community", body); }
    public JsonObject premium(JsonObject body) throws Exception { return authenticated("POST", "v1/premium", body); }
    public JsonObject reportIssue(JsonObject body) throws Exception { return authenticated("POST", "v1/issues", body); }
    public JsonObject ownIssues() throws Exception { return authenticated("GET", "v1/issues", null); }
    public JsonObject configs(String method, String route, JsonObject body, boolean privateRoute) throws Exception {
        if (!(route.equals("v1/configs") || route.equals("v1/configs/list")
                || route.matches("v1/configs/TITANS-[A-Z0-9]{8}(/(history|download|revisions/[1-9][0-9]{0,6}))?"))
                || !Set.of("GET", "POST", "PUT", "DELETE").contains(method)) throw new IllegalArgumentException("Invalid config action");
        return privateRoute ? authenticated(method, route, body) : request(method, route, body, false);
    }

    private JsonObject authenticated(String method, String route, JsonObject body) throws Exception {
        for (int attempt = 0; attempt < 2; attempt++) {
            authenticate();
            try { return request(method, route, body, true); }
            catch (Failure failed) { if (failed.status != 401 || attempt == 1) throw failed; token = null; }
        }
        throw new IOException("Minecraft proof failed");
    }

    private synchronized void authenticate() throws Exception {
        if (closed) throw new IOException("Cosmetics connection closed");
        if (token != null && expiresNanos - System.nanoTime() > Duration.ofMinutes(1).toNanos()) return;
        try (SessionJoinCoordinator.Guard guard = SessionJoinCoordinator.acquire(account, Duration.ofSeconds(20))) {
            JsonObject body = new JsonObject(); body.addProperty("uuid", account.toString()); body.addProperty("name", name);
            JsonObject challenge = request("POST", "v1/auth/challenge", body, false);
            String id = challenge.get("challengeId").getAsString(), serverId = challenge.get("serverId").getAsString();
            long challengeRemaining = challenge.get("expiresAt").getAsBigDecimal().longValueExact() - System.currentTimeMillis();
            if (!id.matches("[A-Za-z0-9_-]{32}") || challengeRemaining <= 0 || challengeRemaining > 120_000) throw new IOException("Invalid cosmetic challenge");
            String expected = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(("adin-cosmetics:v1:" + id).getBytes(StandardCharsets.UTF_8)));
            if (!expected.equals(serverId)) throw new IOException("Cosmetic challenge hash mismatch");
            joiner.join(serverId);
            JsonObject proof = new JsonObject(); proof.addProperty("challengeId", id);
            JsonObject result = request("POST", "v1/auth/verify", proof, false);
            String candidate = result.get("token").getAsString();
            long remaining = result.get("expiresAt").getAsBigDecimal().longValueExact() - System.currentTimeMillis();
            if (!candidate.matches("[A-Za-z0-9_-]{43}") || remaining < 60_000 || remaining > Duration.ofDays(1).toMillis()) throw new IOException("Invalid cosmetic session");
            if (closed) throw new IOException("Cosmetics connection closed");
            token = candidate; expiresNanos = System.nanoTime() + Duration.ofMillis(remaining).toNanos();
        }
    }

    private JsonObject request(String method, String route, JsonObject body, boolean authenticated) throws Exception {
        if (closed) throw new IOException("Cosmetics connection closed");
        Duration timeout = route.equals("v1/cosmetic-activity") ? Duration.ofSeconds(35) : HTTP_TIMEOUT;
        HttpRequest.Builder builder = HttpRequest.newBuilder(root.resolve(route)).timeout(timeout).header("Accept", "application/json");
        if (authenticated) {
            String current = token;
            if (current == null) throw new IOException("Cosmetics sign-in required");
            builder.header("Authorization", "Bearer " + current);
        }
        byte[] payload = body == null ? new byte[0] : body.toString().getBytes(StandardCharsets.UTF_8);
        if (payload.length > 256_000) throw new IOException("Cosmetics request too large");
        if (body != null) builder.header("Content-Type", "application/json");
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(payload));
        var pending = http.sendAsync(builder.build(), info -> new LimitedBody());
        HttpResponse<byte[]> response;
        try { response = pending.get(timeout.toMillis(), TimeUnit.MILLISECONDS); }
        catch (TimeoutException expired) { pending.cancel(true); throw new java.net.http.HttpTimeoutException("Cosmetics response timed out"); }
        catch (InterruptedException cancelled) { pending.cancel(true); Thread.currentThread().interrupt(); throw cancelled; }
        catch (ExecutionException failed) {
            if (failed.getCause() instanceof Exception error) throw error;
            throw new IOException("Cosmetics request failed", failed.getCause());
        }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                long retry = 0;
                try { retry = Math.min(60, Math.max(0, Long.parseLong(response.headers().firstValue("Retry-After").orElse("0")))) * 1000; }
                catch (NumberFormatException ignored) { }
                throw new Failure(response.statusCode(), retry);
            }
            byte[] bytes = response.body();
            if (bytes.length > MAX_RESPONSE) throw new IOException("Cosmetics response too large");
            try { return new JsonParser().parse(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject(); }
            catch (RuntimeException invalid) { throw new IOException("Invalid cosmetics response", invalid); }
    }
    // Bound the subscriber while bytes arrive; waiting for a streamed body would evade request timeout.
    private static final class LimitedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final HttpResponse.BodySubscriber<byte[]> target = HttpResponse.BodySubscribers.ofByteArray();
        private Flow.Subscription subscription;
        private int size;
        private boolean failed;
        @Override public CompletionStage<byte[]> getBody() { return target.getBody(); }
        @Override public void onSubscribe(Flow.Subscription value) { subscription = value; target.onSubscribe(value); }
        @Override public void onNext(List<ByteBuffer> buffers) {
            if (failed) return;
            for (ByteBuffer buffer : buffers) {
                if (buffer.remaining() > MAX_RESPONSE - size) {
                    failed = true; subscription.cancel(); target.onError(new IOException("Cosmetics response too large")); return;
                }
                size += buffer.remaining();
            }
            target.onNext(buffers);
        }
        @Override public void onError(Throwable error) { target.onError(error); }
        @Override public void onComplete() { if (!failed) target.onComplete(); }
    }
    @Override public void close() { closed = true; token = null; executor.shutdownNow(); }
}
