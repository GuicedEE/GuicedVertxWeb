// SPDX-License-Identifier: Apache-2.0
package com.guicedee.vertx.web.spi;

import java.lang.annotation.*;

/**
 * Defaults for the lifecycle-owned public HTTP/HTTPS server.
 * Declare once on a discovered class or package. Environment settings override each value.
 * TLS key material remains configured through HTTPS_KEYSTORE and related environment settings.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.PACKAGE})
public @interface HttpServerOptions {
    boolean httpEnabled() default true;

    String host() default "";

    int port() default 8080;

    boolean httpsEnabled() default false;

    int httpsPort() default 443;

    boolean http2Enabled() default false;

    /** Accept HTTP/2 cleartext upgrade/prior knowledge (H2C). */
    boolean http2ClearTextEnabled() default true;

    boolean compressionEnabled() default true;

    int compressionLevel() default 9;

    boolean decompressionEnabled() default false;

    boolean tcpKeepAlive() default true;

    int idleTimeout() default 0;

    int maxHeaderSize() default 65536;

    int maxChunkSize() default 65536;

    int maxFormAttributeSize() default 65536;

    int maxFormFields() default -1;

    int maxInitialLineLength() default 65536;

    long maxBodySize() default 524288000L;

    String uploadsDirectory() default "uploads";

    boolean deleteUploadsOnEnd() default true;

    boolean handleFileUploads() default true;
}
