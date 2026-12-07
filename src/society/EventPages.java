package society;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Event cards (public page) and the admin page for creating / deleting events. */
final class EventPages {
    private static final DateTimeFormatter LONG_DATE = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);

    private EventPages() {}

    // ---------- shared rendering ----------

    /** Runs a query with one date parameter and returns the events as HTML cards ("" if none). */
    static String cards(Connection c, String sql, String dateParam, boolean withDelete) throws SQLException {
        StringBuilder sb = new StringBuilder();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, dateParam);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    sb.append(card(rs, withDelete));
                }
            }
        }
        return sb.toString();
    }

    private static String card(ResultSet rs, boolean withDelete) throws SQLException {
        LocalDate date = LocalDate.parse(rs.getString("event_date"));
        String time = timeRange(rs.getString("start_time"), rs.getString("end_time"));
        String location = rs.getString("location");
        String description = rs.getString("description");

        StringBuilder sb = new StringBuilder("<article class=\"event-card\">");
        sb.append("<div class=\"event-date\"><span class=\"event-month\">").append(date.format(MONTH))
          .append("</span><span class=\"event-day\">").append(date.getDayOfMonth()).append("</span></div>");
        sb.append("<div class=\"event-body\"><h3>").append(Html.esc(rs.getString("title"))).append("</h3>");
        sb.append("<p class=\"event-meta\">").append(date.format(LONG_DATE));
        if (!time.isEmpty()) {
            sb.append(" &middot; ").append(time);
        }
        sb.append("</p>");
        if (location != null && !location.isEmpty()) {
            sb.append("<p class=\"event-meta\"><strong>Where:</strong> ").append(Html.esc(location)).append("</p>");
        }
        if (description != null && !description.isEmpty()) {
            sb.append("<p class=\"event-desc\">").append(Html.esc(description).replace("\n", "<br>")).append("</p>");
        }
        if (withDelete) {
            sb.append("<form method=\"post\" action=\"/admin/events/delete\" class=\"event-actions\"")
              .append(" onsubmit=\"return confirm('Delete this event?')\">")
              .append("<input type=\"hidden\" name=\"id\" value=\"").append(rs.getInt("id")).append("\">")
              .append("<span class=\"muted small\">Added by ").append(Html.esc(rs.getString("created_by"))).append("</span>")
              .append("<button class=\"btn btn-sm btn-danger-ghost\" type=\"submit\">Delete</button></form>");
        }
        sb.append("</div></article>");
        return sb.toString();
    }

    private static String timeRange(String start, String end) {
        if (start == null) {
            return "";
        }
        String s = LocalTime.parse(start).format(TIME);
        return end == null ? s : s + " &ndash; " + LocalTime.parse(end).format(TIME);
    }

    /** Short list of the next few events for the dashboard. */
    static String miniList(Connection c, LocalDate today) throws SQLException {
        StringBuilder sb = new StringBuilder();
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT * FROM events WHERE event_date >= ? ORDER BY event_date, start_time IS NULL, start_time LIMIT 5")) {
            ps.setString(1, today.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    LocalDate d = LocalDate.parse(rs.getString("event_date"));
                    String time = timeRange(rs.getString("start_time"), null);
                    sb.append("<li><span class=\"mini-title\">").append(Html.esc(rs.getString("title")))
                      .append("</span><span class=\"muted\">").append(d.format(SHORT_DATE))
                      .append(time.isEmpty() ? "" : " &middot; " + time).append("</span></li>");
                }
            }
        }
        return sb.length() == 0
                ? "<p class=\"muted\">No upcoming events. <a href=\"/admin/events\">Create one</a>.</p>"
                : "<ul class=\"mini-list\">" + sb + "</ul>";
    }

    // ---------- admin pages ----------

    static void admin(Req r) throws Exception {
        renderAdmin(r, new HashMap<String, String>(), null);
    }

    private static void renderAdmin(Req r, Map<String, String> values, String error) throws Exception {
        String today = LocalDate.now().toString();
        String upcoming;
        String past;
        try (Connection c = Db.connect()) {
            upcoming = cards(c,
                    "SELECT * FROM events WHERE event_date >= ? ORDER BY event_date, start_time IS NULL, start_time",
                    today, true);
            past = cards(c,
                    "SELECT * FROM events WHERE event_date < ? ORDER BY event_date DESC, start_time DESC LIMIT 20",
                    today, true);
        }
        Map<String, String> v = new HashMap<>();
        for (String k : new String[] {"title", "event_date", "start_time", "end_time", "location", "description"}) {
            v.put(k, Html.esc(values.get(k)));
        }
        v.put("today", today);
        v.put("error", Html.alert("error", error));
        v.put("upcoming", upcoming.isEmpty() ? "<p class=\"muted\">No upcoming events yet.</p>" : upcoming);
        v.put("past", past.isEmpty() ? "<p class=\"muted\">No past events.</p>" : past);
        r.page(error == null ? 200 : 400, "Events", "events_admin.html", v, "admin-events");
    }

    static void create(Req r) throws Exception {
        Map<String, String> values = new HashMap<>();
        for (String k : new String[] {"title", "event_date", "start_time", "end_time", "location", "description"}) {
            values.put(k, r.f(k));
        }
        String title = values.get("title");
        String location = values.get("location");
        String description = values.get("description");
        LocalDate date = null;
        LocalTime start = null;
        LocalTime end = null;
        String error = null;

        try {
            date = LocalDate.parse(values.get("event_date"));
            if (!values.get("start_time").isEmpty()) start = LocalTime.parse(values.get("start_time"));
            if (!values.get("end_time").isEmpty()) end = LocalTime.parse(values.get("end_time"));
        } catch (DateTimeParseException e) {
            error = "Please enter a valid date and time.";
        }
        if (error == null) {
            if (title.isEmpty() || title.length() > 150) error = "Title is required (max 150 characters).";
            else if (location.length() > 150) error = "Location is too long (max 150 characters).";
            else if (description.length() > 2000) error = "Description is too long (max 2000 characters).";
            else if (end != null && start == null) error = "Add a start time if you set an end time.";
            else if (end != null && !end.isAfter(start)) error = "End time must be after the start time.";
        }
        if (error != null) {
            renderAdmin(r, values, error);
            return;
        }
        Db.update("INSERT INTO events (title, description, event_date, start_time, end_time, location, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                title, Db.nz(description), date.toString(),
                start == null ? null : start.toString(), end == null ? null : end.toString(),
                Db.nz(location), r.user);
        r.redirect("/admin/events?msg=event_added");
    }

    static void delete(Req r) throws Exception {
        int id = VisitorPages.parseId(r.f("id"));
        if (id > 0) {
            Db.update("DELETE FROM events WHERE id = ?", id);
        }
        r.redirect("/admin/events?msg=event_deleted");
    }
}
