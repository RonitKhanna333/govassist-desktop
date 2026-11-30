package in.govassist.model;

/** A signed-in account. The password hash never leaves the DAO and service. */
public record User(long id, String name, String email) {}
