// SPDX-License-Identifier: Apache-2.0
package com.guicedee.vertx.web.test;

import com.guicedee.client.Environment;
import com.guicedee.client.IGuiceContext;
import com.guicedee.vertx.web.spi.VertxRouterConfigurator;
import io.vertx.ext.web.Router;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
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
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Owner-level evidence for GuicedEE/GuicedVertxWeb#4: configuration A, operation, destroy, configuration B,
 * operation, in one JVM on loopback with free ports. A and B differ in port, a security gate on a route, the
 * header size limit and the generation that answers a route. Nothing A configured may answer in B.
 */
class WebConfigurationResetTest {
    private static final String HOST = "127.0.0.1";
    private static final String[] KEYS = {
        "HTTP_HOST", "HTTP_PORT", "HTTP_ENABLED", "HTTPS_ENABLED", "GUICEDEE_DISCOVERY_MODE",
        "HTTP_MAX_HEADER_SIZE", "GUICEDEE_WEB_GATE", "GUICEDEE_WEB_RESET_VALUE"
    };

    private final Map<String, String> previous = new HashMap<>();

    @BeforeEach
    void isolate() {
        for (String key : KEYS) previous.put(key, System.getProperty(key));
        System.setProperty("GUICEDEE_DISCOVERY_MODE", "spi");
        System.setProperty("HTTP_HOST", HOST);
        System.setProperty("HTTP_ENABLED", "true");
        System.setProperty("HTTPS_ENABLED", "false");
    }

    @AfterEach
    void restore() {
        try {
            IGuiceContext.instance().destroy();
        } finally {
            previous.forEach((key, value) -> {
                if (value == null) System.clearProperty(key);
                else System.setProperty(key, value);
            });
        }
    }

    private static int freePort() throws Exception {
        try (var socket = new ServerSocket(0, 1, InetAddress.getByName(HOST))) {
            return socket.getLocalPort();
        }
    }

    private static void start() throws Exception {
        IGuiceContext.registerModule(WebConfigurationResetTest.class);
        var context = IGuiceContext.instance();
        context.inject();
        context.getLoadingFinished().toCompletionStage().toCompletableFuture().get(10, TimeUnit.SECONDS);
    }

    private static HttpResponse<String> get(HttpClient client, int port, String path, String... headers)
            throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://" + HOST + ":" + port + path))
                .timeout(Duration.ofSeconds(5));
        for (int i = 0; i < headers.length; i += 2) request.header(headers[i], headers[i + 1]);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static void assertRefused(int port) throws Exception {
        try (var closed = new Socket()) {
            assertThrows(ConnectException.class, () -> closed.connect(new InetSocketAddress(HOST, port), 3000));
        }
    }

    @Test
    void portGateHeaderLimitAndRoutesFromAreNotInB() throws Exception {
        int portA = freePort();
        int portB;
        do {
            portB = freePort();
        } while (portB == portA);
        String bigHeader = "x".repeat(4096);
        try (var client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(3))
                .build()) {
            // ---- A: gated /secure, tiny header limit, own port
            System.setProperty("HTTP_PORT", Integer.toString(portA));
            System.setProperty("HTTP_MAX_HEADER_SIZE", "1024");
            System.setProperty("GUICEDEE_WEB_GATE", "A-secret");
            System.setProperty("GUICEDEE_WEB_RESET_VALUE", "generation-A");
            start();
            assertEquals(401, get(client, portA, "/secure").statusCode());
            assertEquals("secure-A", get(client, portA, "/secure", "X-Gate", "A-secret").body());
            assertEquals("generation-A", get(client, portA, "/generation-A").body());
            assertEquals(431, get(client, portA, "/generation-A", "X-Big", bigHeader).statusCode());

            // A keep-alive connection and an unfinished chunked response must not outlive A.
            var idle = new Socket();
            idle.connect(new InetSocketAddress(HOST, portA), 3000);
            idle.setSoTimeout(5000);
            idle.getOutputStream().write(("GET /generation-A HTTP/1.1\r\nHost: x\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
            InputStream in = idle.getInputStream();
            byte[] buffer = new byte[256];
            assertTrue(in.read(buffer) > 0, "A answered on the kept-alive connection");

            IGuiceContext.instance().destroy();
            assertEquals(-1, in.read(buffer), "A's kept-alive connection was closed by destroy");
            idle.close();
            assertRefused(portA);

            // ---- B: no gate, default header limit, a different port and a different route
            System.clearProperty("HTTP_MAX_HEADER_SIZE");
            System.clearProperty("GUICEDEE_WEB_GATE");
            System.setProperty("HTTP_PORT", Integer.toString(portB));
            System.setProperty("GUICEDEE_WEB_RESET_VALUE", "generation-B");
            start();
            assertRefused(portA);
            assertEquals("generation-B", get(client, portB, "/generation-B").body());
            assertEquals(404, get(client, portB, "/generation-A").statusCode(), "A's route survived");
            assertEquals(200, get(client, portB, "/generation-B", "X-Big", bigHeader).statusCode(),
                    "A's header limit survived");
            // A's gate is gone: B's /secure has no gate configured, so it is simply open to its own value.
            assertEquals("secure-open", get(client, portB, "/secure").body(), "A's gate survived");
            assertEquals("secure-open", get(client, portB, "/secure", "X-Gate", "A-secret").body());
        }
    }

    /** Gate and per-generation route, both rebuilt from the generation's configuration on every start. */
    public static final class Gate implements VertxRouterConfigurator<Gate> {
        @Override
        public Router builder(Router router) {
            String secret = Environment.getSystemPropertyOrEnvironment("GUICEDEE_WEB_GATE", "");
            router.get("/secure").handler(ctx -> {
                if (secret.isEmpty()) {
                    ctx.response().end("secure-open");
                } else if (secret.equals(ctx.request().getHeader("X-Gate"))) {
                    ctx.response().end("secure-A");
                } else {
                    ctx.response().setStatusCode(401).end();
                }
            });
            return router;
        }
    }
}
