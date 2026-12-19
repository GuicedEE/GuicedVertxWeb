// SPDX-License-Identifier: Apache-2.0
package com.guicedee.vertx.web.test;

import com.guicedee.client.IGuiceContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class VertxWebServerPostStartupTest {
    private final Map<String, String> previous = new HashMap<>();

    @BeforeEach
    void configureDisabledListeners() {
        set("GUICEDEE_DISCOVERY_MODE", "spi");
        set("HTTPS_ENABLED", "false");
    }

    @AfterEach
    void restoreConfiguration() {
        try {
            IGuiceContext.instance().destroy();
        } finally {
            previous.forEach((key, value) -> {
                if (value == null) System.clearProperty(key);
                else System.setProperty(key, value);
            });
        }
    }

    @Test
    void startupCompletesWithoutReadingPortsForDisabledListeners() {
        set("HTTP_ENABLED", "false");
        set("HTTP_PORT", "invalid-http-port");
        set("HTTPS_PORT", "invalid-https-port");

        assertDoesNotThrow(this::start);
    }

    @Test
    void enabledHttpListenerRejectsAnInvalidPort() {
        set("HTTP_ENABLED", "true");
        set("HTTP_PORT", "invalid-http-port");

        var failure = assertThrows(ExecutionException.class, this::start);

        assertInstanceOf(NumberFormatException.class, failure.getCause());
    }

    private void start() throws Exception {
        IGuiceContext.registerModule(VertxWebServerPostStartupTest.class);
        var context = IGuiceContext.instance();
        context.inject();
        context.getLoadingFinished().toCompletionStage().toCompletableFuture().get(10, TimeUnit.SECONDS);
    }

    private void set(String key, String value) {
        previous.put(key, System.setProperty(key, value));
    }
}
