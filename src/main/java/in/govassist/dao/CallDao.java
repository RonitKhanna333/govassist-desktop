package in.govassist.dao;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.govassist.model.CallRecord;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Call records over JDBC. Transcript and answers are stored as JSON text. Callers check profile ownership. */
public final class CallDao {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String COLUMNS = "id, profile_id, phone, language, call_id, status, transcript, heard, saved, created_at";

    private final ConnectionFactory connections;

    public CallDao(ConnectionFactory connections) { this.connections = connections; }

    public long create(long profileId, String phone, String language) {
        String sql = "INSERT INTO govassist_desktop.call_record (profile_id, phone, language, status) VALUES (?, ?, ?, 'requested')";
        try (Connection c = connections.open(); PreparedStatement st = c.prepareStatement(sql, new String[] {"id"})) {
            st.setLong(1, profileId);
            st.setString(2, phone);
            st.setString(3, language);
            st.executeUpdate();
            try (ResultSet keys = st.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not save the call", e);
        }
    }

    public void setCallId(long id, String callId) {
        update("UPDATE govassist_desktop.call_record SET call_id = ? WHERE id = ?", callId, id);
    }

    public void complete(long id, String status, List<String[]> transcript, Map<String, String> heard, Map<String, Object> saved) {
        String sql = "UPDATE govassist_desktop.call_record SET status = ?, transcript = ?, heard = ?, saved = ?, "
                + "completed_at = CURRENT_TIMESTAMP WHERE id = ?";
        try (Connection c = connections.open(); PreparedStatement st = c.prepareStatement(sql)) {
            st.setString(1, status);
            st.setString(2, JSON.writeValueAsString(transcript));
            st.setString(3, JSON.writeValueAsString(heard));
            st.setString(4, JSON.writeValueAsString(saved));
            st.setLong(5, id);
            st.executeUpdate();
        } catch (SQLException | IOException e) {
            throw new DataAccessException("Could not save the call result", e);
        }
    }

    /** Newest first. */
    public List<CallRecord> findByProfile(long profileId) {
        String sql = "SELECT " + COLUMNS + " FROM govassist_desktop.call_record WHERE profile_id = ? ORDER BY id DESC";
        try (Connection c = connections.open(); PreparedStatement st = c.prepareStatement(sql)) {
            st.setLong(1, profileId);
            List<CallRecord> out = new ArrayList<>();
            try (ResultSet rs = st.executeQuery()) {
                while (rs.next()) out.add(read(rs));
            }
            return out;
        } catch (SQLException | IOException e) {
            throw new DataAccessException("Could not load the calls", e);
        }
    }

    private void update(String sql, String value, long id) {
        try (Connection c = connections.open(); PreparedStatement st = c.prepareStatement(sql)) {
            st.setString(1, value);
            st.setLong(2, id);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("Could not update the call", e);
        }
    }

    private static CallRecord read(ResultSet rs) throws SQLException, IOException {
        Timestamp created = rs.getTimestamp(10);
        return new CallRecord(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4), rs.getString(5),
                rs.getString(6),
                json(rs.getString(7), new TypeReference<List<String[]>>() { }, new ArrayList<>()),
                json(rs.getString(8), new TypeReference<LinkedHashMap<String, String>>() { }, new LinkedHashMap<>()),
                json(rs.getString(9), new TypeReference<LinkedHashMap<String, Object>>() { }, new LinkedHashMap<>()),
                created == null ? null : created.toLocalDateTime());
    }

    private static <T> T json(String text, TypeReference<? extends T> type, T empty) throws IOException {
        return text == null ? empty : JSON.readValue(text, type);
    }
}
