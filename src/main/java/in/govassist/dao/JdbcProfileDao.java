package in.govassist.dao;

import in.govassist.model.Profile;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Postgres via plain JDBC; every statement is parameterised. */
public final class JdbcProfileDao implements ProfileDao {
    private final ConnectionFactory connections;

    public JdbcProfileDao(ConnectionFactory connections) { this.connections = connections; }

    @Override public Profile create(long userId, String name, String relation, Long ownerId) {
        String sql = "INSERT INTO govassist_desktop.profile (user_id, name, relation, owner_id) VALUES (?, ?, ?, ?)";
        try (Connection c = connections.open();
             PreparedStatement st = c.prepareStatement(sql, new String[] {"id"})) {
            st.setLong(1, userId);
            st.setString(2, name);
            st.setString(3, relation);
            if (ownerId == null) st.setNull(4, Types.BIGINT); else st.setLong(4, ownerId);
            st.executeUpdate();
            try (ResultSet keys = st.getGeneratedKeys()) {
                keys.next();
                return new Profile(keys.getLong(1), name, relation, ownerId);
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not save the profile", e);
        }
    }

    @Override public Optional<Profile> findById(long userId, long id) {
        String sql = "SELECT id, name, relation, owner_id FROM govassist_desktop.profile WHERE id = ? AND user_id = ?";
        try (Connection c = connections.open(); PreparedStatement st = c.prepareStatement(sql)) {
            st.setLong(1, id);
            st.setLong(2, userId);
            try (ResultSet rs = st.executeQuery()) {
                return rs.next() ? Optional.of(read(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not load the profile", e);
        }
    }

    @Override public List<Profile> findAll(long userId) {
        String sql = "SELECT id, name, relation, owner_id FROM govassist_desktop.profile WHERE user_id = ? "
                + "ORDER BY COALESCE(owner_id, id), CASE WHEN owner_id IS NULL THEN 0 ELSE 1 END, id";
        try (Connection c = connections.open(); PreparedStatement st = c.prepareStatement(sql)) {
            st.setLong(1, userId);
            List<Profile> out = new ArrayList<>();
            try (ResultSet rs = st.executeQuery()) {
                while (rs.next()) out.add(read(rs));
            }
            return out;
        } catch (SQLException e) {
            throw new DataAccessException("Could not list profiles", e);
        }
    }

    @Override public void delete(long userId, long id) {
        try (Connection c = connections.open();
             PreparedStatement st = c.prepareStatement("DELETE FROM govassist_desktop.profile WHERE id = ? AND user_id = ?")) {
            st.setLong(1, id);
            st.setLong(2, userId);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("Could not delete the profile", e);
        }
    }

    @Override public Map<String, Object> loadAnswers(long profileId) {
        String sql = "SELECT attribute, value_type, answer_value FROM govassist_desktop.profile_answer WHERE profile_id = ?";
        try (Connection c = connections.open(); PreparedStatement st = c.prepareStatement(sql)) {
            st.setLong(1, profileId);
            Map<String, Object> out = new LinkedHashMap<>();
            try (ResultSet rs = st.executeQuery()) {
                while (rs.next()) out.put(rs.getString(1), decode(rs.getString(2), rs.getString(3)));
            }
            return out;
        } catch (SQLException e) {
            throw new DataAccessException("Could not load the answers", e);
        }
    }

    /** One transaction: a failed save never leaves half the old answers and half the new. */
    @Override public void replaceAnswers(long profileId, Map<String, Object> answers) {
        try (Connection c = connections.open()) {
            c.setAutoCommit(false);
            try (PreparedStatement del = c.prepareStatement("DELETE FROM govassist_desktop.profile_answer WHERE profile_id = ?");
                 PreparedStatement ins = c.prepareStatement("INSERT INTO govassist_desktop.profile_answer "
                         + "(profile_id, attribute, value_type, answer_value) VALUES (?, ?, ?, ?)")) {
                del.setLong(1, profileId);
                del.executeUpdate();
                for (Map.Entry<String, Object> e : answers.entrySet()) {
                    String[] encoded = encode(e.getValue());
                    ins.setLong(1, profileId);
                    ins.setString(2, e.getKey());
                    ins.setString(3, encoded[0]);
                    ins.setString(4, encoded[1]);
                    ins.addBatch();
                }
                ins.executeBatch();
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not save the answers", e);
        }
    }

    private static Profile read(ResultSet rs) throws SQLException {
        long owner = rs.getLong(4);
        return new Profile(rs.getLong(1), rs.getString(2), rs.getString(3), rs.wasNull() ? null : owner);
    }

    private static String[] encode(Object value) {
        if (value instanceof Boolean b) return new String[] {"BOOL", b.toString()};
        if (value instanceof Number n) {
            return new String[] {"NUMBER", BigDecimal.valueOf(n.doubleValue()).stripTrailingZeros().toPlainString()};
        }
        if (value instanceof String s) return new String[] {"TEXT", s};
        throw new IllegalArgumentException("Unsupported answer type: " + value);
    }

    private static Object decode(String type, String value) {
        return switch (type) {
            case "BOOL" -> Boolean.valueOf(value);
            case "NUMBER" -> Double.valueOf(value);
            default -> value;
        };
    }
}
