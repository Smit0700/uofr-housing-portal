package society;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Password hashing (PBKDF2) and login cookies.
 * The cookie holds "username|expiry" plus an HMAC signature made with SESSION_SECRET,
 * so nobody can fake or change it without knowing the secret.
 */
final class Auth {
    static final String COOKIE_NAME = "sid";
    static final int SESSION_SECONDS = 8 * 60 * 60; // 8 hours
    private static final int ITERATIONS = 120_000;
    private static final SecureRandom RANDOM = new SecureRandom();

    private static byte[] secret;
    private static boolean secureCookie;
    private static String dummyHash;

    private Auth() {}

    static void init(String sessionSecret, boolean cookieSecure) {
        if (sessionSecret.length() < 32) {
            throw new IllegalStateException("SESSION_SECRET must be at least 32 characters long.");
        }
        secret = sessionSecret.getBytes(StandardCharsets.UTF_8);
        secureCookie = cookieSecure;
        dummyHash = hashPassword("not-a-real-password");
    }

    // ---------- passwords ----------

    static String hashPassword(String password) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        byte[] hash = pbkdf2(password.toCharArray(), salt, ITERATIONS);
        Base64.Encoder b64 = Base64.getEncoder();
        return "pbkdf2$" + ITERATIONS + "$" + b64.encodeToString(salt) + "$" + b64.encodeToString(hash);
    }

    /** Checks a password. Pass null as stored when the user does not exist; it still takes the same time. */
    static boolean verifyPassword(String password, String stored) {
        boolean userExists = stored != null;
        String[] parts = (userExists ? stored : dummyHash).split("\\$");
        if (parts.length != 4 || !"pbkdf2".equals(parts[0])) {
            return false;
        }
        int iterations = Integer.parseInt(parts[1]);
        byte[] salt = Base64.getDecoder().decode(parts[2]);
        byte[] expected = Base64.getDecoder().decode(parts[3]);
        byte[] actual = pbkdf2(password.toCharArray(), salt, iterations);
        return MessageDigest.isEqual(expected, actual) && userExists;
    }

    private static byte[] pbkdf2(char[] password, byte[] salt, int iterations) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, 256);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---------- login cookie ----------

    static String loginCookie(String username) {
        long expires = System.currentTimeMillis() / 1000 + SESSION_SECONDS;
        Base64.Encoder b64 = Base64.getUrlEncoder().withoutPadding();
        String payload = b64.encodeToString((username + "|" + expires).getBytes(StandardCharsets.UTF_8));
        String token = payload + "." + b64.encodeToString(hmac(payload));
        return cookie(token, SESSION_SECONDS);
    }

    static String logoutCookie() {
        return cookie("", 0);
    }

    private static String cookie(String value, int maxAge) {
        return COOKIE_NAME + "=" + value + "; Path=/; HttpOnly; SameSite=Strict; Max-Age=" + maxAge
                + (secureCookie ? "; Secure" : "");
    }

    /** Returns the logged-in username, or null if the cookie is missing, changed or expired. */
    static String userFromCookies(List<String> cookieHeaders) {
        if (cookieHeaders == null) {
            return null;
        }
        for (String header : cookieHeaders) {
            for (String part : header.split(";")) {
                String p = part.trim();
                if (p.startsWith(COOKIE_NAME + "=")) {
                    return verifyToken(p.substring(COOKIE_NAME.length() + 1));
                }
            }
        }
        return null;
    }

    private static String verifyToken(String token) {
        int dot = token.indexOf('.');
        if (dot <= 0) {
            return null;
        }
        String payload = token.substring(0, dot);
        try {
            byte[] given = Base64.getUrlDecoder().decode(token.substring(dot + 1));
            if (!MessageDigest.isEqual(hmac(payload), given)) {
                return null;
            }
            String data = new String(Base64.getUrlDecoder().decode(payload), StandardCharsets.UTF_8);
            int bar = data.lastIndexOf('|');
            if (bar <= 0) {
                return null;
            }
            long expires = Long.parseLong(data.substring(bar + 1));
            if (expires < System.currentTimeMillis() / 1000) {
                return null;
            }
            return data.substring(0, bar);
        } catch (IllegalArgumentException e) { // bad base64 or number
            return null;
        }
    }

    private static byte[] hmac(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
