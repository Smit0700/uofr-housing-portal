package society;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/** Admin dashboard and everything about visitor entries. */
final class VisitorPages {
    static final String[] PURPOSES = {
        "Guest", "Delivery", "Service / repair", "Cab / taxi", "Domestic help", "Official", "Other"
    };
    private static final int MAX_ROWS = 500;
    private static final String[] FORM_FIELDS = {
        "visitor_name", "phone", "block", "room", "resident_name", "purpose",
        "people_count", "vehicle_no", "entry_time", "notes"
    };
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter LONG_DATE = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter INPUT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");

    /**
     * Sortable table columns: key, header text, SQL ORDER BY ({d} = ASC/DESC),
     * direction used on first click, CSS class. Only these keys are accepted, so
     * the sort can never be used to inject SQL.
     */
    private static final String[][] COLUMNS = {
        {"date",     "Date",     "entry_time {d}",                          "desc", ""},
        {"time",     "Time in",  "TIME(entry_time) {d}",                    "asc",  ""},
        {"name",     "Visitor",  "visitor_name {d}",                        "asc",  ""},
        {"block",    "Block",    "block {d}, LENGTH(room) {d}, room {d}",   "asc",  ""},
        {"room",     "Room",     "LENGTH(room) {d}, room {d}",              "asc",  ""},
        {"resident", "Resident", "resident_name {d}",                       "asc",  "hide-sm"},
        {"purpose",  "Purpose",  "purpose {d}",                             "asc",  ""},
        {"people",   "People",   "people_count {d}",                        "desc", "hide-sm"},
        {"vehicle",  "Vehicle",  "vehicle_no {d}",                          "asc",  "hide-sm"},
        {"exit",     "Exit",     "exit_time {d}",                           "desc", ""},
        {"addedby",  "Added by", "added_by {d}",                            "asc",  "hide-sm"},
    };

    private VisitorPages() {}

    private static String[] column(String key) {
        for (String[] c : COLUMNS) {
            if (c[0].equals(key)) return c;
        }
        return null;
    }

    static int parseId(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    // ---------- filters and sorting from the URL ----------

    private static final class Filter {
        String sort = "date";
        String dir = "desc";
        String date = "";
        String block = "";
        String q = "";
        String status = "";
        String where = "";
        final List<Object> params = new ArrayList<>();

        static Filter from(Req r) {
            Filter f = new Filter();
            if (column(r.q("sort")) != null) {
                f.sort = r.q("sort");
            }
            String dir = r.q("dir").toLowerCase(Locale.ROOT);
            f.dir = (dir.equals("asc") || dir.equals("desc")) ? dir : column(f.sort)[3];

            List<String> conditions = new ArrayList<>();
            String date = r.q("date").equals("today") ? LocalDate.now().toString() : r.q("date");
            if (!date.isEmpty()) {
                try {
                    LocalDate day = LocalDate.parse(date);
                    f.date = day.toString();
                    conditions.add("entry_time >= ? AND entry_time < ?");
                    f.params.add(Timestamp.valueOf(day.atStartOfDay()));
                    f.params.add(Timestamp.valueOf(day.plusDays(1).atStartOfDay()));
                } catch (DateTimeParseException ignored) {
                    // ignore an invalid date filter
                }
            }
            if (!r.q("block").isEmpty()) {
                f.block = r.q("block");
                conditions.add("block = ?");
                f.params.add(f.block);
            }
            if (!r.q("q").isEmpty()) {
                f.q = r.q("q");
                conditions.add("(visitor_name LIKE ? OR phone LIKE ? OR vehicle_no LIKE ? "
                        + "OR resident_name LIKE ? OR room LIKE ?)");
                for (int i = 0; i < 5; i++) {
                    f.params.add("%" + f.q + "%");
                }
            }
            if (r.q("status").equals("inside")) {
                f.status = "inside";
                conditions.add("exit_time IS NULL");
            } else if (r.q("status").equals("left")) {
                f.status = "left";
                conditions.add("exit_time IS NOT NULL");
            }
            if (!conditions.isEmpty()) {
                f.where = " WHERE " + String.join(" AND ", conditions);
            }
            return f;
        }

        String orderBy() {
            return " ORDER BY " + column(sort)[2].replace("{d}", dir.toUpperCase(Locale.ROOT)) + ", id DESC";
        }

        /** Query string with the current filters and the given sort. */
        String query(String sortKey, String sortDir) {
            StringBuilder sb = new StringBuilder();
            add(sb, "date", date);
            add(sb, "block", block);
            add(sb, "status", status);
            add(sb, "q", q);
            add(sb, "sort", sortKey);
            add(sb, "dir", sortDir);
            return sb.toString();
        }

        private static void add(StringBuilder sb, String key, String value) {
            if (value.isEmpty()) return;
            if (sb.length() > 0) sb.append('&');
            sb.append(key).append('=').append(Http.enc(value));
        }
    }

    // ---------- dashboard ----------

    static void dashboard(Req r) throws Exception {
        LocalDate today = LocalDate.now();
        Timestamp dayStart = Timestamp.valueOf(today.atStartOfDay());
        Timestamp dayEnd = Timestamp.valueOf(today.plusDays(1).atStartOfDay());
        Timestamp weekStart = Timestamp.valueOf(today.minusDays(6).atStartOfDay());
        Map<String, String> v = new HashMap<>();
        StringBuilder recent = new StringBuilder();

        try (Connection c = Db.connect()) {
            v.put("todayCount", String.valueOf(Db.scalar(c,
                    "SELECT COUNT(*) FROM visitors WHERE entry_time >= ? AND entry_time < ?", dayStart, dayEnd)));
            v.put("insideCount", String.valueOf(Db.scalar(c,
                    "SELECT COUNT(*) FROM visitors WHERE exit_time IS NULL")));
            v.put("weekCount", String.valueOf(Db.scalar(c,
                    "SELECT COUNT(*) FROM visitors WHERE entry_time >= ? AND entry_time < ?", weekStart, dayEnd)));
            v.put("eventCount", String.valueOf(Db.scalar(c,
                    "SELECT COUNT(*) FROM events WHERE event_date >= ?", today.toString())));
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT * FROM visitors ORDER BY entry_time DESC, id DESC LIMIT 8");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    recent.append(compactRow(rs, today));
                }
            }
            v.put("nextEvents", EventPages.miniList(c, today));
        }
        if (recent.length() == 0) {
            recent.append("<tr><td colspan=\"5\" class=\"empty\">No visitors recorded yet.</td></tr>");
        }
        v.put("recent", recent.toString());
        v.put("today", today.format(LONG_DATE));
        v.put("user", Html.esc(r.user));
        r.page("Dashboard", "dashboard.html", v, "dashboard");
    }

    private static String compactRow(ResultSet rs, LocalDate today) throws SQLException {
        LocalDateTime in = rs.getTimestamp("entry_time").toLocalDateTime();
        String when = in.toLocalDate().equals(today) ? in.format(TIME) : in.format(DATE);
        return "<tr><td class=\"nowrap\">" + when + "</td>"
                + "<td>" + Html.esc(rs.getString("visitor_name")) + "</td>"
                + "<td class=\"nowrap\">" + Html.esc(rs.getString("block")) + "-" + Html.esc(rs.getString("room")) + "</td>"
                + "<td>" + purposePill(rs.getString("purpose")) + "</td>"
                + "<td>" + statusBadge(rs.getTimestamp("exit_time"), in) + "</td></tr>";
    }

    // ---------- visitor list ----------

    static void list(Req r) throws Exception {
        Filter f = Filter.from(r);
        String currentQuery = f.query(f.sort, f.dir);
        String back = "/admin/visitors" + (currentQuery.isEmpty() ? "" : "?" + currentQuery);
        StringBuilder rows = new StringBuilder();
        int count = 0;
        TreeSet<String> blocks;

        try (Connection c = Db.connect()) {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT * FROM visitors" + f.where + f.orderBy() + " LIMIT " + MAX_ROWS)) {
                Db.bind(ps, f.params);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        rows.append(fullRow(rs, back));
                        count++;
                    }
                }
            }
            blocks = knownBlocks(c);
        }
        if (count == 0) {
            rows.append("<tr><td colspan=\"12\" class=\"empty\">No visitor entries match these filters.</td></tr>");
        }

        StringBuilder headers = new StringBuilder();
        for (String[] col : COLUMNS) {
            boolean active = col[0].equals(f.sort);
            String nextDir = active ? (f.dir.equals("asc") ? "desc" : "asc") : col[3];
            String arrow = active ? (f.dir.equals("asc") ? " &#9650;" : " &#9660;") : "";
            headers.append("<th").append(col[4].isEmpty() ? "" : " class=\"" + col[4] + "\"").append(">")
                   .append("<a class=\"sort").append(active ? " active" : "").append("\" href=\"/admin/visitors?")
                   .append(Html.esc(f.query(col[0], nextDir))).append("\">").append(col[1]).append(arrow)
                   .append("</a></th>");
        }

        StringBuilder blockOptions = new StringBuilder(Html.option("", "All blocks", f.block));
        for (String b : blocks) {
            blockOptions.append(Html.option(b, "Block " + b, f.block));
        }
        String statusOptions = Html.option("", "Everyone", f.status)
                + Html.option("inside", "Inside now", f.status)
                + Html.option("left", "Checked out", f.status);

        Map<String, String> v = new HashMap<>();
        v.put("count", count == MAX_ROWS
                ? "Showing the first " + MAX_ROWS + " entries. Use the filters to narrow down."
                : count + (count == 1 ? " entry" : " entries"));
        v.put("csvQuery", Html.esc(currentQuery));
        v.put("sort", Html.esc(f.sort));
        v.put("dir", Html.esc(f.dir));
        v.put("date", Html.esc(f.date));
        v.put("q", Html.esc(f.q));
        v.put("blockOptions", blockOptions.toString());
        v.put("statusOptions", statusOptions);
        v.put("headers", headers.toString());
        v.put("rows", rows.toString());
        r.page("Visitors", "visitors.html", v, "visitors");
    }

    private static String fullRow(ResultSet rs, String back) throws SQLException {
        int id = rs.getInt("id");
        LocalDateTime in = rs.getTimestamp("entry_time").toLocalDateTime();
        Timestamp out = rs.getTimestamp("exit_time");
        StringBuilder sb = new StringBuilder("<tr>");
        cell(sb, "nowrap", in.format(DATE));
        cell(sb, "nowrap", in.format(TIME));

        sb.append("<td><div class=\"cell-main\">").append(Html.esc(rs.getString("visitor_name"))).append("</div>");
        String phone = rs.getString("phone");
        if (phone != null) sb.append("<div class=\"cell-sub\">").append(Html.esc(phone)).append("</div>");
        String notes = rs.getString("notes");
        if (notes != null) sb.append("<div class=\"cell-sub note\">").append(Html.esc(notes)).append("</div>");
        sb.append("</td>");

        cell(sb, "strong", rs.getString("block"));
        cell(sb, "strong", rs.getString("room"));
        cell(sb, "hide-sm", rs.getString("resident_name"));
        sb.append("<td>").append(purposePill(rs.getString("purpose"))).append("</td>");
        cell(sb, "hide-sm num", String.valueOf(rs.getInt("people_count")));
        cell(sb, "hide-sm nowrap", rs.getString("vehicle_no"));
        sb.append("<td class=\"nowrap\">").append(statusBadge(out, in)).append("</td>");
        cell(sb, "hide-sm", rs.getString("added_by"));

        String hidden = "<input type=\"hidden\" name=\"id\" value=\"" + id + "\">"
                + "<input type=\"hidden\" name=\"back\" value=\"" + Html.esc(back) + "\">";
        sb.append("<td><div class=\"row-actions\">");
        if (out == null) {
            sb.append("<form method=\"post\" action=\"/admin/visitors/exit\">").append(hidden)
              .append("<button class=\"btn btn-sm\" type=\"submit\">Mark exit</button></form>");
        }
        sb.append("<form method=\"post\" action=\"/admin/visitors/delete\"")
          .append(" onsubmit=\"return confirm('Delete this visitor entry permanently?')\">").append(hidden)
          .append("<button class=\"btn btn-sm btn-danger-ghost\" type=\"submit\" title=\"Delete entry\">Delete</button>")
          .append("</form></div></td></tr>");
        return sb.toString();
    }

    private static void cell(StringBuilder sb, String cls, String text) {
        sb.append("<td").append(cls.isEmpty() ? "" : " class=\"" + cls + "\"").append(">");
        sb.append(text == null || text.isEmpty() ? "<span class=\"muted\">&ndash;</span>" : Html.esc(text));
        sb.append("</td>");
    }

    private static String purposePill(String purpose) {
        String key = purpose == null ? "other" : purpose.toLowerCase(Locale.ROOT).replaceAll("[^a-z]+", "-");
        return "<span class=\"pill pill-" + Html.esc(key) + "\">" + Html.esc(purpose) + "</span>";
    }

    private static String statusBadge(Timestamp out, LocalDateTime in) {
        if (out == null) {
            return "<span class=\"badge badge-in\">Inside</span>";
        }
        LocalDateTime o = out.toLocalDateTime();
        String text = o.toLocalDate().equals(in.toLocalDate()) ? o.format(TIME) : o.format(DATE) + ", " + o.format(TIME);
        return "<span class=\"badge badge-out\">" + text + "</span>";
    }

    /** Blocks already used in the visitor log, plus the ones from SOCIETY_BLOCKS. */
    private static TreeSet<String> knownBlocks(Connection c) throws SQLException {
        TreeSet<String> blocks = new TreeSet<>();
        for (String b : Config.get("SOCIETY_BLOCKS", "").split(",")) {
            if (!b.trim().isEmpty()) blocks.add(b.trim().toUpperCase(Locale.ROOT));
        }
        try (PreparedStatement ps = c.prepareStatement("SELECT DISTINCT block FROM visitors");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) blocks.add(rs.getString(1));
        }
        return blocks;
    }

    // ---------- CSV export ----------

    static void csv(Req r) throws Exception {
        Filter f = Filter.from(r);
        StringBuilder sb = new StringBuilder("﻿"); // lets Excel detect UTF-8
        sb.append("Date,Time in,Visitor,Phone,Block,Room,Resident,Purpose,People,Vehicle,Exit time,Notes,Added by\r\n");
        DateTimeFormatter iso = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        try (Connection c = Db.connect();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM visitors" + f.where + f.orderBy())) {
            Db.bind(ps, f.params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    LocalDateTime in = rs.getTimestamp("entry_time").toLocalDateTime();
                    Timestamp out = rs.getTimestamp("exit_time");
                    String[] values = {
                        in.toLocalDate().toString(), in.format(DateTimeFormatter.ofPattern("HH:mm")),
                        rs.getString("visitor_name"), rs.getString("phone"), rs.getString("block"),
                        rs.getString("room"), rs.getString("resident_name"), rs.getString("purpose"),
                        String.valueOf(rs.getInt("people_count")), rs.getString("vehicle_no"),
                        out == null ? "" : out.toLocalDateTime().format(iso), rs.getString("notes"),
                        rs.getString("added_by")
                    };
                    for (int i = 0; i < values.length; i++) {
                        if (i > 0) sb.append(',');
                        sb.append(csvCell(values[i]));
                    }
                    sb.append("\r\n");
                }
            }
        }
        r.ex.getResponseHeaders().set("Content-Disposition",
                "attachment; filename=\"visitors-" + LocalDate.now() + ".csv\"");
        Http.send(r.ex, 200, "text/csv; charset=utf-8", sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static String csvCell(String s) {
        if (s == null) return "";
        boolean looksLikeNumber = s.matches("[+\\-]?[0-9 ()\\-]*");
        if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0 && !looksLikeNumber) {
            s = "'" + s; // stops spreadsheet apps from treating the text as a formula
        }
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    // ---------- add / exit / delete ----------

    static void newForm(Req r) throws Exception {
        Map<String, String> values = new HashMap<>();
        values.put("people_count", "1");
        values.put("purpose", "Guest");
        values.put("entry_time", LocalDateTime.now().format(INPUT));
        renderForm(r, values, null);
    }

    private static void renderForm(Req r, Map<String, String> values, String error) throws Exception {
        Map<String, String> v = new HashMap<>();
        for (String k : FORM_FIELDS) {
            v.put(k, Html.esc(values.get(k)));
        }
        StringBuilder purposes = new StringBuilder();
        for (String p : PURPOSES) {
            purposes.append(Html.option(p, p, values.get("purpose") == null ? "" : values.get("purpose")));
        }
        StringBuilder blockList = new StringBuilder();
        try (Connection c = Db.connect()) {
            for (String b : knownBlocks(c)) {
                blockList.append("<option value=\"").append(Html.esc(b)).append("\"></option>");
            }
        }
        v.put("purposeOptions", purposes.toString());
        v.put("blockList", blockList.toString());
        v.put("error", Html.alert("error", error));
        r.page(error == null ? 200 : 400, "New visitor entry", "visitor_form.html", v, "new");
    }

    static void create(Req r) throws Exception {
        Map<String, String> values = new HashMap<>();
        for (String k : FORM_FIELDS) {
            values.put(k, r.f(k));
        }
        String name = values.get("visitor_name");
        String phone = values.get("phone");
        String block = values.get("block").toUpperCase(Locale.ROOT);
        String room = values.get("room").toUpperCase(Locale.ROOT);
        String resident = values.get("resident_name");
        String purpose = values.get("purpose");
        String vehicle = values.get("vehicle_no").toUpperCase(Locale.ROOT);
        String notes = values.get("notes");
        int people = 1;
        LocalDateTime entry = LocalDateTime.now();
        String error = null;

        if (name.isEmpty() || name.length() > 100) error = "Visitor name is required (max 100 characters).";
        else if (block.isEmpty() || block.length() > 10) error = "Block is required (max 10 characters).";
        else if (room.isEmpty() || room.length() > 10) error = "Room / flat number is required (max 10 characters).";
        else if (!phone.matches("[0-9+()\\- ]{0,20}")) error = "Phone can only contain digits, spaces, +, - and brackets.";
        else if (!Arrays.asList(PURPOSES).contains(purpose)) error = "Please choose a purpose.";
        else if (resident.length() > 100) error = "Resident name is too long (max 100 characters).";
        else if (vehicle.length() > 20) error = "Vehicle number is too long (max 20 characters).";
        else if (notes.length() > 255) error = "Notes are too long (max 255 characters).";

        if (error == null && !values.get("people_count").isEmpty()) {
            try {
                people = Integer.parseInt(values.get("people_count"));
                if (people < 1 || people > 50) error = "Number of people must be between 1 and 50.";
            } catch (NumberFormatException e) {
                error = "Number of people must be a whole number.";
            }
        }
        if (error == null && !values.get("entry_time").isEmpty()) {
            try {
                entry = LocalDateTime.parse(values.get("entry_time"));
            } catch (DateTimeParseException e) {
                error = "Entry time is not valid.";
            }
        }
        if (error != null) {
            renderForm(r, values, error);
            return;
        }
        Db.update("INSERT INTO visitors (visitor_name, phone, purpose, block, room, resident_name, vehicle_no, "
                        + "people_count, notes, entry_time, added_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                name, Db.nz(phone), purpose, block, room, Db.nz(resident), Db.nz(vehicle),
                people, Db.nz(notes), Timestamp.valueOf(entry), r.user);
        r.redirect("/admin/visitors?msg=added");
    }

    static void markExit(Req r) throws Exception {
        int id = parseId(r.f("id"));
        if (id > 0) {
            Db.update("UPDATE visitors SET exit_time = ? WHERE id = ? AND exit_time IS NULL",
                    Timestamp.valueOf(LocalDateTime.now()), id);
        }
        r.redirect(withMessage(Http.safeAdminPath(r.f("back"), "/admin/visitors"), "exit"));
    }

    static void delete(Req r) throws Exception {
        int id = parseId(r.f("id"));
        if (id > 0) {
            Db.update("DELETE FROM visitors WHERE id = ?", id);
        }
        r.redirect(withMessage(Http.safeAdminPath(r.f("back"), "/admin/visitors"), "deleted"));
    }

    private static String withMessage(String url, String msg) {
        return url + (url.contains("?") ? "&" : "?") + "msg=" + msg;
    }
}
