package in.govassist.model;

import java.util.List;

/** grounded is false when the rules did not cover the question; then citations is empty. */
public record ChatReply(String answer, List<Clause> citations, boolean grounded) {}
