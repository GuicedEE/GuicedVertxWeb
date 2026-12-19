// SPDX-License-Identifier: Apache-2.0
package com.guicedee.vertx.web.spi;

import io.netty.handler.codec.compression.CompressionOptions;
import io.netty.handler.codec.compression.StandardCompressionOptions;
import io.vertx.core.http.CompressionConfig;
import io.vertx.core.http.HttpServerOptions;
import io.vertx.core.json.JsonObject;

import static com.guicedee.vertx.spi.ConfiguredOptions.*;

/** Apply explicit HTTP application defaults before the SPI configurators run. */
public final class HttpOptionsOverrides {
    private HttpOptionsOverrides() {}

    public static void configure(io.vertx.core.http.HttpServerOptions target) {
        apply("HTTP_ACCEPT_BACKLOG", value -> target.setAcceptBacklog(Integer.parseInt(value.trim())));
        apply("HTTP_ACCEPT_UNMASKED_FRAMES", value -> target.setAcceptUnmaskedFrames(flag(value)));
        apply("HTTP_ACTIVITY_LOG_DATA_FORMAT", value -> target.setActivityLogDataFormat(choice(io.netty.handler.logging.ByteBufFormat.class, value)));
        apply("HTTP_ALPN_VERSIONS", value -> target.setAlpnVersions(list(value).stream().map(v -> choice(io.vertx.core.http.HttpVersion.class, v)).toList()));
        apply("HTTP_CLIENT_AUTH", value -> target.setClientAuth(choice(io.vertx.core.http.ClientAuth.class, value)));
        apply("HTTP_COMPRESSION", value -> target.setCompression(compression(target, value)));
        apply("HTTP_COMPRESSION_CONTENT_SIZE_THRESHOLD", value -> target.setCompressionContentSizeThreshold(Integer.parseInt(value.trim())));
        apply("HTTP_COMPRESSORS", value -> target.setCompressors(list(value).stream().map(HttpOptionsOverrides::compressor).toList()));
        apply("HTTP_DECODER_INITIAL_BUFFER_SIZE", value -> target.setDecoderInitialBufferSize(Integer.parseInt(value.trim())));
        apply("HTTP_ENABLED_SECURE_TRANSPORT_PROTOCOLS", value -> target.setEnabledSecureTransportProtocols(java.util.Set.copyOf(list(value))));
        apply("HTTP_HANDLE_100_CONTINUE_AUTOMATICALLY", value -> target.setHandle100ContinueAutomatically(flag(value)));
        apply("HTTP2_CONNECTION_WINDOW_SIZE", value -> target.setHttp2ConnectionWindowSize(Integer.parseInt(value.trim())));
        apply("HTTP2_MAX_SMALL_CONTINUATION_FRAMES", value -> target.setHttp2MaxSmallContinuationFrames(Integer.parseInt(value.trim())));
        apply("HTTP2_MULTIPLEX_IMPLEMENTATION", value -> target.setHttp2MultiplexImplementation(flag(value)));
        apply("HTTP2_RST_FLOOD_MAX_RST_FRAME_PER_WINDOW", value -> target.setHttp2RstFloodMaxRstFramePerWindow(Integer.parseInt(value.trim())));
        apply("HTTP2_RST_FLOOD_WINDOW_DURATION", value -> target.setHttp2RstFloodWindowDuration(Integer.parseInt(value.trim())));
        apply("HTTP2_RST_FLOOD_WINDOW_DURATION_TIME_UNIT", value -> target.setHttp2RstFloodWindowDurationTimeUnit(choice(java.util.concurrent.TimeUnit.class, value)));
        apply("HTTP_IDLE_TIMEOUT_UNIT", value -> target.setIdleTimeoutUnit(choice(java.util.concurrent.TimeUnit.class, value)));
        apply("HTTP_INITIAL_SETTINGS", value -> target.setInitialSettings(new io.vertx.core.http.Http2Settings(new JsonObject(value))));
        apply("HTTP_KEY_CERT_OPTIONS", value -> target.setKeyCertOptions(certificate(value)));
        apply("HTTP_LOG_ACTIVITY", value -> target.setLogActivity(flag(value)));
        apply("HTTP_MAX_FORM_BUFFERED_BYTES", value -> target.setMaxFormBufferedBytes(Integer.parseInt(value.trim())));
        apply("HTTP_MAX_WEB_SOCKET_FRAME_SIZE", value -> target.setMaxWebSocketFrameSize(Integer.parseInt(value.trim())));
        apply("HTTP_MAX_WEB_SOCKET_MESSAGE_SIZE", value -> target.setMaxWebSocketMessageSize(Integer.parseInt(value.trim())));
        apply("HTTP_METRICS_NAME", value -> target.setMetricsName(value));
        apply("HTTP_PER_FRAME_WEB_SOCKET_COMPRESSION_SUPPORTED", value -> target.setPerFrameWebSocketCompressionSupported(flag(value)));
        apply("HTTP_PER_MESSAGE_WEB_SOCKET_COMPRESSION_SUPPORTED", value -> target.setPerMessageWebSocketCompressionSupported(flag(value)));
        apply("HTTP_PROXY_PROTOCOL_TIMEOUT", value -> target.setProxyProtocolTimeout(Long.parseLong(value.trim())));
        apply("HTTP_PROXY_PROTOCOL_TIMEOUT_UNIT", value -> target.setProxyProtocolTimeoutUnit(choice(java.util.concurrent.TimeUnit.class, value)));
        apply("HTTP_READ_IDLE_TIMEOUT", value -> target.setReadIdleTimeout(Integer.parseInt(value.trim())));
        apply("HTTP_RECEIVE_BUFFER_SIZE", value -> target.setReceiveBufferSize(Integer.parseInt(value.trim())));
        apply("HTTP_REGISTER_WEB_SOCKET_WRITE_HANDLERS", value -> target.setRegisterWebSocketWriteHandlers(flag(value)));
        apply("HTTP_REGISTER_WRITE_HANDLER", value -> target.setRegisterWriteHandler(flag(value)));
        apply("HTTP_REUSE_ADDRESS", value -> target.setReuseAddress(flag(value)));
        apply("HTTP_REUSE_PORT", value -> target.setReusePort(flag(value)));
        apply("HTTP_SEND_BUFFER_SIZE", value -> target.setSendBufferSize(Integer.parseInt(value.trim())));
        apply("HTTP_SNI", value -> target.setSni(flag(value)));
        apply("HTTP_SO_LINGER", value -> target.setSoLinger(Integer.parseInt(value.trim())));
        apply("HTTP_SSL", value -> target.setSsl(flag(value)));
        apply("HTTP_SSL_ENGINE_OPTIONS", value -> target.setSslEngineOptions(engine(value)));
        apply("HTTP_SSL_HANDSHAKE_TIMEOUT", value -> target.setSslHandshakeTimeout(Long.parseLong(value.trim())));
        apply("HTTP_SSL_HANDSHAKE_TIMEOUT_UNIT", value -> target.setSslHandshakeTimeoutUnit(choice(java.util.concurrent.TimeUnit.class, value)));
        apply("HTTP_STRICT_THREAD_MODE", value -> target.setStrictThreadMode(flag(value)));
        apply("HTTP_TCP_CORK", value -> target.setTcpCork(flag(value)));
        apply("HTTP_TCP_FAST_OPEN", value -> target.setTcpFastOpen(flag(value)));
        apply("HTTP_TCP_NO_DELAY", value -> target.setTcpNoDelay(flag(value)));
        apply("HTTP_TCP_QUICK_ACK", value -> target.setTcpQuickAck(flag(value)));
        apply("HTTP_TCP_USER_TIMEOUT", value -> target.setTcpUserTimeout(Integer.parseInt(value.trim())));
        apply("HTTP_TRACING_POLICY", value -> target.setTracingPolicy(choice(io.vertx.core.tracing.TracingPolicy.class, value)));
        apply("HTTP_TRAFFIC_CLASS", value -> target.setTrafficClass(Integer.parseInt(value.trim())));
        apply("HTTP_TRAFFIC_SHAPING_OPTIONS", value -> target.setTrafficShapingOptions(new io.vertx.core.net.TrafficShapingOptions(new JsonObject(value))));
        apply("HTTP_TRUST_OPTIONS", value -> target.setTrustOptions(trust(value)));
        apply("HTTP_USE_ALPN", value -> target.setUseAlpn(flag(value)));
        apply("HTTP_USE_PROXY_PROTOCOL", value -> target.setUseProxyProtocol(flag(value)));
        apply("HTTP_USE_SEMICOLON_AS_QUERY_PARAM_DELIMITER", value -> target.setUseSemicolonAsQueryParamDelimiter(flag(value)));
        apply("HTTP_WEB_SOCKET_ALLOW_SERVER_NO_CONTEXT", value -> target.setWebSocketAllowServerNoContext(flag(value)));
        apply("HTTP_WEB_SOCKET_CLOSING_TIMEOUT", value -> target.setWebSocketClosingTimeout(Integer.parseInt(value.trim())));
        apply("HTTP_WEB_SOCKET_COMPRESSION_LEVEL", value -> target.setWebSocketCompressionLevel(Integer.parseInt(value.trim())));
        apply("HTTP_WEB_SOCKET_PREFERRED_CLIENT_NO_CONTEXT", value -> target.setWebSocketPreferredClientNoContext(flag(value)));
        apply("HTTP_WEB_SOCKET_SUB_PROTOCOLS", value -> target.setWebSocketSubProtocols(list(value)));
        apply("HTTP_WRITE_IDLE_TIMEOUT", value -> target.setWriteIdleTimeout(Integer.parseInt(value.trim())));
    }

    private static CompressionOptions compressor(String name) {
        return switch (name.toLowerCase(java.util.Locale.ROOT)) {
            case "gzip" -> StandardCompressionOptions.gzip();
            case "deflate" -> StandardCompressionOptions.deflate();
            case "brotli" -> StandardCompressionOptions.brotli();
            case "zstd" -> StandardCompressionOptions.zstd();
            default -> throw new IllegalArgumentException("Unsupported compressor");
        };
    }

    private static CompressionConfig compression(HttpServerOptions target, String value) {
        var config = new CompressionConfig(target.getCompression());
        var json = new JsonObject(value);
        if (json.containsKey("enabled")) config.setCompressionEnabled(json.getBoolean("enabled"));
        if (json.containsKey("decompression")) config.setDecompressionEnabled(json.getBoolean("decompression"));
        if (json.containsKey("threshold")) config.setContentSizeThreshold(json.getInteger("threshold"));
        return config;
    }
}
