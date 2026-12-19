// SPDX-License-Identifier: Apache-2.0
package com.guicedee.vertx.web.spi;

import io.vertx.core.http.HttpServerOptions;
import io.vertx.ext.web.Router;

import java.util.Objects;

/** Adapts a deployment's router configurator to an independently managed HTTP or HTTPS listener. */
public final class DeploymentHttpListener {
    private DeploymentHttpListener() {}

    /**
     * Uses the archive name as the managed listener name. The caller supplies the context path
     * and server options, including any TLS configuration. The configurator receives a fresh
     * router when the listener starts and registers routes relative to the context path.
     * Start the listener in its own {@link ManagedHttpListenerGroup} to undeploy it independently.
     * The caller owns archive loading and descriptor processing.
     *
     * @param contextPath {@code /} or slash-separated URI unreserved segments beginning with
     *                    {@code /}, without dot segments or a trailing slash
     */
    public static ManagedHttpListener create(
            String archiveName, String contextPath, HttpServerOptions options,
            VertxRouterConfigurator<?> configurator) {
        validateContextPath(contextPath);
        Objects.requireNonNull(configurator, "configurator");
        return new ManagedHttpListener(archiveName, options, vertx -> {
            Router deployment = Objects.requireNonNull(
                    configurator.builder(Router.router(vertx)), "Deployment router");
            if (contextPath.equals("/")) {
                return deployment;
            }
            Router listener = Router.router(vertx);
            listener.route(contextPath + "/*").subRouter(deployment);
            return listener;
        });
    }

    private static void validateContextPath(String contextPath) {
        Objects.requireNonNull(contextPath, "contextPath");
        if (contextPath.equals("/")) {
            return;
        }
        if (!contextPath.startsWith("/")) {
            throw new IllegalArgumentException("Invalid deployment context path: " + contextPath);
        }
        for (String segment : contextPath.substring(1).split("/", -1)) {
            if (!segment.matches("[A-Za-z0-9._~-]+") || segment.equals(".") || segment.equals("..")) {
                throw new IllegalArgumentException("Invalid deployment context path: " + contextPath);
            }
        }
    }
}
