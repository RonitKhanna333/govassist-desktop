package in.govassist.model;

/** A person. A family member is a profile whose ownerId is another profile. */
public record Profile(long id, String name, String relation, Long ownerId) {
    @Override public String toString() {
        return relation == null ? name : name + " (" + relation + ")";
    }
}
