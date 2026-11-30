package in.govassist.service;

import in.govassist.dao.UserDao;
import in.govassist.model.User;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.util.Base64;
import java.util.Locale;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Sign-up and sign-in. Passwords are stored as salted PBKDF2-HMAC-SHA256
 * (210,000 iterations, the OWASP figure for this algorithm), in the form
 * {@code pbkdf2$<iterations>$<salt>$<hash>} so the cost can be raised later.
 */
public final class AuthService {
    public static final int MIN_PASSWORD = 10;
    private static final int ITERATIONS = 210_000;
    private static final SecureRandom RANDOM = new SecureRandom();
    /** Checked when the email is unknown, so a wrong email takes as long as a wrong password. */
    private static final String DUMMY_HASH = hash("not-a-real-password", new byte[16], ITERATIONS);

    private final UserDao users;

    public AuthService(UserDao users) { this.users = users; }

    public User register(String name, String email, String password) {
        String cleanName = name == null ? "" : name.trim();
        if (cleanName.isEmpty()) throw new IllegalArgumentException("Please enter your name.");
        if (cleanName.length() > 100) throw new IllegalArgumentException("The name is too long (100 letters at most).");
        String cleanEmail = email(email);
        if (password == null || password.length() < MIN_PASSWORD) {
            throw new IllegalArgumentException("Use a password of at least " + MIN_PASSWORD + " characters.");
        }
        if (password.length() > 200) throw new IllegalArgumentException("That password is too long.");
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return users.create(cleanName, cleanEmail, hash(password, salt, ITERATIONS))
                .orElseThrow(() -> new IllegalArgumentException("An account with this email already exists. Sign in instead."));
    }

    /** The same message for a wrong email and a wrong password: which one was wrong is not revealed. */
    public User login(String email, String password) {
        String cleanEmail = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        var stored = users.findByEmail(cleanEmail);
        boolean ok = matches(password == null ? "" : password, stored.map(UserDao.Stored::passwordHash).orElse(DUMMY_HASH));
        if (!ok || stored.isEmpty()) throw new IllegalArgumentException("Email or password is incorrect.");
        return stored.get().user();
    }

    static boolean matches(String password, String stored) {
        String[] parts = stored.split("\\$");
        if (parts.length != 4 || !parts[0].equals("pbkdf2")) return false;
        byte[] salt = Base64.getDecoder().decode(parts[2]);
        String candidate = hash(password, salt, Integer.parseInt(parts[1]));
        return MessageDigest.isEqual(candidate.getBytes(), stored.getBytes());
    }

    private static String hash(String password, byte[] salt, int iterations) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, iterations, 256);
            byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            spec.clearPassword();
            Base64.Encoder b64 = Base64.getEncoder();
            return "pbkdf2$" + iterations + "$" + b64.encodeToString(salt) + "$" + b64.encodeToString(key);
        } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
            throw new IllegalStateException("PBKDF2 is not available in this Java runtime", e);
        }
    }

    private static String email(String email) {
        String e = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (!e.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+") || e.length() > 254) {
            throw new IllegalArgumentException("Please enter a valid email address.");
        }
        return e;
    }
}
