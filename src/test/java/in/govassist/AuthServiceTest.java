package in.govassist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import in.govassist.dao.ConnectionFactory;
import in.govassist.dao.Db;
import in.govassist.dao.JdbcUserDao;
import in.govassist.model.User;
import in.govassist.service.AuthService;
import java.sql.DriverManager;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuthServiceTest {
    private AuthService auth;
    private JdbcUserDao users;

    @BeforeEach void setUp() {
        String url = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        ConnectionFactory cf = () -> DriverManager.getConnection(url);
        Db.initSchema(cf);
        users = new JdbcUserDao(cf);
        auth = new AuthService(users);
    }

    @Test void registerThenSignInWithAnyCaseEmail() {
        User u = auth.register("  Asha  ", "  Asha@Example.com ", "correct horse battery");
        assertEquals("Asha", u.name());
        assertEquals("asha@example.com", u.email());
        assertEquals(u, auth.login("ASHA@example.com", "correct horse battery"));
    }

    @Test void thePasswordIsStoredOnlyAsASaltedHash() {
        auth.register("Asha", "asha@example.com", "correct horse battery");
        auth.register("Ravi", "ravi@example.com", "correct horse battery");
        String a = users.findByEmail("asha@example.com").orElseThrow().passwordHash();
        String r = users.findByEmail("ravi@example.com").orElseThrow().passwordHash();
        assertTrue(a.startsWith("pbkdf2$210000$"));
        assertFalse(a.contains("correct horse"));
        assertFalse(a.equals(r), "same password, different salt");
    }

    @Test void wrongPasswordAndUnknownEmailGiveTheSameMessage() {
        auth.register("Asha", "asha@example.com", "correct horse battery");
        String wrong = assertThrows(IllegalArgumentException.class,
                () -> auth.login("asha@example.com", "wrong password!")).getMessage();
        String unknown = assertThrows(IllegalArgumentException.class,
                () -> auth.login("nobody@example.com", "correct horse battery")).getMessage();
        assertEquals(wrong, unknown);
    }

    @Test void rejectsBadSignUps() {
        auth.register("Asha", "asha@example.com", "correct horse battery");
        assertThrows(IllegalArgumentException.class, () -> auth.register("Asha 2", "ASHA@example.com", "another long password"));
        assertThrows(IllegalArgumentException.class, () -> auth.register("Ravi", "not-an-email", "correct horse battery"));
        assertThrows(IllegalArgumentException.class, () -> auth.register("Ravi", "ravi@example.com", "short"));
        assertThrows(IllegalArgumentException.class, () -> auth.register(" ", "ravi@example.com", "correct horse battery"));
    }
}
