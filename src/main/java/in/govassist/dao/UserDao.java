package in.govassist.dao;

import in.govassist.model.User;
import java.util.Optional;

public interface UserDao {
    /** A stored account with its password hash, for the auth service only. */
    record Stored(User user, String passwordHash) {}

    /** Empty if the email is already taken. */
    Optional<User> create(String name, String email, String passwordHash);

    Optional<Stored> findByEmail(String email);
}
