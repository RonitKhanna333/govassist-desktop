package in.govassist.model;

import java.util.List;
import java.util.Map;

/** decision is "ALL" or "ANY": how the conditions combine. */
public record Scheme(String slug, String name, String authority, String decision,
                     List<Condition> conditions, Map<String, Clause> clauses) {}
