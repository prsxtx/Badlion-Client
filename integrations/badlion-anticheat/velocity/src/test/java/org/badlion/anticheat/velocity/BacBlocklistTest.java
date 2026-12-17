package org.badlion.anticheat.velocity;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BacBlocklistTest {
    @Test void validatesBodyAndEnforcesTheDeadlineAfterHeaders() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var unblock = new CountDownLatch(1);
        var sentHeaders = new CountDownLatch(1);
        var id = UUID.randomUUID();
        server.createContext("/valid", exchange -> {
            try (exchange) {
                exchange.getResponseHeaders().set("Content-Type", "Text/Plain; charset=utf-8");
                exchange.sendResponseHeaders(200, 0);
                exchange.getResponseBody().write(id.toString().getBytes(StandardCharsets.US_ASCII));
            }
        });
        server.createContext("/large", exchange -> {
            try (exchange) {
                exchange.getResponseHeaders().set("Content-Type", "text/plain");
                exchange.sendResponseHeaders(200, 0);
                exchange.getResponseBody().write(new byte[740_001]);
            }
        });
        server.createContext("/slow", exchange -> {
            try (exchange) {
                exchange.getResponseHeaders().set("Content-Type", "text/plain");
                exchange.sendResponseHeaders(200, 0);
                exchange.getResponseBody().write('1');
                exchange.getResponseBody().flush();
                sentHeaders.countDown();
                try { unblock.await(5, TimeUnit.SECONDS); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            }
        });
        server.start();
        try {
            var client = new BacBlocklist();
            var url = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
            assertEquals(Set.of(id), client.download(url.resolve("/valid"), Duration.ofSeconds(3)).get());
            assertThrows(ExecutionException.class, () -> client.download(url.resolve("/large"), Duration.ofSeconds(3)).get());
            var stalled = client.download(url.resolve("/slow"), Duration.ofSeconds(1));
            assertTrue(sentHeaders.await(1, TimeUnit.SECONDS));
            var failure = assertThrows(ExecutionException.class, () -> stalled.get(3, TimeUnit.SECONDS));
            assertInstanceOf(TimeoutException.class, failure.getCause());
            assertThrows(IllegalArgumentException.class, () -> BacBlocklist.parse("1-2-3-4-5"));
        } finally {
            unblock.countDown();
            server.stop(0);
        }
    }
}
