package in.govassist.dao;

import in.govassist.model.Profile;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface ProfileDao {
    Profile create(String name, String relation, Long ownerId);

    Optional<Profile> findById(long id);

    /** Each household head followed by their family members. */
    List<Profile> findAll();

    /** Also removes the person's answers and any family members under them. */
    void delete(long id);

    /** Booleans, Doubles and Strings, as saved. */
    Map<String, Object> loadAnswers(long profileId);

    void replaceAnswers(long profileId, Map<String, Object> answers);
}
