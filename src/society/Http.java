package society;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** Low-level HTTP helpers: reading forms, sending responses. */
final class Http {
    private static final int MAX_BODY = 100_000;

    private Http() {}

    /** Parses "a=1&b=two" (query strings and HTML form posts). */
    static Map<String, String> parseParams(String raw) {
        Map<String, String> map = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) {
            return map;
        }
        for (String pair : raw.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String key = eq < 0 ? pair : pair.substring(0, eq);
            String value = eq < 0 ? "" : pair.substring(eq + 1);
            try {
                map.put(URLDecoder.decode(key, "UTF-8"), URLDecoder.decode(value, "UTF-8"));
            } catch (UnsupportedEncodingException | IllegalArgumentException e) {
                // skip a malformed pair
            }
        }
        return map;
    }

    static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    static String readBody(HttpExchange ex) throws IOException {
        InputStream in = ex.getRequestBody();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int total = 0;
        int n;
        while ((n = in.read(buf)) != -1) {
            total += n;
            if (total > MAX_BODY) {
                throw new IOException("Request body too large");
            }
            out.write(buf, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    /** Blocks form posts that come from another website (extra protection on top of SameSite cookies). */
    static boolean sameOrigin(HttpExchange ex) {
        String origin = ex.getRequestHeaders().getFirst("Origin");
        if (origin == null) {
            return true;
        }
        // Extra site addresses allowed to post forms, e.g. a GitHub Codespaces URL, where the
        // browser's address differs from the Host header the app receives.
        for (String allowed : Config.get("ALLOWED_ORIGINS", "").split(",")) {
            String a = allowed.trim();
            while (a.endsWith("/")) {
                a = a.substring(0, a.length() - 1);
            }
            if (!a.isEmpty() && a.equalsIgnoreCase(origin)) {
                return true;
            }
        }
        String host = ex.getRequestHeaders().getFirst("Host");
        try {
            URI u = new URI(origin);
            if (u.getHost() == null || host == null) {
                return false;
            }
            String originHost = u.getHost() + (u.getPort() == -1 ? "" : ":" + u.getPort());
            return host.equalsIgnoreCase(originHost);
        } catch (URISyntaxException e) {
            return false;
        }
    }

    /** Only allows redirects back to our own admin pages. */
    static String safeAdminPath(String path, String fallback) {
        if (path == null || !path.startsWith("/admin") || path.contains("//") || path.contains("\\")
                || path.contains("\r") || path.contains("\n")) {
            return fallback;
        }
        return path;
    }

    static void send(HttpExchange ex, int status, String contentType, byte[] body) throws IOException {
        Headers h = ex.getResponseHeaders();
        h.set("Content-Type", contentType);
        h.set("X-Content-Type-Options", "nosniff");
        h.set("X-Frame-Options", "DENY");
        h.set("Referrer-Policy", "same-origin");
        h.set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        if (body.length > 0) {
            try (OutputStream os = ex.getResponseBody()) {
                os.write(body);
            }
        }
    }

    static void plain(HttpExchange ex, int status, String message) throws IOException {
        send(ex, status, "text/plain; charset=utf-8", message.getBytes(StandardCharsets.UTF_8));
    }

    static void redirect(HttpExchange ex, String location) throws IOException {
        ex.getResponseHeaders().set("Location", location);
        ex.sendResponseHeaders(303, -1);
    }
}
