package in.govassist.dao;

import in.govassist.model.Profile;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Every lookup is scoped to one account: a user never sees another user's people. */
public interface ProfileDao {
    Profile create(long userId, String name, String relation, Long ownerId);

    Optional<Profile> findById(long userId, long id);

    /** Each household head followed by their family members. */
    List<Profile> findAll(long userId);

    /** Also removes the person's answers and any family members under them. */
    void delete(long userId, long id);

    /** Booleans, Doubles and Strings, as saved. Callers check ownership first. */
    Map<String, Object> loadAnswers(long profileId);

    void replaceAnswers(long profileId, Map<String, Object> answers);
}
