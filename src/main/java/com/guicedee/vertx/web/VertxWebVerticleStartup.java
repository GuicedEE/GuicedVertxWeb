// SPDX-License-Identifier: Apache-2.0
package com.guicedee.vertx.web;

import com.guicedee.client.IGuiceContext;
import com.guicedee.vertx.spi.VerticleBuilder;
import com.guicedee.vertx.spi.VerticleStartup;
import com.guicedee.vertx.web.spi.VertxRouterConfigurator;
import io.vertx.core.AbstractVerticle;
import io.vertx.core.Promise;
import io.vertx.core.Vertx;
import io.vertx.ext.web.Router;
import lombok.extern.log4j.Log4j2;

import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;
import java.util.function.Predicate;

/**
 * Verticle startup hook that registers a router for the verticle's assigned package.
 */
@Log4j2
public class VertxWebVerticleStartup implements VerticleStartup<VertxWebVerticleStartup> {

    @Override
    public void start(Promise<Void> startPromise, Vertx vertx, AbstractVerticle verticle, String assignedPackage) {
        try {
            log.debug("Starting VertxWebVerticleStartup for package: {}", assignedPackage);

            List<VertxRouterConfigurator> matchingRoutes = findMatchingRoutes(assignedPackage);
            if (!matchingRoutes.isEmpty()) {
                registerRouter(vertx, assignedPackage, matchingRoutes);
            }
            startPromise.tryComplete();
        } catch (Throwable t) {
            log.error("Failed to configure dedicated router for package: {}", assignedPackage, t);
            startPromise.tryFail(t);
        }
    }

    private static List<VertxRouterConfigurator> findMatchingRoutes(String assignedPackage) {
        Predicate<String> includeByPackage = packageFilter(assignedPackage);
        ServiceLoader<VertxRouterConfigurator> routes = ServiceLoader.load(VertxRouterConfigurator.class);
        List<VertxRouterConfigurator> matchingRoutes = new ArrayList<>();
        for (VertxRouterConfigurator configurator : routes) {
            if (includeByPackage.test(configurator.getClass().getPackageName())) {
                matchingRoutes.add(configurator);
            }
        }
        return matchingRoutes;
    }

    private static Predicate<String> packageFilter(String assignedPackage) {
        if (assignedPackage != null && !assignedPackage.isEmpty()) {
            return pkg -> pkg.startsWith(assignedPackage);
        }

        // The default verticle handles configurators outside annotated prefixes.
        List<String> excludedPrefixes = VerticleBuilder.getAnnotatedPrefixes();
        List<String> excludes = excludedPrefixes == null ? List.of() : excludedPrefixes;
        return pkg -> excludes.stream().noneMatch(prefix -> !prefix.isEmpty() && pkg.startsWith(prefix));
    }

    private static void registerRouter(
            Vertx vertx, String assignedPackage, List<VertxRouterConfigurator> matchingRoutes) {
        log.info(
                "Creating dedicated router for Verticle package: '{}' with {} matching configurators",
                assignedPackage == null || assignedPackage.isEmpty() ? "default" : assignedPackage,
                matchingRoutes.size());
        Router subRouter = Router.router(vertx);
        matchingRoutes.sort(VertxRouterConfigurator::compareTo);
        for (VertxRouterConfigurator configurator : matchingRoutes) {
            log.debug("Applying router configurator {} to router for package: '{}'",
                    configurator.getClass().getName(), assignedPackage);
            setPackageFilter(configurator, assignedPackage);
            subRouter = IGuiceContext.get(configurator.getClass()).builder(subRouter);
        }
        VertxWebRouterRegistry.addRouter(subRouter);
        log.debug("Dedicated router for {} registered", assignedPackage);
    }

    private static void setPackageFilter(VertxRouterConfigurator<?> configurator, String assignedPackage) {
        try {
            var method = configurator.getClass().getMethod("setPackageFilter", String.class);
            method.invoke(configurator, assignedPackage);
        } catch (NoSuchMethodException ignored) {
            // Package filtering is an optional configurator hook.
        } catch (ReflectiveOperationException | RuntimeException failure) {
            log.debug("Unable to set package filter on {}", configurator.getClass().getName(), failure);
        }
    }
}
