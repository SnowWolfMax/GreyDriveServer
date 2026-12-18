package com.cloudlith.bootstrap;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BootstrapConfigTest {

    @Test
    void addsMissingKeysWhilePreservingExistingValues() throws Exception {
        String existing = """
                server:
                  port: 18080
                  address: 127.0.0.1
                cloudlith:
                  data-dir: /var/cloudlith
                  custom-key: keep-me
                  admin:
                    enabled: false
                    port: 8081
                  security:
                    mfa-required: false
                """;
        String merged = Bootstrap.mergeYaml(existing, defaultConfig());
        Map<String, Object> root = load(merged);

        Map<String, Object> server = map(root.get("server"));
        assertEquals(18080, server.get("port"));
        assertEquals("127.0.0.1", server.get("address"));
        assertTrue(server.containsKey("tomcat"), "缺少的新配置段应补齐");

        Map<String, Object> cloudlith = map(root.get("cloudlith"));
        assertEquals("/var/cloudlith", cloudlith.get("data-dir"));
        assertEquals("keep-me", cloudlith.get("custom-key"));
        assertEquals(false, map(cloudlith.get("security")).get("mfa-required"));
        assertTrue(map(cloudlith.get("security")).containsKey("trusted-proxies"));
        assertEquals(8388608, ((Number) cloudlith.get("chunk-size")).intValue());
        assertEquals(8081, map(cloudlith.get("admin")).get("port"));
    }

    @Test
    void leavesCompleteConfigUntouched() throws Exception {
        String defaults = defaultConfig();
        assertEquals(defaults, Bootstrap.mergeYaml(defaults, defaults));
    }

    @Test
    void fillsMissingSectionsInSparseConfig() throws Exception {
        String existing = "cloudlith:\n  data-dir: ./custom-data\n";
        Map<String, Object> root = load(Bootstrap.mergeYaml(existing, defaultConfig()));

        assertEquals("./custom-data", map(root.get("cloudlith")).get("data-dir"));
        assertTrue(root.containsKey("server"));
        assertTrue(root.containsKey("spring"));
        Map<String, Object> security = map(map(root.get("cloudlith")).get("security"));
        assertEquals(true, security.get("mfa-required"));
        assertFalse(security.containsKey("unknown"));
    }

    private String defaultConfig() throws IOException {
        try (InputStream in = Bootstrap.class.getResourceAsStream("/application.yml")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private Map<String, Object> load(String text) {
        Object loaded = new Yaml(new SafeConstructor(new LoaderOptions())).load(text);
        return map(loaded);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> map(Object value) {
        return (Map<String, Object>) value;
    }
}
