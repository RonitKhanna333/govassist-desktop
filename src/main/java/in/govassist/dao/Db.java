package in.govassist.dao;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Connection settings come from the environment, never from the repo:
 * GOVASSIST_DB_URL (a Supabase Postgres JDBC URL), GOVASSIST_DB_USER and
 * GOVASSIST_DB_PASSWORD. See README for the exact URL to copy from Supabase.
 * Without GOVASSIST_DB_URL the app uses a local database file instead.
 */
public final class Db {
    private Db() {}

    static final String LOCAL_URL = "jdbc:h2:file:~/.govassist/govassist;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE";

    public static ConnectionFactory fromEnvironment() {
        String url = System.getenv("GOVASSIST_DB_URL");
        if (url == null || url.isBlank()) {
            // Local mode: a database file in the user's home folder, so the app runs with no setup.
            url = LOCAL_URL;
            System.err.println("GovAssist: GOVASSIST_DB_URL not set, using the local database in ~/.govassist");
        }
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(url.trim());
        String user = System.getenv("GOVASSIST_DB_USER");
        String password = System.getenv("GOVASSIST_DB_PASSWORD");
        if (user != null && !user.isBlank()) config.setUsername(user.trim());
        if (password != null && !password.isEmpty()) config.setPassword(password);
        config.setMaximumPoolSize(3);
        config.setMinimumIdle(1);
        config.setConnectionTimeout(15_000);
        config.setPoolName("govassist");
        try {
            HikariDataSource pool = new HikariDataSource(config);
            Runtime.getRuntime().addShutdownHook(new Thread(pool::close));
            return pool::getConnection;
        } catch (RuntimeException e) {
            throw new DataAccessException("Could not reach the database: " + rootMessage(e), e);
        }
    }

    /** Creates the schema and tables if they are missing (schema.sql is all IF NOT EXISTS). */
    public static void initSchema(ConnectionFactory connections) {
        try (InputStream in = Db.class.getClassLoader().getResourceAsStream("schema.sql")) {
            String script = new String(in.readAllBytes(), StandardCharsets.UTF_8).replaceAll("(?m)^--.*$", "");
            try (Connection c = connections.open(); Statement st = c.createStatement()) {
                for (String sql : script.split(";")) if (!sql.isBlank()) st.execute(sql);
            }
        } catch (IOException | SQLException e) {
            throw new DataAccessException("Could not reach the database: " + rootMessage(e), e);
        }
    }

    private static String rootMessage(Throwable e) {
        while (e.getCause() != null) e = e.getCause();
        return e.getMessage();
    }
}
