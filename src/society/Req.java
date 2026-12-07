package society;

import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** One incoming request: its parameters, the logged-in user, and helpers to answer it. */
final class Req {
    private static final Map<String, String> MESSAGES = new HashMap<>();
    static {
        MESSAGES.put("added", "Visitor entry saved.");
        MESSAGES.put("exit", "Exit time recorded.");
        MESSAGES.put("deleted", "Visitor entry deleted.");
        MESSAGES.put("event_added", "Event published. It now shows on the public page.");
        MESSAGES.put("event_deleted", "Event deleted.");
        MESSAGES.put("loggedout", "You have been logged out.");
    }

    final HttpExchange ex;
    final String method;
    final String path;
    final Map<String, String> query;
    final Map<String, String> form;
    final String user;

    Req(HttpExchange ex, Map<String, String> form, String user) {
        this.ex = ex;
        this.method = ex.getRequestMethod();
        this.path = ex.getRequestURI().getPath();
        this.query = Http.parseParams(ex.getRequestURI().getRawQuery());
        this.form = form;
        this.user = user;
    }

    /** Query-string value, trimmed, never null. */
    String q(String key) {
        String v = query.get(key);
        return v == null ? "" : v.trim();
    }

    /** Form value, trimmed, never null. */
    String f(String key) {
        String v = form.get(key);
        return v == null ? "" : v.trim();
    }

    /**
     * The visitor's IP address. Behind a reverse proxy (TRUST_PROXY=true) every request comes from the
     * proxy, so the real address is the last entry the proxy added to X-Forwarded-For.
     */
    String ip() {
        if (Boolean.parseBoolean(Config.get("TRUST_PROXY", "false"))) {
            String forwarded = ex.getRequestHeaders().getFirst("X-Forwarded-For");
            if (forwarded != null && !forwarded.trim().isEmpty()) {
                String[] parts = forwarded.split(",");
                return parts[parts.length - 1].trim();
            }
        }
        return ex.getRemoteAddress().getAddress().getHostAddress();
    }

    void redirect(String location) throws IOException {
        Http.redirect(ex, location);
    }

    void page(String title, String template, Map<String, String> vars, String activeNav) throws IOException {
        page(200, title, template, vars, activeNav);
    }

    /** Renders a page template inside web/templates/layout.html. */
    void page(int status, String title, String template, Map<String, String> vars, String activeNav)
            throws IOException {
        Map<String, String> layout = new HashMap<>();
        boolean adminArea = user != null && path.startsWith("/admin");
        layout.put("title", Html.esc(title));
        layout.put("society", Html.esc(Html.society));
        layout.put("brandHref", adminArea ? "/admin" : "/");
        layout.put("bodyClass", adminArea ? "admin" : "public");
        layout.put("nav", nav(adminArea, activeNav));
        layout.put("flash", MESSAGES.containsKey(q("msg")) ? Html.alert("success", MESSAGES.get(q("msg"))) : "");
        layout.put("content", Html.render(template, vars));
        byte[] body = Html.render("layout.html", layout).getBytes(StandardCharsets.UTF_8);
        Http.send(ex, status, "text/html; charset=utf-8", body);
    }

    private String nav(boolean adminArea, String active) {
        StringBuilder sb = new StringBuilder();
        if (adminArea) {
            link(sb, "/admin", "Dashboard", "dashboard", active);
            link(sb, "/admin/visitors/new", "New entry", "new", active);
            link(sb, "/admin/visitors", "Visitors", "visitors", active);
            link(sb, "/admin/events", "Events", "admin-events", active);
            link(sb, "/", "Public page", "", active);
            sb.append("<form method=\"post\" action=\"/logout\" class=\"nav-form\">")
              .append("<button type=\"submit\" class=\"nav-link\">Log out</button></form>");
        } else {
            link(sb, "/", "Events", "events", active);
            if (user != null) {
                link(sb, "/admin", "Admin dashboard", "", active);
            } else {
                link(sb, "/login", "Staff login", "login", active);
            }
        }
        return sb.toString();
    }

    private static void link(StringBuilder sb, String href, String label, String key, String active) {
        sb.append("<a class=\"nav-link").append(key.equals(active) ? " active" : "").append("\" href=\"")
          .append(href).append("\">").append(Html.esc(label)).append("</a>");
    }
}
