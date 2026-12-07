package society;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** The public events page, and staff login / logout. */
final class PublicPages {
    private static final int MAX_FAILED_LOGINS = 5;
    private static final long LOCK_MILLIS = 15 * 60 * 1000L;
    /** "ip|username" -> {failed attempts, time of first failure}. Kept in memory, so a restart clears it. */
    private static final ConcurrentHashMap<String, long[]> FAILED = new ConcurrentHashMap<>();

    private PublicPages() {}

    static void home(Req r) throws Exception {
        String today = LocalDate.now().toString();
        String upcoming;
        String past;
        try (Connection c = Db.connect()) {
            upcoming = EventPages.cards(c,
                    "SELECT * FROM events WHERE event_date >= ? ORDER BY event_date, start_time IS NULL, start_time",
                    today, false);
            past = EventPages.cards(c,
                    "SELECT * FROM events WHERE event_date < ? ORDER BY event_date DESC, start_time DESC LIMIT 6",
                    today, false);
        }
        Map<String, String> v = new HashMap<>();
        v.put("society", Html.esc(Html.society));
        v.put("upcoming", upcoming.isEmpty()
                ? "<div class=\"empty-state\">No upcoming events right now. Please check back soon.</div>"
                : "<div class=\"event-grid\">" + upcoming + "</div>");
        v.put("past", past.isEmpty() ? ""
                : "<section class=\"section\"><h2 class=\"section-title\">Recent events</h2>"
                + "<div class=\"event-grid past\">" + past + "</div></section>");
        r.page("Events", "home.html", v, "events");
    }

    static void loginForm(Req r) throws IOException {
        if (r.user != null) {
            r.redirect("/admin");
            return;
        }
        renderLogin(r, "", null);
    }

    static void login(Req r) throws Exception {
        String username = r.f("username");
        String password = r.form.containsKey("password") ? r.form.get("password") : "";
        // Lock one username from one address, so many people sharing a network (campus Wi-Fi,
        // Docker on a laptop) do not lock each other out.
        String ip = r.ip() + "|" + username.toLowerCase(java.util.Locale.ROOT);

        if (isLocked(ip)) {
            renderLogin(r, username, "Too many failed attempts. Please wait 15 minutes and try again.");
            return;
        }
        String storedHash = null;
        try (Connection c = Db.connect();
             PreparedStatement ps = c.prepareStatement("SELECT password_hash FROM admins WHERE username = ?")) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    storedHash = rs.getString(1);
                }
            }
        }
        if (!Auth.verifyPassword(password, storedHash)) {
            recordFailure(ip);
            renderLogin(r, username, "Incorrect username or password.");
            return;
        }
        FAILED.remove(ip);
        Db.update("UPDATE admins SET last_login = ? WHERE username = ?",
                Timestamp.valueOf(LocalDateTime.now()), username);
        r.ex.getResponseHeaders().add("Set-Cookie", Auth.loginCookie(username));
        r.redirect("/admin");
    }

    static void logout(Req r) throws IOException {
        r.ex.getResponseHeaders().add("Set-Cookie", Auth.logoutCookie());
        r.redirect("/?msg=loggedout");
    }

    private static void renderLogin(Req r, String username, String error) throws IOException {
        Map<String, String> v = new HashMap<>();
        v.put("username", Html.esc(username));
        v.put("error", Html.alert("error", error));
        r.page(error == null ? 200 : 401, "Staff login", "login.html", v, "login");
    }

    private static boolean isLocked(String ip) {
        long[] f = FAILED.get(ip);
        if (f == null) {
            return false;
        }
        if (System.currentTimeMillis() - f[1] > LOCK_MILLIS) {
            FAILED.remove(ip);
            return false;
        }
        return f[0] >= MAX_FAILED_LOGINS;
    }

    private static void recordFailure(String ip) {
        long now = System.currentTimeMillis();
        FAILED.compute(ip, (key, f) -> {
            if (f == null || now - f[1] > LOCK_MILLIS) {
                return new long[] {1, now};
            }
            f[0]++;
            return f;
        });
    }
}
