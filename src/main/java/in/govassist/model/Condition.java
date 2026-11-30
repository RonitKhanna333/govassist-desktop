package in.govassist.model;

import java.util.List;

/** A boolean rule over profile attributes, grounded in one clause. */
public record Condition(String id, String expr, String clauseId, String asks, List<String> reads) {}
