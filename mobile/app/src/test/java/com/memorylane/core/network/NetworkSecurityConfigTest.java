package com.memorylane.core.network;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import javax.xml.parsers.DocumentBuilderFactory;

/**
 * ML-32: certificate checks are never switched off. The release configuration trusts only the
 * system's CAs and refuses plain HTTP; the debug one also allows plain HTTP and trusts a CA the
 * developer installed, the latter only through debug-overrides; and no code replaces Android's own
 * certificate or host name checks. Unit tests run in the app module's folder.
 */
public class NetworkSecurityConfigTest {
    private static final String ANDROID = "http://schemas.android.com/apk/res/android";
    private static final File RELEASE = new File("src/main/res/xml/network_security_config.xml");
    private static final File DEBUG = new File("src/debug/res/xml/network_security_config.xml");

    @Test
    public void releaseTrustsOnlySystemAuthoritiesAndRefusesPlainHttp() throws Exception {
        Element config = parse(RELEASE);
        Element base = only(config, "base-config");
        assertEquals("false", base.getAttribute("cleartextTrafficPermitted"));
        assertEquals(List.of("system"), anchors(base));
        assertEquals("no per-domain exceptions", 0, config.getElementsByTagName("domain-config").getLength());
        assertEquals("no user-installed CA in release", 0, config.getElementsByTagName("debug-overrides").getLength());
    }

    @Test
    public void debugAddsOnlyPlainHttpAndAUserInstalledCa() throws Exception {
        Element release = parse(RELEASE);
        Element debug = parse(DEBUG);
        assertEquals("true", only(debug, "base-config").getAttribute("cleartextTrafficPermitted"));
        assertEquals(anchors(only(release, "base-config")), anchors(only(debug, "base-config")));
        assertEquals("a user-installed CA, only in debuggable builds", List.of("user"),
                anchors(only(debug, "debug-overrides")));
        assertEquals(0, debug.getElementsByTagName("domain-config").getLength());
    }

    @Test
    public void noConfigurationSkipsCertificatePins() throws Exception {
        for (File file : new File[] {RELEASE, DEBUG}) {
            NodeList certificates = parse(file).getElementsByTagName("certificates");
            for (int i = 0; i < certificates.getLength(); i++) {
                assertFalse(file + " must not override pins",
                        "true".equals(((Element) certificates.item(i)).getAttribute("overridePins")));
            }
        }
    }

    @Test
    public void theManifestUsesTheConfigurationAndNoBuildTypeReplacesIt() throws Exception {
        Element application = only(parse(new File("src/main/AndroidManifest.xml")), "application");
        assertEquals("@xml/network_security_config", application.getAttributeNS(ANDROID, "networkSecurityConfig"));
        assertEquals("false", application.getAttributeNS(ANDROID, "usesCleartextTraffic"));
        assertFalse("release has no configuration of its own",
                new File("src/release/res/xml/network_security_config.xml").exists());
        assertFalse("debug relies on its network configuration, not on a manifest override",
                new File("src/debug/AndroidManifest.xml").exists());
    }

    @Test
    public void noCodeReplacesTheSystemCertificateOrHostNameChecks() throws IOException {
        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : (Iterable<Path>) files.filter(path -> path.toString().endsWith(".java"))::iterator) {
                String code = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
                for (String api : new String[] {"X509TrustManager", "TrustManagerFactory", "HostnameVerifier",
                        "sslSocketFactory", "SSLContext"}) {
                    if (code.contains(api)) offenders.add(file + ": " + api);
                }
            }
        }
        assertTrue("certificate checks are left to Android: " + offenders, offenders.isEmpty());
    }

    private static Element parse(File file) throws Exception {
        assertTrue(file + " exists", file.isFile());
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        Document document = factory.newDocumentBuilder().parse(file);
        return document.getDocumentElement();
    }

    private static Element only(Element parent, String tag) {
        NodeList found = parent.getElementsByTagName(tag);
        assertEquals("exactly one <" + tag + ">", 1, found.getLength());
        return (Element) found.item(0);
    }

    private static List<String> anchors(Element element) {
        List<String> sources = new ArrayList<>();
        NodeList certificates = element.getElementsByTagName("certificates");
        for (int i = 0; i < certificates.getLength(); i++) {
            sources.add(((Element) certificates.item(i)).getAttribute("src"));
        }
        return sources;
    }
}
