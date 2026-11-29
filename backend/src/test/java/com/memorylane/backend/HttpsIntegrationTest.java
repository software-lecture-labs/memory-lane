package com.memorylane.backend;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.FileInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.util.Base64;
import java.util.UUID;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.TrustManagerFactory;

/**
 * ML-32: the backend serves its API over HTTPS with the PEM settings that README documents for
 * backend/.env, and certificate checks stay on. A client that trusts the certificate signs up and
 * in; a client that does not trust it, or that reaches the server under a name the certificate
 * does not list, is refused; plain HTTP on the TLS port gets no API answer.
 *
 * <p>The certificate is made for this run with the JDK's keytool, so no key is kept in the repo.
 * It lists only "localhost", so 127.0.0.1 is a name it does not cover.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@RequiresDocker
class HttpsIntegrationTest {
    private static final Path DIRECTORY = createCertificate();

    @Value("${local.server.port}") int port;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> SharedPostgres.container().getJdbcUrl());
        registry.add("spring.datasource.username", () -> SharedPostgres.container().getUsername());
        registry.add("spring.datasource.password", () -> SharedPostgres.container().getPassword());
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> 2);
        // Same keys as in README's backend/.env example.
        registry.add("server.ssl.bundle", () -> "memorylane");
        registry.add("spring.ssl.bundle.pem.memorylane.keystore.certificate",
                () -> DIRECTORY.resolve("server.crt").toUri().toString());
        registry.add("spring.ssl.bundle.pem.memorylane.keystore.private-key",
                () -> DIRECTORY.resolve("server.key").toUri().toString());
    }

    @Test
    void aClientThatTrustsTheCertificateSignsUpAndInOverHttps() throws Exception {
        HttpClient trusting = HttpClient.newBuilder().sslContext(trusting()).build();
        var health = trusting.send(get("https://localhost:" + port + "/api/health"), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, health.statusCode(), health.body());

        String body = TestApi.credentials();
        assertEquals(201, trusting.send(post("/api/v1/auth/register", body), HttpResponse.BodyHandlers.ofString())
                .statusCode());
        var login = trusting.send(post("/api/v1/auth/login", body), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, login.statusCode(), login.body());
        assertTrue(login.body().contains("\"accessToken\""), "signed in over HTTPS");
    }

    @Test
    void aClientThatDoesNotTrustTheCertificateIsRefused() {
        // The JDK's default trust store, like a phone without the local CA installed.
        HttpClient defaults = HttpClient.newHttpClient();
        var error = assertThrows(IOException.class,
                () -> defaults.send(get("https://localhost:" + port + "/api/health"), HttpResponse.BodyHandlers.ofString()));
        assertHandshakeFailure(error);
    }

    @Test
    void aNameTheCertificateDoesNotListIsRefusedEvenWhenTheCertificateIsTrusted() throws Exception {
        HttpClient trusting = HttpClient.newBuilder().sslContext(trusting()).build();
        var error = assertThrows(IOException.class,
                () -> trusting.send(get("https://127.0.0.1:" + port + "/api/health"), HttpResponse.BodyHandlers.ofString()));
        assertHandshakeFailure(error);
    }

    @Test
    void plainHttpOnTheTlsPortGetsNoApiAnswer() throws Exception {
        var response = HttpClient.newHttpClient()
                .send(get("http://localhost:" + port + "/api/health"), HttpResponse.BodyHandlers.ofString());
        assertEquals(400, response.statusCode());
        assertFalse(response.body().contains("\"status\""), response.body());
    }

    private static void assertHandshakeFailure(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SSLHandshakeException) return;
        }
        fail("expected a TLS handshake failure, got: " + error);
    }

    private HttpRequest get(String url) {
        return HttpRequest.newBuilder(URI.create(url)).GET().build();
    }

    private HttpRequest post(String path, String json) {
        return HttpRequest.newBuilder(URI.create("https://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)).build();
    }

    /** An SSL context that trusts only this run's certificate, as a phone with the local CA would. */
    private static SSLContext trusting() throws Exception {
        KeyStore trusted = KeyStore.getInstance("PKCS12");
        trusted.load(null, null);
        try (var in = Files.newInputStream(DIRECTORY.resolve("server.crt"))) {
            trusted.setCertificateEntry("server",
                    java.security.cert.CertificateFactory.getInstance("X.509").generateCertificate(in));
        }
        TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        factory.init(trusted);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, factory.getTrustManagers(), null);
        return context;
    }

    /** Makes a self-signed localhost certificate with keytool and writes it as PEM files. */
    private static Path createCertificate() {
        try {
            Path directory = Files.createTempDirectory("memorylane-tls");
            directory.toFile().deleteOnExit();
            Path store = directory.resolve("server.p12");
            char[] password = UUID.randomUUID().toString().toCharArray();
            Process keytool = new ProcessBuilder(
                    Path.of(System.getProperty("java.home"), "bin", "keytool").toString(),
                    "-genkeypair", "-alias", "server", "-keyalg", "EC", "-groupname", "secp256r1",
                    "-dname", "CN=localhost", "-ext", "SAN=dns:localhost", "-validity", "2",
                    "-keystore", store.toString(), "-storetype", "PKCS12",
                    "-storepass", new String(password), "-keypass", new String(password))
                    .redirectErrorStream(true).start();
            String output = new String(keytool.getInputStream().readAllBytes());
            if (keytool.waitFor() != 0) throw new IllegalStateException("keytool failed: " + output);

            KeyStore keys = KeyStore.getInstance("PKCS12");
            try (var in = new FileInputStream(store.toFile())) {
                keys.load(in, password);
            }
            Certificate certificate = keys.getCertificate("server");
            Files.writeString(directory.resolve("server.crt"), pem("CERTIFICATE", certificate.getEncoded()));
            Files.writeString(directory.resolve("server.key"),
                    pem("PRIVATE KEY", keys.getKey("server", password).getEncoded()));
            Files.delete(store);
            // Registered after the directory, so they are deleted before it when the JVM exits.
            directory.resolve("server.crt").toFile().deleteOnExit();
            directory.resolve("server.key").toFile().deleteOnExit();
            return directory;
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }

    private static String pem(String type, byte[] der) {
        return "-----BEGIN " + type + "-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(der)
                + "\n-----END " + type + "-----\n";
    }
}
