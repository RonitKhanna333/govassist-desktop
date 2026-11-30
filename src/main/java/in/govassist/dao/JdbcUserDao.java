package in.govassist.dao;

import in.govassist.model.User;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

public final class JdbcUserDao implements UserDao {
    private final ConnectionFactory connections;

    public JdbcUserDao(ConnectionFactory connections) { this.connections = connections; }

    @Override public Optional<User> create(String name, String email, String passwordHash) {
        if (findByEmail(email).isPresent()) return Optional.empty();
        String sql = "INSERT INTO govassist_desktop.app_user (name, email, password_hash) VALUES (?, ?, ?)";
        try (Connection c = connections.open(); PreparedStatement st = c.prepareStatement(sql, new String[] {"id"})) {
            st.setString(1, name);
            st.setString(2, email);
            st.setString(3, passwordHash);
            st.executeUpdate();
            try (ResultSet keys = st.getGeneratedKeys()) {
                keys.next();
                return Optional.of(new User(keys.getLong(1), name, email));
            }
        } catch (SQLException e) {
            // Two sign-ups racing for one email: the UNIQUE constraint decides.
            if ("23505".equals(e.getSQLState())) return Optional.empty();
            throw new DataAccessException("Could not create the account", e);
        }
    }

    @Override public Optional<Stored> findByEmail(String email) {
        String sql = "SELECT id, name, email, password_hash FROM govassist_desktop.app_user WHERE email = ?";
        try (Connection c = connections.open(); PreparedStatement st = c.prepareStatement(sql)) {
            st.setString(1, email);
            try (ResultSet rs = st.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                return Optional.of(new Stored(new User(rs.getLong(1), rs.getString(2), rs.getString(3)), rs.getString(4)));
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not look up the account", e);
        }
    }
}
