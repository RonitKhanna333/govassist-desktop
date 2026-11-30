package in.govassist.model;

/** One committed rule of a scheme, with the verbatim official quote. */
public record Clause(String id, String type, String plain, String quote, Integer page, String sourceUrl) {}
