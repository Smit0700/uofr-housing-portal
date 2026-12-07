package society;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Reads settings from real environment variables first, then from the .env file. */
final class Config {
    private static final Map<String, String> FILE_VALUES = new HashMap<>();

    private Config() {}

    static void load(Path envFile) throws IOException {
        if (!Files.exists(envFile)) {
            return;
        }
        for (String line : Files.readAllLines(envFile, StandardCharsets.UTF_8)) {
            String t = line.trim();
            if (t.isEmpty() || t.startsWith("#")) {
                continue;
            }
            int eq = t.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String key = t.substring(0, eq).trim();
            String value = t.substring(eq + 1).trim();
            boolean quoted = value.length() >= 2
                    && ((value.startsWith("\"") && value.endsWith("\""))
                    || (value.startsWith("'") && value.endsWith("'")));
            if (quoted) {
                value = value.substring(1, value.length() - 1);
            }
            FILE_VALUES.put(key, value);
        }
    }

    static String get(String key, String defaultValue) {
        String env = System.getenv(key);
        if (env != null && !env.isEmpty()) {
            return env;
        }
        String v = FILE_VALUES.get(key);
        return (v == null || v.isEmpty()) ? defaultValue : v;
    }

    static String require(String key) {
        String v = get(key, null);
        if (v == null) {
            throw new IllegalStateException("Missing setting " + key + ". Add it to the .env file (see .env.example).");
        }
        return v;
    }
}
