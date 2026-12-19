// SPDX-License-Identifier: Apache-2.0
package com.guicedee.vertx.web;

import com.guicedee.client.Environment;
import com.guicedee.client.utils.Discovery;
import com.guicedee.client.IGuiceContext;
import com.guicedee.client.services.lifecycle.IGuicePostStartup;
import com.guicedee.vertx.spi.VertXPreStartup;
import com.guicedee.vertx.web.spi.VertxHttpServerConfigurator;
import com.guicedee.vertx.web.spi.VertxHttpServerOptionsConfigurator;
import com.guicedee.vertx.web.spi.VertxRouterConfigurator;
import com.guicedee.vertx.spi.VerticleBuilder;
import io.smallrye.mutiny.Uni;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.http.HttpServer;
import io.vertx.core.http.HttpServerOptions;
import io.vertx.core.http.HttpVersion;
import io.vertx.core.net.JksOptions;
import io.vertx.core.net.PfxOptions;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.handler.BodyHandler;
import lombok.extern.log4j.Log4j2;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ServiceLoader;

/**
 * Bootstraps Vert.x HTTP/HTTPS servers and router configuration after the Guice context
 * has completed startup.
 *
 * <p>This initializer builds default {@link io.vertx.core.http.HttpServerOptions}, allows
 * SPI-based customization via {@link com.guicedee.vertx.web.spi.VertxHttpServerOptionsConfigurator},
 * creates HTTP/HTTPS servers based on environment settings, wires router handlers via
 * {@link com.guicedee.vertx.web.spi.VertxRouterConfigurator}, and finally starts all servers.</p>
 *
 * <p>Configuration is driven by system properties or environment variables:</p>
 * <ul>
 *   <li>HTTP_ENABLED (default true)</li>
 *   <li>HTTP_PORT (default 8080)</li>
 *   <li>HTTPS_ENABLED (default false)</li>
 *   <li>HTTPS_PORT (default 443)</li>
 *   <li>HTTPS_KEYSTORE</li>
 *   <li>HTTPS_KEYSTORE_TYPE</li>
 *   <li>HTTPS_KEYSTORE_PASSWORD</li>
 *   <li>HTTP_HOST</li>
 *   <li>HTTP_COMPRESSION_ENABLED (default true)</li>
 *   <li>HTTP_COMPRESSION_LEVEL (default 9)</li>
 *   <li>HTTP_DECOMPRESSION_ENABLED (default false)</li>
 *   <li>HTTP_TCP_KEEP_ALIVE (default true)</li>
 *   <li>HTTP_IDLE_TIMEOUT (default 0 = disabled)</li>
 *   <li>HTTP_MAX_HEADER_SIZE (default 65536)</li>
 *   <li>HTTP_MAX_CHUNK_SIZE (default 65536)</li>
 *   <li>HTTP_MAX_FORM_ATTRIBUTE_SIZE (default 65536)</li>
 *   <li>HTTP_MAX_FORM_FIELDS (default -1 = unlimited)</li>
 *   <li>HTTP_MAX_INITIAL_LINE_LENGTH (default 65536)</li>
 *   <li>VERTX_MAX_BODY_SIZE</li>
 *   <li>HTTP_UPLOADS_DIRECTORY (default uploads)</li>
 *   <li>HTTP_DELETE_UPLOADS_ON_END (default true)</li>
 *   <li>HTTP_HANDLE_FILE_UPLOADS (default true)</li>
 * </ul>
 */
@Log4j2
public class VertxWebServerPostStartup implements IGuicePostStartup<VertxWebServerPostStartup> {

    private static final int DEFAULT_HTTP_SIZE_LIMIT = 65_536;

    /**
     * Initializes server options, creates and configures HTTP/HTTPS servers, builds the router,
     * and starts listening asynchronously.
     *
     * @return a list containing a single task that completes after all configured listeners bind.
     */
    @Override
    public List<Uni<Boolean>> postLoad() {
        var configurations = Discovery.annotations(com.guicedee.vertx.web.spi.HttpServerOptions.class);
        if (configurations.size() > 1) {
            throw new IllegalStateException("Only one HttpServerOptions configuration may be defined");
        }
        var configuration = configurations.isEmpty() ? null : configurations.getFirst();
        var vertx = VertXPreStartup.getVertx();
        log.debug("🚀 Starting Vertx Web Server initialization");
        return List.of(Uni.createFrom().deferred(() -> {
            HttpServerOptions serverOptions = configureServerOptions(configuration);
            List<HttpServer> httpServers = new ArrayList<>();
            addHttpServer(httpServers, vertx, serverOptions, configuration);
            addHttpsServer(httpServers, vertx, serverOptions, configuration);
            configureServers(httpServers);

            Router router = Router.router(vertx);
            configureBodyHandler(router, configuration);
            Router configuredRouter = configureRoutes(router);
            mountSubRouters(configuredRouter);
            for (HttpServer server : httpServers) {
                server.requestHandler(
                        request -> configuredRouter.handle(com.guicedee.vertx.WebSocketBackpressure.capture(request)));
            }
            return Uni.createFrom().completionStage(listen(httpServers).toCompletionStage());
        }));
    }

    private static HttpServerOptions configureServerOptions(
            com.guicedee.vertx.web.spi.HttpServerOptions configuration) {
        log.trace("Creating server options with default configuration");
        HttpServerOptions serverOptions = new HttpServerOptions();
        serverOptions.setHttp2ClearTextEnabled(Boolean.parseBoolean(Environment.getSystemPropertyOrEnvironment(
                "HTTP2_CLEAR_TEXT_ENABLED",
                Boolean.toString(configuration == null || configuration.http2ClearTextEnabled()))));
        serverOptions.setCompressionSupported(Boolean.parseBoolean(Environment.getSystemPropertyOrEnvironment(
                "HTTP_COMPRESSION_ENABLED",
                Boolean.toString(configuration == null || configuration.compressionEnabled()))));
        serverOptions.setCompressionLevel(Integer.parseInt(Environment.getSystemPropertyOrEnvironment(
                "HTTP_COMPRESSION_LEVEL",
                Integer.toString(configuration == null ? 9 : configuration.compressionLevel()))));
        serverOptions.setTcpKeepAlive(Boolean.parseBoolean(Environment.getSystemPropertyOrEnvironment(
                "HTTP_TCP_KEEP_ALIVE",
                Boolean.toString(configuration == null || configuration.tcpKeepAlive()))));
        serverOptions.setMaxHeaderSize(Integer.parseInt(Environment.getSystemPropertyOrEnvironment(
                "HTTP_MAX_HEADER_SIZE",
                Integer.toString(configuration == null ? DEFAULT_HTTP_SIZE_LIMIT : configuration.maxHeaderSize()))));
        serverOptions.setMaxChunkSize(Integer.parseInt(Environment.getSystemPropertyOrEnvironment(
                "HTTP_MAX_CHUNK_SIZE",
                Integer.toString(configuration == null ? DEFAULT_HTTP_SIZE_LIMIT : configuration.maxChunkSize()))));
        serverOptions.setMaxFormAttributeSize(Integer.parseInt(Environment.getSystemPropertyOrEnvironment(
                "HTTP_MAX_FORM_ATTRIBUTE_SIZE",
                Integer.toString(configuration == null ? DEFAULT_HTTP_SIZE_LIMIT : configuration.maxFormAttributeSize()))));
        serverOptions.setMaxFormFields(Integer.parseInt(Environment.getSystemPropertyOrEnvironment(
                "HTTP_MAX_FORM_FIELDS",
                Integer.toString(configuration == null ? -1 : configuration.maxFormFields()))));
        serverOptions.setMaxInitialLineLength(Integer.parseInt(Environment.getSystemPropertyOrEnvironment(
                "HTTP_MAX_INITIAL_LINE_LENGTH",
                Integer.toString(configuration == null ? DEFAULT_HTTP_SIZE_LIMIT : configuration.maxInitialLineLength()))));

        int idleTimeout = Integer.parseInt(Environment.getSystemPropertyOrEnvironment(
                "HTTP_IDLE_TIMEOUT", Integer.toString(configuration == null ? 0 : configuration.idleTimeout())));
        if (idleTimeout > 0) {
            serverOptions.setIdleTimeout(idleTimeout);
        }

        String host = Environment.getSystemPropertyOrEnvironment(
                "HTTP_HOST", configuration == null ? "" : configuration.host());
        if (!host.isEmpty()) {
            serverOptions.setHost(host);
        }

        serverOptions.setDecompressionSupported(Boolean.parseBoolean(Environment.getSystemPropertyOrEnvironment(
                "HTTP_DECOMPRESSION_ENABLED",
                Boolean.toString(configuration != null && configuration.decompressionEnabled()))));

        log.debug(
                "📋 Default server options configured - Compression: {}(level {}), TCP KeepAlive: {}, MaxHeaderSize: {} bytes, MaxInitialLineLength: {} bytes",
                serverOptions.isCompressionSupported(),
                serverOptions.getCompressionLevel(),
                serverOptions.isTcpKeepAlive(),
                serverOptions.getMaxHeaderSize(),
                serverOptions.getMaxInitialLineLength());

        log.trace("🔍 Loading VertxHttpServerOptionsConfigurator services");
        com.guicedee.vertx.web.spi.HttpOptionsOverrides.configure(serverOptions);
        ServiceLoader<VertxHttpServerOptionsConfigurator> options =
                ServiceLoader.load(VertxHttpServerOptionsConfigurator.class);
        for (VertxHttpServerOptionsConfigurator option : options) {
            log.trace(
                    "📋 Applying server options from configurator: {}",
                    option.getClass().getName());
            // Keep the accumulated options so SPI contributions such as WebSocket subprotocols compose.
            serverOptions = IGuiceContext.get(option.getClass()).builder(serverOptions);
        }
        return serverOptions;
    }

    private static void addHttpServer(
            List<HttpServer> servers, Vertx vertx, HttpServerOptions serverOptions,
            com.guicedee.vertx.web.spi.HttpServerOptions configuration) {
        boolean enabled = Boolean.parseBoolean(Environment.getProperty(
                "HTTP_ENABLED", Boolean.toString(configuration == null || configuration.httpEnabled())));
        if (!enabled) {
            log.warn("HTTP server disabled by configuration");
            return;
        }

        int port = Integer.parseInt(Environment.getSystemPropertyOrEnvironment(
                "HTTP_PORT", Integer.toString(configuration == null ? 8080 : configuration.port())));
        log.trace("Creating HTTP server on port: {}", port);
        servers.add(vertx.createHttpServer(serverOptions.setPort(port)));
        log.debug("HTTP server created successfully");
    }

    private static void addHttpsServer(
            List<HttpServer> servers, Vertx vertx, HttpServerOptions serverOptions,
            com.guicedee.vertx.web.spi.HttpServerOptions configuration) {
        boolean enabled = Boolean.parseBoolean(Environment.getProperty(
                "HTTPS_ENABLED", Boolean.toString(configuration != null && configuration.httpsEnabled())));
        if (!enabled) {
            log.warn("HTTPS server disabled by configuration");
            return;
        }

        int port = Integer.parseInt(Environment.getSystemPropertyOrEnvironment(
                "HTTPS_PORT", Integer.toString(configuration == null ? 443 : configuration.httpsPort())));
        log.trace("Creating HTTPS server on port: {}", port);
        serverOptions.setSsl(true).setPort(port);
        if (Environment.getSystemPropertyOrEnvironment("HTTP_USE_ALPN") == null) serverOptions.setUseAlpn(true);
        if (Environment.getSystemPropertyOrEnvironment("HTTP_ALPN_VERSIONS") == null) {
            configureAlpn(serverOptions, configuration);
        }
        if (serverOptions.getKeyCertOptions() == null || Environment.getSystemPropertyOrEnvironment("HTTPS_KEYSTORE") != null) {
            configureKeystore(serverOptions);
        }
        servers.add(vertx.createHttpServer(serverOptions));
        log.trace("HTTPS server created successfully");
    }

    private static void configureAlpn(
            HttpServerOptions serverOptions, com.guicedee.vertx.web.spi.HttpServerOptions configuration) {
        // IMPORTANT: Vert.x core has no RFC 8441 support (WebSocket over HTTP/2).
        // The default ALPN list advertises HTTP/2 first ([HTTP_2, HTTP_1_1]), so browsers
        // negotiate h2 on wss:// connections. The HTTP/1.1 "Upgrade: websocket" handshake
        // then has nothing to negotiate against and fails with a bare
        // "WebSocket connection to 'wss://...' failed" (plain HTTP works because it never
        // negotiates ALPN and stays HTTP/1.1).
        // Restrict the TLS server to HTTP/1.1 by default so WebSocket/STOMP upgrades work
        // over wss://. Set HTTP2_ENABLED=true to advertise HTTP/2 as well (only safe if the
        // application does not rely on server-side WebSockets).
        boolean http2Enabled = Boolean.parseBoolean(Environment.getSystemPropertyOrEnvironment(
                "HTTP2_ENABLED",
                Boolean.toString(configuration != null && configuration.http2Enabled())));
        if (http2Enabled) {
            log.debug(
                    "📋 HTTPS ALPN advertising HTTP/2 and HTTP/1.1 (HTTP2_ENABLED=true) - server WebSockets over wss:// may fail");
            serverOptions.setAlpnVersions(List.of(HttpVersion.HTTP_2, HttpVersion.HTTP_1_1));
        } else {
            log.debug(
                    "📋 HTTPS ALPN restricted to HTTP/1.1 to keep wss:// WebSocket upgrades working (set HTTP2_ENABLED=true to override)");
            serverOptions.setAlpnVersions(List.of(HttpVersion.HTTP_1_1));
        }
    }

    private static void configureKeystore(HttpServerOptions serverOptions) {
        String keystorePath = Environment.getSystemPropertyOrEnvironment("HTTPS_KEYSTORE", "");
        String keystoreType = Environment.getSystemPropertyOrEnvironment("HTTPS_KEYSTORE_TYPE", "")
                .trim()
                .toUpperCase(Locale.ROOT);
        log.debug(
                "📋 Using keystore: {} (type override: {})",
                keystorePath,
                keystoreType.isEmpty() ? "auto-detect" : keystoreType);

        String normalizedPath = keystorePath.toLowerCase(Locale.ROOT);
        boolean isPfx = "PKCS12".equals(keystoreType)
                || "PFX".equals(keystoreType)
                || (keystoreType.isEmpty()
                        && (normalizedPath.endsWith("pfx")
                                || normalizedPath.endsWith("p12")
                                || normalizedPath.endsWith("p8")));
        boolean isJks = "JKS".equals(keystoreType)
                || (keystoreType.isEmpty() && normalizedPath.endsWith("jks"));

        if (isPfx) {
            log.trace("🔐 Configuring PFX/PKCS12 keystore");
            String keystorePassword = Environment.getSystemPropertyOrEnvironment("HTTPS_KEYSTORE_PASSWORD", "");
            serverOptions.setKeyCertOptions(
                    new PfxOptions().setPassword(keystorePassword).setPath(keystorePath));
        } else if (isJks) {
            log.trace("🔐 Configuring JKS keystore");
            String keystorePassword =
                    Environment.getSystemPropertyOrEnvironment("HTTPS_KEYSTORE_PASSWORD", "changeit");
            serverOptions.setKeyCertOptions(
                    new JksOptions().setPassword(keystorePassword).setPath(keystorePath));
        } else {
            log.warn("⚠️ No valid keystore format detected for path: {}", keystorePath);
        }
    }

    private static void configureServers(List<HttpServer> httpServers) {
        log.trace("🔍 Loading VertxHttpServerConfigurator services");
        ServiceLoader<VertxHttpServerConfigurator> servers = ServiceLoader.load(VertxHttpServerConfigurator.class);
        int serverConfigCount = 0;
        for (VertxHttpServerConfigurator configurator : servers) {
            serverConfigCount++;
            log.debug(
                    "📋 Applying server configurator: {}",
                    configurator.getClass().getName());
            for (var server : httpServers) {
                IGuiceContext.get(configurator.getClass()).builder(server);
            }
        }
        log.debug("✅ Applied {} server configurators to {} servers", serverConfigCount, httpServers.size());
    }

    private static void configureBodyHandler(
            Router router, com.guicedee.vertx.web.spi.HttpServerOptions configuration) {
        long maxBodySize = Long.parseLong(Environment.getSystemPropertyOrEnvironment(
                "VERTX_MAX_BODY_SIZE",
                String.valueOf(configuration == null ? 500L * 1024 * 1024 : configuration.maxBodySize())));
        String uploadsDir = Environment.getSystemPropertyOrEnvironment(
                "HTTP_UPLOADS_DIRECTORY", configuration == null ? "uploads" : configuration.uploadsDirectory());
        boolean deleteUploads = Boolean.parseBoolean(Environment.getSystemPropertyOrEnvironment(
                "HTTP_DELETE_UPLOADS_ON_END",
                Boolean.toString(configuration == null || configuration.deleteUploadsOnEnd())));
        boolean handleFileUploads = Boolean.parseBoolean(Environment.getSystemPropertyOrEnvironment(
                "HTTP_HANDLE_FILE_UPLOADS",
                Boolean.toString(configuration == null || configuration.handleFileUploads())));
        log.trace(
                "📋 Setting up BodyHandler with uploads directory: '{}', deleteUploadedFilesOnEnd: {}, bodyLimit: {} bytes, handleFileUploads: {}",
                uploadsDir,
                deleteUploads,
                maxBodySize,
                handleFileUploads);
        router.route()
                .handler(BodyHandler.create()
                        .setUploadsDirectory(uploadsDir)
                        .setDeleteUploadedFilesOnEnd(deleteUploads)
                        .setHandleFileUploads(handleFileUploads)
                        .setBodyLimit(maxBodySize)
                        .setMergeFormAttributes(true));
    }

    private static Router configureRoutes(Router router) {
        log.trace("🔍 Loading VertxRouterConfigurator services");
        ServiceLoader<VertxRouterConfigurator> routes = ServiceLoader.load(VertxRouterConfigurator.class);
        List<VertxRouterConfigurator> sortedRoutes = new ArrayList<>();
        routes.forEach(sortedRoutes::add);
        sortedRoutes.sort(VertxRouterConfigurator::compareTo);

        // Filter out configurators that are already handled by per-package verticles
        var excludedPrefixes = VerticleBuilder.getAnnotatedPrefixes();
        List<String> excludes = excludedPrefixes == null ? List.of() : excludedPrefixes;

        int routeConfigCount = 0;
        for (VertxRouterConfigurator routeConfigurator : sortedRoutes) {
            String pkg = routeConfigurator.getClass().getPackageName();
            // A configurator is "dedicated" only if its package is EXACTLY one of the annotated verticle packages
            // OR if it's deeply nested within one.
            // However, we should only skip it here if it's actually been picked up by a Verticle.
            boolean isDedicated = excludes.stream().anyMatch(p -> !p.isEmpty() && pkg.startsWith(p));

            if (!isDedicated) {
                routeConfigCount++;
                log.trace(
                        "📋 Applying global router configurator: {} from package: {}",
                        routeConfigurator.getClass().getName(),
                        pkg);
                router = IGuiceContext.get(routeConfigurator.getClass()).builder(router);
            } else {
                log.trace(
                        "📋 Skipping dedicated router configurator: {} (will be handled by its verticle)",
                        routeConfigurator.getClass().getName());
            }
        }
        log.debug("✅ Applied {} global router configurators", routeConfigCount);
        return router;
    }

    private static void mountSubRouters(Router router) {
        log.trace("🔗 Mounting per-verticle routers");
        List<Router> subRouters = VertxWebRouterRegistry.getSubRouters();
        for (Router subRouter : subRouters) {
            router.route().subRouter(subRouter);
        }
        log.debug("✅ Mounted {} per-verticle routers", subRouters.size());
    }

    private static Future<Boolean> listen(List<HttpServer> httpServers) {
        log.trace("🚀 Starting HTTP/HTTPS servers");
        List<Future<HttpServer>> listening = new ArrayList<>();
        for (var server : httpServers) {
            listening.add(server.listen().onSuccess(bound ->
                    log.info("✅ HTTP server started successfully on port {}", bound.actualPort())));
        }
        return Future.join(listening).map(true).recover(failure ->
                Future.join(httpServers.stream().map(HttpServer::close).toList()).transform(closed -> {
                    if (closed.failed() && closed.cause() != failure) failure.addSuppressed(closed.cause());
                    return Future.failedFuture(failure);
                }));
    }

    /**
     * Ensures the Vert.x web server startup runs early in the post-startup chain.
     *
     * @return the ordering value for this post-startup task.
     */
    @Override
    public Integer sortOrder() {
        return Integer.MIN_VALUE + 500;
    }
}
