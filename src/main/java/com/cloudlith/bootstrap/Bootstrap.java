package com.cloudlith.bootstrap;

import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.FileSystemResource;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.representer.Representer;
import org.yaml.snakeyaml.resolver.Resolver;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 首次运行初始化：生成 ./config/application.yml，并创建数据目录。
 * 已存在的配置保留已有值，只补齐新版本新增的配置键，保证升级后能拿到新增默认参数。
 */
public final class Bootstrap {

    private static final String DEFAULT_CONFIG_RESOURCE = "/application.yml";

    private Bootstrap() {
    }

    public static void init() {
        Path cwd = Paths.get("").toAbsolutePath().normalize();
        Path configDir = cwd.resolve("config");
        Path configFile = configDir.resolve("application.yml");
        try {
            Files.createDirectories(configDir);
            syncConfig(configFile);
        } catch (IOException e) {
            throw new IllegalStateException("无法初始化配置文件: " + configFile, e);
        }

        String dataDir = resolveDataDir(configFile);
        Path data = cwd.resolve(dataDir).normalize();
        try {
            for (String sub : List.of("", "db", "storage", "storage/blobs", "chunks", "thumbnails", "tmp", "secrets", "logs")) {
                Files.createDirectories(data.resolve(sub));
            }
        } catch (IOException e) {
            throw new IllegalStateException("无法初始化数据目录: " + data, e);
        }
    }

    private static void syncConfig(Path configFile) throws IOException {
        String defaultText = readDefaultConfig();
        if (Files.notExists(configFile)) {
            Files.writeString(configFile, defaultText, StandardCharsets.UTF_8);
            return;
        }
        String existingText = Files.readString(configFile, StandardCharsets.UTF_8);
        String merged;
        try {
            merged = mergeYaml(existingText, defaultText);
        } catch (RuntimeException e) {
            // 已有配置无法解析时保持原样，让 Spring 启动阶段给出明确错误
            return;
        }
        if (!merged.equals(existingText)) {
            Files.writeString(configFile, merged, StandardCharsets.UTF_8);
        }
    }

    private static String readDefaultConfig() throws IOException {
        try (InputStream in = Bootstrap.class.getResourceAsStream(DEFAULT_CONFIG_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("classpath:/application.yml not found");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /**
     * 以默认配置为模板合并已有配置：已有键（含嵌套映射）保留原值，缺失的新键按默认值补齐。
     * 没有缺失键时原样返回，避免无意义地重写文件。
     */
    static String mergeYaml(String existingText, String defaultText) {
        DumperOptions dumperOptions = new DumperOptions();
        dumperOptions.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        dumperOptions.setIndent(2);
        dumperOptions.setIndicatorIndent(0);
        dumperOptions.setPrettyFlow(true);
        dumperOptions.setAllowUnicode(true);
        dumperOptions.setSplitLines(false);
        dumperOptions.setWidth(4096);
        LoaderOptions loaderOptions = new LoaderOptions();
        Yaml yaml = new Yaml(new SafeConstructor(loaderOptions), new Representer(dumperOptions),
                dumperOptions, loaderOptions, new Resolver());

        Map<String, Object> existing = loadMap(yaml, existingText);
        Map<String, Object> defaults = loadMap(yaml, defaultText);
        boolean[] added = {false};
        Map<String, Object> merged = mergeMaps(defaults, existing, added);
        if (!added[0]) {
            return existingText;
        }
        return yaml.dump(merged);
    }

    private static Map<String, Object> loadMap(Yaml yaml, String text) {
        if (text == null || text.isBlank()) {
            return new LinkedHashMap<>();
        }
        Object loaded = yaml.load(text);
        if (loaded == null) {
            return new LinkedHashMap<>();
        }
        if (!(loaded instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException("配置文件根节点必须是映射");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() != null) {
                result.put(entry.getKey().toString(), entry.getValue());
            }
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mergeMaps(Map<String, Object> defaults, Map<String, Object> existing,
                                                 boolean[] added) {
        Map<String, Object> merged = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : defaults.entrySet()) {
            String key = entry.getKey();
            Object defaultValue = entry.getValue();
            if (!existing.containsKey(key)) {
                added[0] = true;
                merged.put(key, defaultValue);
                continue;
            }
            Object existingValue = existing.get(key);
            if (defaultValue instanceof Map<?, ?> defaultMap && existingValue instanceof Map<?, ?> existingMap) {
                merged.put(key, mergeMaps((Map<String, Object>) defaultMap,
                        (Map<String, Object>) existingMap, added));
            } else {
                merged.put(key, existingValue);
            }
        }
        for (Map.Entry<String, Object> entry : existing.entrySet()) {
            if (!defaults.containsKey(entry.getKey())) {
                merged.put(entry.getKey(), entry.getValue());
            }
        }
        return merged;
    }

    private static String resolveDataDir(Path configFile) {
        try {
            YamlPropertySourceLoader loader = new YamlPropertySourceLoader();
            List<PropertySource<?>> sources = loader.load("bootstrap", new FileSystemResource(configFile));
            for (PropertySource<?> source : sources) {
                Object value = source.getProperty("cloudlith.data-dir");
                if (value != null && !value.toString().isBlank()) {
                    return value.toString();
                }
            }
        } catch (Exception ignored) {
            // 配置解析失败时使用默认目录，Spring 启动阶段会给出明确错误
        }
        return "./data";
    }
}
