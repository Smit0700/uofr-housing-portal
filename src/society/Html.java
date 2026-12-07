package society;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tiny HTML template helper. Templates live in web/templates and use {{name}} placeholders.
 * Values are inserted as-is, so always pass user text through esc() first.
 */
final class Html {
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{([A-Za-z0-9_]+)\\}\\}");
    private static final Pattern SAFE_FILE = Pattern.compile("[A-Za-z0-9_-][A-Za-z0-9._-]*");

    static String society = "Society Portal";
    private static Path templateDir;
    private static Path staticDir;

    private Html() {}

    static void init(Path webDir, String societyName) {
        templateDir = webDir.resolve("templates");
        staticDir = webDir.resolve("static");
        society = societyName;
    }

    /** Escapes text so it is shown as text, never run as HTML. */
    static String esc(Object value) {
        if (value == null) {
            return "";
        }
        String s = value.toString();
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '&': sb.append("&amp;"); break;
                case '<': sb.append("&lt;"); break;
                case '>': sb.append("&gt;"); break;
                case '"': sb.append("&quot;"); break;
                case '\'': sb.append("&#39;"); break;
                default: sb.append(ch);
            }
        }
        return sb.toString();
    }

    /** Reads a template and fills placeholders in one pass (inserted values are not scanned again). */
    static String render(String templateName, Map<String, String> vars) throws IOException {
        String template = new String(Files.readAllBytes(templateDir.resolve(templateName)), StandardCharsets.UTF_8);
        Matcher m = PLACEHOLDER.matcher(template);
        StringBuffer out = new StringBuffer(template.length() + 1024);
        while (m.find()) {
            String v = vars.get(m.group(1));
            m.appendReplacement(out, Matcher.quoteReplacement(v == null ? "" : v));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** Returns the static file path, or null if the name is not a plain file name. */
    static Path staticFile(String name) {
        if (!SAFE_FILE.matcher(name).matches()) {
            return null;
        }
        Path p = staticDir.resolve(name);
        return Files.isRegularFile(p) ? p : null;
    }

    static String option(String value, String label, String selected) {
        return "<option value=\"" + esc(value) + "\"" + (value.equals(selected) ? " selected" : "") + ">"
                + esc(label) + "</option>";
    }

    static String alert(String kind, String message) {
        return message == null ? "" : "<div class=\"alert alert-" + kind + "\">" + esc(message) + "</div>";
    }
}
