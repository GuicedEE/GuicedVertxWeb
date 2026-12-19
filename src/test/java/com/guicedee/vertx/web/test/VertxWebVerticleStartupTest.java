// SPDX-License-Identifier: Apache-2.0
package com.guicedee.vertx.web.test;

import com.guicedee.client.IGuiceContext;
import com.guicedee.vertx.spi.VertXPreStartup;
import com.guicedee.vertx.spi.VerticleStartup;
import com.guicedee.vertx.web.spi.VertxRouterConfigurator;
import io.vertx.core.Promise;
import io.vertx.ext.web.Router;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class VertxWebVerticleStartupTest {
    private final Map<String, String> previous = new HashMap<>();
    private VerticleStartup<?> startup;

    @BeforeEach
    void startContext() throws Exception {
        set("GUICEDEE_DISCOVERY_MODE", "spi");
        set("HTTP_ENABLED", "false");
        set("HTTPS_ENABLED", "false");
        IGuiceContext.registerModule(VertxWebVerticleStartupTest.class);
        var context = IGuiceContext.instance();
        context.inject();
        context.getLoadingFinished().toCompletionStage().toCompletableFuture().get(10, TimeUnit.SECONDS);
        startup = ServiceLoader.load(VerticleStartup.class).stream()
                .filter(provider -> provider.type().getName().equals("com.guicedee.vertx.web.VertxWebVerticleStartup"))
                .findFirst().orElseThrow().get();
    }

    @AfterEach
    void restoreContext() {
        Routes.configure = UnaryOperator.identity();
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
    void onlyMatchingPackageInvokesTheConfigurator() throws Exception {
        var configuredRouter = new AtomicReference<Router>();
        Routes.configure = router -> {
            configuredRouter.set(router);
            return router;
        };

        startForPackage("example.unmatched");
        assertNull(configuredRouter.get());

        startForPackage(Routes.class.getPackageName());
        assertNotNull(configuredRouter.get());
    }

    @Test
    void reportsConfiguratorFailureThroughTheStartupPromise() {
        var expected = new IllegalStateException("test route configuration failure");
        Routes.configure = router -> { throw expected; };

        var failure = assertThrows(ExecutionException.class,
                () -> startForPackage(Routes.class.getPackageName()));

        assertSame(expected, failure.getCause());
    }

    private void startForPackage(String packageName) throws Exception {
        Promise<Void> promise = Promise.promise();
        startup.start(promise, VertXPreStartup.getVertx(), null, packageName);
        promise.future().toCompletionStage().toCompletableFuture().get(5, TimeUnit.SECONDS);
    }

    private void set(String key, String value) {
        previous.put(key, System.setProperty(key, value));
    }

    public static final class Routes implements VertxRouterConfigurator<Routes> {
        private static UnaryOperator<Router> configure = UnaryOperator.identity();

        @Override
        public Router builder(Router router) {
            return configure.apply(router);
        }
    }
}
