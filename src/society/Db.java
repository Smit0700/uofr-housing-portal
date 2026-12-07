package society;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.Arrays;
import java.util.List;

/** MySQL access through plain JDBC. Every query uses PreparedStatement parameters. */
final class Db {
    private static String url;
    private static String user;
    private static String password;

    private Db() {}

    static void init(String dbUrl, String dbUser, String dbPassword) {
        url = dbUrl;
        user = dbUser;
        password = dbPassword;
    }

    static Connection connect() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    /** Runs database/schema.sql. The statements use IF NOT EXISTS, so this is safe on every start. */
    static void applySchema(Path file) throws IOException, SQLException {
        String sql = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        StringBuilder clean = new StringBuilder();
        for (String line : sql.split("\\r?\\n")) {
            if (!line.trim().startsWith("--")) {
                clean.append(line).append('\n');
            }
        }
        try (Connection c = connect(); Statement st = c.createStatement()) {
            for (String statement : clean.toString().split(";")) {
                if (!statement.trim().isEmpty()) {
                    st.execute(statement);
                }
            }
        }
    }

    static void bind(PreparedStatement ps, List<Object> params) throws SQLException {
        for (int i = 0; i < params.size(); i++) {
            Object p = params.get(i);
            if (p == null) {
                ps.setNull(i + 1, Types.VARCHAR);
            } else {
                ps.setObject(i + 1, p);
            }
        }
    }

    static long scalar(Connection c, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, Arrays.asList(params));
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0;
            }
        }
    }

    static int update(String sql, Object... params) throws SQLException {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, Arrays.asList(params));
            return ps.executeUpdate();
        }
    }

    /** Empty text is stored as NULL. */
    static String nz(String s) {
        return (s == null || s.isEmpty()) ? null : s;
    }

    static long countAdmins() throws SQLException {
        try (Connection c = connect()) {
            return scalar(c, "SELECT COUNT(*) FROM admins");
        }
    }

    /** Creates the admin, or resets the password if the username already exists. */
    static void saveAdmin(String username, String passwordHash) throws SQLException {
        int changed = update("UPDATE admins SET password_hash = ? WHERE username = ?", passwordHash, username);
        if (changed == 0) {
            update("INSERT INTO admins (username, password_hash) VALUES (?, ?)", username, passwordHash);
        }
    }
}
