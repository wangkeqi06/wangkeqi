package com.qilin.common.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads developer-friendly dotenv files before Spring configuration is bound.
 * Existing system/container environment variables keep higher precedence.
 */
public class DotenvEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    private static final String SOURCE_NAME = "qilinDotenv";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Path projectRoot = findProjectRoot();
        if (projectRoot == null) {
            return;
        }

        Map<String, Object> values = new LinkedHashMap<>();
        values.putAll(load(projectRoot.resolve("config/.env")));
        boolean ideWorkspace = Boolean.getBoolean("qilin.ide")
                || (System.getenv("SHOP_IP") == null
                && Files.isDirectory(projectRoot.resolve(".git")));
        if (ideWorkspace) {
            values.putAll(load(projectRoot.resolve("config/ide.override.env")));
        }
        if (values.isEmpty()) {
            return;
        }

        if (environment.getPropertySources().contains(SOURCE_NAME)) {
            environment.getPropertySources().remove(SOURCE_NAME);
        }
        environment.getPropertySources().addLast(new MapPropertySource(SOURCE_NAME, values));
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }

    static Map<String, String> parse(List<String> lines) {
        Map<String, String> values = new LinkedHashMap<>();
        for (String raw : lines) {
            String line = raw == null ? "" : raw.strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (line.startsWith("export ")) {
                line = line.substring("export ".length()).strip();
            }
            int separator = line.indexOf('=');
            if (separator <= 0) {
                continue;
            }
            String key = line.substring(0, separator).strip();
            String value = line.substring(separator + 1).strip();
            if ((value.startsWith("\"") && value.endsWith("\""))
                    || (value.startsWith("'") && value.endsWith("'"))) {
                value = value.substring(1, value.length() - 1);
            }
            values.put(key, value);
        }
        return values;
    }

    private Map<String, String> load(Path path) {
        if (!Files.isRegularFile(path)) {
            return Map.of();
        }
        try {
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            return parse(lines);
        } catch (IOException ignored) {
            return Map.of();
        }
    }

    private Path findProjectRoot() {
        Path current = Path.of(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
        for (int depth = 0; depth < 4 && current != null; depth++) {
            if (Files.isRegularFile(current.resolve("config/.env"))) {
                return current;
            }
            current = current.getParent();
        }
        return null;
    }
}
