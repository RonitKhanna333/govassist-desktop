package in.govassist.service;

import in.govassist.dao.ProfileDao;
import in.govassist.dao.SchemeDao;
import in.govassist.model.AttributeSpec;
import in.govassist.model.Profile;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Profiles, the family tree and saved answers, with the validation the DAO does not do. */
public final class ProfileService {
    public static final List<String> RELATIONS = List.of("spouse", "parent", "child", "sibling", "other");

    private final ProfileDao profiles;
    private final Map<String, AttributeSpec> specs;
    private final long userId;

    /** Scoped to one signed-in account. */
    public ProfileService(ProfileDao profiles, SchemeDao schemes, long userId) {
        this.profiles = profiles;
        this.userId = userId;
        this.specs = schemes.attributes().stream()
                .collect(Collectors.toMap(AttributeSpec::name, Function.identity()));
    }

    public Profile create(String name) {
        return profiles.create(userId, cleanName(name), null, null);
    }

    /** Only a household head can own members: the family tree is one level deep. */
    public Profile addFamilyMember(long ownerId, String name, String relation) {
        Profile owner = profiles.findById(userId, ownerId)
                .orElseThrow(() -> new IllegalArgumentException("That profile no longer exists."));
        if (owner.ownerId() != null) {
            throw new IllegalArgumentException("Add family members to the household head, not to another member.");
        }
        if (!RELATIONS.contains(relation)) {
            throw new IllegalArgumentException("Relation must be one of " + RELATIONS + ".");
        }
        return profiles.create(userId, cleanName(name), relation, ownerId);
    }

    public List<Profile> list() { return profiles.findAll(userId); }

    public void delete(long id) { profiles.delete(userId, id); }

    public Map<String, Object> answers(long id) {
        owned(id);
        return profiles.loadAnswers(id);
    }

    public void saveAnswers(long id, Map<String, Object> answers) {
        Map<String, Object> checked = validate(answers);
        owned(id);
        profiles.replaceAnswers(id, checked);
    }

    private void owned(long id) {
        if (profiles.findById(userId, id).isEmpty()) throw new IllegalArgumentException("That profile no longer exists.");
    }

    /** The answers if every one is a well-formed reply to a known question; otherwise IllegalArgumentException. */
    public Map<String, Object> validate(Map<String, Object> answers) {
        Map<String, Object> checked = new LinkedHashMap<>();
        answers.forEach((name, value) -> checked.put(name, validate(name, value)));
        return checked;
    }

    private Object validate(String name, Object value) {
        AttributeSpec spec = specs.get(name);
        if (spec == null) throw new IllegalArgumentException("Unknown question: " + name);
        switch (spec.kind()) {
            case BOOLEAN:
                if (value instanceof Boolean) return value;
                break;
            case CHOICE:
                if (AttributeSpec.OTHER.equals(value) || spec.affirmativeIs().equals(value)) return value;
                break;
            case NUMBER:
                if (value instanceof Number n && Double.isFinite(n.doubleValue())) {
                    double d = n.doubleValue();
                    if (spec.min() != null && d < spec.min()) {
                        throw new IllegalArgumentException(spec.label() + " cannot be below " + spec.min() + ".");
                    }
                    if (spec.max() != null && d > spec.max()) {
                        throw new IllegalArgumentException(spec.label() + " cannot be above " + spec.max() + ".");
                    }
                    if (spec.integer() && d != Math.rint(d)) {
                        throw new IllegalArgumentException(spec.label() + " must be a whole number.");
                    }
                    return value;
                }
                break;
            default:
                break;
        }
        throw new IllegalArgumentException("Invalid answer for: " + spec.label());
    }

    private static String cleanName(String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) throw new IllegalArgumentException("Please enter a name.");
        if (trimmed.length() > 100) throw new IllegalArgumentException("The name is too long (100 letters at most).");
        return trimmed;
    }
}
