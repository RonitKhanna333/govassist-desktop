package in.govassist.dao;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Connection settings come from the environment, never from the repo:
 * GOVASSIST_DB_URL (default: local MySQL, database "govassist", created if
 * missing), GOVASSIST_DB_USER (default "root"), GOVASSIST_DB_PASSWORD.
 */
public final class Db {
    private Db() {}

    public static ConnectionFactory fromEnvironment() {
        String url = env("GOVASSIST_DB_URL",
                "jdbc:mysql://localhost:3306/govassist?createDatabaseIfNotExist=true&characterEncoding=UTF-8");
        String user = env("GOVASSIST_DB_USER", "root");
        String password = env("GOVASSIST_DB_PASSWORD", "");
        return () -> DriverManager.getConnection(url, user, password);
    }

    /** Creates the tables if they are missing (schema.sql is all IF NOT EXISTS). */
    public static void initSchema(ConnectionFactory connections) {
        try (InputStream in = Db.class.getClassLoader().getResourceAsStream("schema.sql")) {
            String script = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            try (Connection c = connections.open(); Statement st = c.createStatement()) {
                for (String sql : script.split(";")) if (!sql.isBlank()) st.execute(sql);
            }
        } catch (IOException | SQLException e) {
            throw new DataAccessException("Could not reach the database: " + e.getMessage(), e);
        }
    }

    private static String env(String name, String fallback) {
        String v = System.getenv(name);
        return v == null || v.isBlank() ? fallback : v;
    }
}
