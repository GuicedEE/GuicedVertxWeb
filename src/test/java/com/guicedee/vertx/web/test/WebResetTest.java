// SPDX-License-Identifier: Apache-2.0
package com.guicedee.vertx.web.test;

import com.guicedee.client.Environment;
import com.guicedee.client.IGuiceContext;
import com.guicedee.vertx.web.spi.VertxRouterConfigurator;
import io.vertx.ext.web.Router;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.BindException;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

public class WebResetTest {
    private static final String HOST = "127.0.0.1";

    @Test
    void rebindsHttpWithFreshRoutesAfterDestroy() throws Exception {
        var context = IGuiceContext.instance();
        Map<String, String> previous = new HashMap<>();
        try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build()) {
            set(previous, "HTTP_HOST", HOST);
            set(previous, "HTTP_ENABLED", "true");
            set(previous, "HTTPS_ENABLED", "false");
            set(previous, "GUICEDEE_DISCOVERY_MODE", "spi");
            int port;
            try (var occupied = new ServerSocket(0, 1, InetAddress.getByName(HOST))) {
                port = occupied.getLocalPort();
                set(previous, "HTTP_PORT", Integer.toString(port));
                var failure = assertThrows(ExecutionException.class, () -> start(context));
                assertInstanceOf(BindException.class, failure.getCause());
            } finally {
                context.destroy();
            }
            set(previous, "GUICEDEE_WEB_RESET_VALUE", "generation-A");
            start(context);
            assertEquals("generation-A", request(client, port, "/generation-A").body());
            try (var stream = new Socket()) {
                stream.connect(new InetSocketAddress(HOST, port), 3000);
                stream.setSoTimeout(5000);
                stream.getOutputStream().write(("GET /stream HTTP/1.1\r\nHost: " + HOST + "\r\n\r\n")
                        .getBytes(StandardCharsets.US_ASCII));
                var input = new BufferedReader(new InputStreamReader(stream.getInputStream(), StandardCharsets.US_ASCII));
                String line;
                do {
                    line = input.readLine();
                    assertNotNull(line, "Stream closed before returning a chunk");
                } while (!line.equals("generation-A"));
                assertEquals("", input.readLine(), "Missing chunk terminator");
                context.destroy();
                assertNull(input.readLine(), "Old stream remained open");
            }
            try (var closed = new Socket()) {
                assertThrows(ConnectException.class, () -> closed.connect(new InetSocketAddress(HOST, port), 3000));
            }
            System.setProperty("GUICEDEE_WEB_RESET_VALUE", "generation-B");
            start(context);
            assertEquals("generation-B", request(client, port, "/generation-B").body());
            assertEquals(404, request(client, port, "/generation-A").statusCode());
        } finally {
            context.destroy();
            previous.forEach((key, value) -> {
                if (value == null) System.clearProperty(key);
                else System.setProperty(key, value);
            });
        }
    }

    private static void set(Map<String, String> previous, String key, String value) {
        previous.put(key, System.setProperty(key, value));
    }

    private static void start(IGuiceContext context) throws Exception {
        IGuiceContext.registerModule(WebResetTest.class);
        context.inject();
        context.getLoadingFinished().toCompletionStage().toCompletableFuture().get(10, TimeUnit.SECONDS);
    }

    private static HttpResponse<String> request(HttpClient client, int port, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://" + HOST + ":" + port + path))
                .timeout(Duration.ofSeconds(5)).build(), HttpResponse.BodyHandlers.ofString());
    }

    public static final class Routes implements VertxRouterConfigurator<Routes> {
        @Override
        public Router builder(Router router) {
            String generation = Environment.getSystemPropertyOrEnvironment("GUICEDEE_WEB_RESET_VALUE", "default");
            router.get("/" + generation).handler(ctx -> ctx.response().end(generation));
            router.get("/stream").handler(ctx -> ctx.response().setChunked(true).write(generation + "\n"));
            return router;
        }
    }
}
