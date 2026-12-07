package society;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** Sends each URL to the right page handler. All /admin pages need a login. */
final class Router implements HttpHandler {

    @Override
    public void handle(HttpExchange ex) throws IOException {
        try {
            String path = ex.getRequestURI().getPath();
            if (path.startsWith("/static/")) {
                serveStatic(ex, path.substring("/static/".length()));
                return;
            }
            Map<String, String> form = Collections.emptyMap();
            if ("POST".equals(ex.getRequestMethod())) {
                if (!Http.sameOrigin(ex)) {
                    Http.plain(ex, 403, "Blocked: this form was sent from another website.");
                    return;
                }
                form = Http.parseParams(Http.readBody(ex));
            }
            String user = Auth.userFromCookies(ex.getRequestHeaders().get("Cookie"));
            Req r = new Req(ex, form, user);
            if (path.startsWith("/admin") && user == null) {
                r.redirect("/login");
                return;
            }
            dispatch(r);
        } catch (Exception e) {
            e.printStackTrace();
            try {
                Http.plain(ex, 500, "Something went wrong. Check the server console for details.");
            } catch (IOException ignored) {
                // response was already started
            }
        } finally {
            ex.close();
        }
    }

    private static void dispatch(Req r) throws Exception {
        switch (r.method + " " + r.path) {
            case "GET /":                         PublicPages.home(r); break;
            case "GET /login":                    PublicPages.loginForm(r); break;
            case "POST /login":                   PublicPages.login(r); break;
            case "POST /logout":                  PublicPages.logout(r); break;

            case "GET /admin":
            case "GET /admin/":                   VisitorPages.dashboard(r); break;
            case "GET /admin/visitors":           VisitorPages.list(r); break;
            case "GET /admin/visitors.csv":       VisitorPages.csv(r); break;
            case "GET /admin/visitors/new":       VisitorPages.newForm(r); break;
            case "POST /admin/visitors":          VisitorPages.create(r); break;
            case "POST /admin/visitors/exit":     VisitorPages.markExit(r); break;
            case "POST /admin/visitors/delete":   VisitorPages.delete(r); break;

            case "GET /admin/events":             EventPages.admin(r); break;
            case "POST /admin/events":            EventPages.create(r); break;
            case "POST /admin/events/delete":     EventPages.delete(r); break;

            default:
                Map<String, String> v = new HashMap<>();
                v.put("heading", "Page not found");
                v.put("message", "The page you asked for does not exist.");
                r.page(404, "Not found", "message.html", v, "");
        }
    }

    private static void serveStatic(HttpExchange ex, String name) throws IOException {
        Path file = Html.staticFile(name);
        if (file == null) {
            Http.plain(ex, 404, "Not found");
            return;
        }
        String type = "application/octet-stream";
        if (name.endsWith(".css")) type = "text/css; charset=utf-8";
        else if (name.endsWith(".svg")) type = "image/svg+xml";
        else if (name.endsWith(".png")) type = "image/png";
        else if (name.endsWith(".ico")) type = "image/x-icon";
        Http.send(ex, 200, type, Files.readAllBytes(file));
    }
}
