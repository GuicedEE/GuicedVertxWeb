package com.guicedee.vertx.web.test;

import com.guicedee.client.IGuiceContext;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.io.File;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/**
 * Owner-level evidence for GuicedEE/GuicedVertxWeb#4 (TLS listener): configuration A serves HTTPS from a generated
 * self-signed PKCS12 keystore, destroy releases the port, configuration B serves from a different keystore. B must
 * present its own certificate, not A's, and A's routes must not exist in B. The keystores are generated in the test
 * with the JDK's {@code keytool}; nothing is read from or written to a shared location.
 */
public class WebTlsResetTest {
    private static final String HOST = "127.0.0.1";
    private static final String PASSWORD = "changeit";

    private static void generate(Path keystore, String commonName) throws Exception {
        var keytool = Path.of(System.getProperty("java.home"), "bin", "keytool" + (File.separatorChar == '\\' ? ".exe" : ""));
        var process = new ProcessBuilder(
                        keytool.toString(), "-genkeypair", "-alias", "web", "-keyalg", "RSA", "-keysize", "2048",
                        "-storetype", "PKCS12", "-keystore", keystore.toString(), "-storepass", PASSWORD,
                        "-keypass", PASSWORD, "-dname", "CN=" + commonName, "-validity", "2",
                        "-ext", "SAN=ip:127.0.0.1,dns:localhost")
                .redirectErrorStream(true)
                .start();
        var output = new String(process.getInputStream().readAllBytes());
        assertTrue(process.waitFor(30, TimeUnit.SECONDS), "keytool timed out");
        assertEquals(0, process.exitValue(), output);
    }

    private static String fingerprint(Path keystore) throws Exception {
        var store = KeyStore.getInstance("PKCS12");
        try (var in = Files.newInputStream(keystore)) {
            store.load(in, PASSWORD.toCharArray());
        }
        return fingerprint((X509Certificate) store.getCertificate("web"));
    }

    private static String fingerprint(X509Certificate certificate) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded()));
    }

    /** Trusts any server certificate but records the one presented, so the test can compare identities. */
    private static final class RecordingTrust implements X509TrustManager {
        final AtomicReference<String> presented = new AtomicReference<>();

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) {}

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) {
            try {
                presented.set(fingerprint(chain[0]));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    }

    private static HttpClient client(X509TrustManager trust) throws Exception {
        var ssl = SSLContext.getInstance("TLS");
        ssl.init(null, new TrustManager[] {trust}, null);
        return HttpClient.newBuilder()
                .sslContext(ssl)
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    private static HttpResponse<String> get(HttpClient client, String scheme, int port, String path) throws Exception {
        return client.send(
                HttpRequest.newBuilder(URI.create(scheme + "://" + HOST + ":" + port + path))
                        .timeout(Duration.ofSeconds(5))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static void start(IGuiceContext context) throws Exception {
        IGuiceContext.registerModule(WebTlsResetTest.class);
        context.inject();
        context.getLoadingFinished().toCompletionStage().toCompletableFuture().get(15, TimeUnit.SECONDS);
    }

    private static void set(Map<String, String> previous, String key, String value) {
        previous.put(key, System.setProperty(key, value));
    }

    @Test
    void tlsListenerReleasesPortAndServesTheNextKeystore() throws Exception {
        var directory = Files.createTempDirectory("web-tls-reset");
        var keystoreA = directory.resolve("a.p12");
        var keystoreB = directory.resolve("b.PFX");
        generate(keystoreA, "generation-a");
        generate(keystoreB, "generation-b");
        String fingerprintA = fingerprint(keystoreA);
        String fingerprintB = fingerprint(keystoreB);
        assertNotEquals(fingerprintA, fingerprintB);

        int port;
        int httpPort;
        try (var tlsSocket = new ServerSocket(0, 1, InetAddress.getByName(HOST));
             var httpSocket = new ServerSocket(0, 1, InetAddress.getByName(HOST))) {
            port = tlsSocket.getLocalPort();
            httpPort = httpSocket.getLocalPort();
        }

        var context = IGuiceContext.instance();
        Map<String, String> previous = new HashMap<>();
        try {
            set(previous, "GUICEDEE_DISCOVERY_MODE", "spi");
            set(previous, "HTTP_HOST", HOST);
            set(previous, "HTTP_ENABLED", "false");
            set(previous, "HTTPS_ENABLED", "true");
            set(previous, "HTTPS_PORT", Integer.toString(port));
            set(previous, "HTTPS_KEYSTORE_TYPE", "PKCS12");
            set(previous, "HTTPS_KEYSTORE_PASSWORD", PASSWORD);

            // ---- A
            set(previous, "HTTPS_KEYSTORE", keystoreA.toString());
            set(previous, "GUICEDEE_WEB_RESET_VALUE", "generation-A");
            start(context);
            var trustA = new RecordingTrust();
            try (var clientA = client(trustA)) {
                var response = get(clientA, "https", port, "/generation-A");
                assertEquals(200, response.statusCode());
                assertEquals("generation-A", response.body());
                assertEquals(fingerprintA, trustA.presented.get(), "A did not present its own certificate");
            }

            context.destroy();
            try (var closed = new Socket()) {
                assertThrows(ConnectException.class, () -> closed.connect(new InetSocketAddress(HOST, port), 3000));
            }

            // Run HTTP alongside HTTPS and detect the second PKCS12 store from its extension.
            System.setProperty("HTTP_ENABLED", "true");
            set(previous, "HTTP_PORT", Integer.toString(httpPort));
            System.setProperty("HTTPS_KEYSTORE_TYPE", "");
            set(previous, "HTTPS_KEYSTORE", keystoreB.toString());
            System.setProperty("GUICEDEE_WEB_RESET_VALUE", "generation-B");
            start(context);
            var trustB = new RecordingTrust();
            try (var clientB = client(trustB); var plainClient = HttpClient.newHttpClient()) {
                var response = get(clientB, "https", port, "/generation-B");
                assertEquals(200, response.statusCode());
                assertEquals("generation-B", response.body());
                assertEquals(fingerprintB, trustB.presented.get(), "B presented A's certificate");
                assertNotEquals(fingerprintA, trustB.presented.get());
                assertEquals(404, get(clientB, "https", port, "/generation-A").statusCode(), "A's route survived into B");

                var plainResponse = get(plainClient, "http", httpPort, "/generation-B");
                assertEquals(200, plainResponse.statusCode());
                assertEquals("generation-B", plainResponse.body());
            }

            // a client that pinned A's certificate must be rejected by B
            var strict = new X509TrustManager() {
                @Override
                public void checkClientTrusted(X509Certificate[] chain, String authType) {}

                @Override
                public void checkServerTrusted(X509Certificate[] chain, String authType)
                        throws java.security.cert.CertificateException {
                    try {
                        if (!fingerprintA.equals(fingerprint(chain[0])))
                            throw new java.security.cert.CertificateException("not generation A");
                    } catch (java.security.cert.CertificateException e) {
                        throw e;
                    } catch (Exception e) {
                        throw new java.security.cert.CertificateException(e);
                    }
                }

                @Override
                public X509Certificate[] getAcceptedIssuers() {
                    return new X509Certificate[0];
                }
            };
            try (var pinned = client(strict)) {
                var failure = assertThrows(Exception.class, () -> get(pinned, "https", port, "/generation-B"));
                assertTrue(
                        failure instanceof SSLHandshakeException || failure.getCause() instanceof SSLHandshakeException,
                        "A pinned client reached B: " + failure);
            }
        } finally {
            try {
                context.destroy();
            } finally {
                previous.forEach((key, value) -> {
                    if (value == null) System.clearProperty(key);
                    else System.setProperty(key, value);
                });
                System.clearProperty("GUICEDEE_WEB_RESET_VALUE");
                for (var file : directory.toFile().listFiles()) file.delete();
                directory.toFile().delete();
            }
        }
    }
}
