// SPDX-License-Identifier: Apache-2.0
package com.guicedee.vertx.web.test;

import com.guicedee.vertx.web.spi.HttpOptionsOverrides;

import com.guicedee.client.Environment;
import com.guicedee.client.annotations.HttpServerDefaults;
import io.vertx.core.http.HttpServerOptions;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HttpOptionsOverridesTest {
    @HttpServerDefaults(http2ConnectionWindowSize = "131072", acceptBacklog = "TEST_BACKLOG", tcpNoDelay = "false", metricsName = "api",
            webSocketSubProtocols = "chat, test", clientAuth = "request", compression = "{\"threshold\":789}",
            compressors = "gzip,deflate", initialSettings = "{\"maxConcurrentStreams\":42}")
    @com.guicedee.client.annotations.EnvironmentProperty(name = "TEST_BACKLOG", value = "99")
    static class App {}

    @Test
    void appliesOnlyConfiguredFieldsAndHonorsOverrides() {
        String key = "HTTP_ACCEPT_BACKLOG";
        String old = System.getProperty(key);
        try {
            Environment.configureApplication(App.class);
            var target = new HttpServerOptions().setPort(9999);
            HttpOptionsOverrides.configure(target);
            assertEquals(9999, target.getPort());
            assertEquals(99, target.getAcceptBacklog());
            assertEquals(131072, target.getHttp2ConnectionWindowSize());
            assertFalse(target.isTcpNoDelay());
            assertEquals("api", target.getMetricsName());
            assertEquals(java.util.List.of("chat", "test"), target.getWebSocketSubProtocols());
            assertEquals(io.vertx.core.http.ClientAuth.REQUEST, target.getClientAuth());
            assertEquals(42, target.getInitialSettings().getMaxConcurrentStreams());
            assertEquals(789, target.getCompression().getContentSizeThreshold());
            System.setProperty(key, "101");
            HttpOptionsOverrides.configure(target);
            assertEquals(101, target.getAcceptBacklog());
            System.setProperty(key, "bad");
            assertTrue(assertThrows(IllegalArgumentException.class,
                    () -> HttpOptionsOverrides.configure(target)).getMessage().contains(key));
        } finally {
            if (old == null) System.clearProperty(key);
            else System.setProperty(key, old);
            Environment.configureApplication(HttpOptionsOverridesTest.class);
        }
    }
}
