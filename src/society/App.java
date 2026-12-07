package society;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.SQLException;
import java.util.concurrent.Executors;

/**
 * Starts the Society Portal web server.
 *
 *   java society.App                                  run the website
 *   java society.App create-admin <username> <password>   add or reset a staff login
 *
 * Run it from the project folder (the one that has .env, web/ and database/).
 */
public final class App {

    public static void main(String[] args) throws Exception {
        Path home = Paths.get("").toAbsolutePath();
        Config.load(home.resolve(".env"));
        Html.init(home.resolve("web"), Config.get("SOCIETY_NAME", "Society Portal"));

        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            fail("MySQL Connector/J is missing. Put the mysql-connector-j .jar file in the lib folder (see README).");
        }

        try {
            Db.init(Config.require("DB_URL"), Config.get("DB_USER", "root"), Config.get("DB_PASSWORD", ""));
            Auth.init(Config.require("SESSION_SECRET"), Boolean.parseBoolean(Config.get("COOKIE_SECURE", "false")));
        } catch (IllegalStateException e) {
            fail(e.getMessage());
        }

        try {
            Db.applySchema(home.resolve("database").resolve("schema.sql"));
        } catch (SQLException e) {
            fail("Could not connect to MySQL: " + e.getMessage()
                    + "\nCheck DB_URL, DB_USER and DB_PASSWORD in .env and that MySQL is running.");
        }

        if (args.length > 0 && "create-admin".equals(args[0])) {
            createAdmin(args);
            return;
        }
        seedFirstAdmin();

        int port = Integer.parseInt(Config.get("PORT", "8080"));
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", new Router());
        server.setExecutor(Executors.newFixedThreadPool(16));
        server.start();
        System.out.println("Society portal is running:");
        System.out.println("  Public events page: http://localhost:" + port + "/");
        System.out.println("  Staff login:        http://localhost:" + port + "/login");
        System.out.println("Press Ctrl+C to stop.");
    }

    private static void createAdmin(String[] args) throws SQLException {
        if (args.length != 3) {
            fail("Usage: create-admin <username> <password>");
        }
        String username = args[1];
        String password = args[2];
        if (!username.matches("[A-Za-z0-9._-]{3,50}")) {
            fail("Username must be 3-50 characters: letters, digits, dot, dash or underscore.");
        }
        if (password.length() < 8) {
            fail("Password must be at least 8 characters.");
        }
        Db.saveAdmin(username, Auth.hashPassword(password));
        System.out.println("Staff login '" + username + "' saved.");
    }

    private static void seedFirstAdmin() throws SQLException {
        if (Db.countAdmins() > 0) {
            return;
        }
        String username = Config.get("ADMIN_USERNAME", null);
        String password = Config.get("ADMIN_PASSWORD", null);
        if (username == null || password == null) {
            System.out.println("WARNING: no staff logins exist yet. Set ADMIN_USERNAME and ADMIN_PASSWORD in .env,"
                    + " or run: create-admin <username> <password>");
            return;
        }
        if (password.length() < 8) {
            fail("ADMIN_PASSWORD must be at least 8 characters.");
        }
        Db.saveAdmin(username, Auth.hashPassword(password));
        System.out.println("Created the first staff login '" + username + "' from ADMIN_USERNAME / ADMIN_PASSWORD.");
    }

    private static void fail(String message) {
        System.err.println("ERROR: " + message);
        System.exit(1);
    }
}
