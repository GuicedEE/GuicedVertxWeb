# HTTP server annotation defaults

`com.guicedee.vertx.web.spi.HttpServerOptions` configures the public lifecycle-owned
HTTP/HTTPS server on one discovered class or package:

```java
@HttpServerOptions(host = "127.0.0.1", port = 18080, httpsEnabled = false)
public class Main {
    public static void main(String[] args) {
        GuiceApplication.run(Main.class);
    }
}
```

Include `Main.class` in an `IGuiceDiscovery` provider when using SPI discovery.
Scanner mode discovers the annotation in the registered application module.
Multiple declarations fail explicitly instead of selecting an arbitrary configuration.

The annotation covers HTTP/HTTPS enablement and ports, host, HTTP/2, compression,
decompression, TCP keepalive, idle timeout, request limits, body size and upload handling.
Each existing environment setting still takes precedence, including `.env.local` and
`.env`. For example, `HTTP_PORT=19090` overrides `port = 18080`.
Absent an annotation, existing server defaults are unchanged.

Text entries can name a property without `${...}`. With
`@HttpServerOptions(host = "APP_BIND_HOST")`, `HTTP_HOST` is checked first across all
normal sources. If absent, `APP_BIND_HOST` is looked up in JVM properties, OS environment,
`.env.local`, `.env`, then application defaults. If absent too, the annotation text is
kept literally. Explicit `${APP_BIND_HOST:-127.0.0.1}` syntax still supplies a fallback.

TLS keystores and credentials continue to use `HTTPS_KEYSTORE`,
`HTTPS_KEYSTORE_TYPE` and `HTTPS_KEYSTORE_PASSWORD`. Isolated management listeners
continue to use `ManagedHttpListenerProvider`.

`http2Enabled` / `HTTP2_ENABLED` selects HTTPS ALPN versions. The separate
`http2ClearTextEnabled` / `HTTP2_CLEAR_TEXT_ENABLED` setting controls H2C (default true).
Idle timeout is in seconds. The generated [5.2.3 contract](../website/docs/configuration/vertx-5.2.3.json)
records annotation defaults, values without annotations and activation conditions.
