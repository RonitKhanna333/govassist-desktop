package in.govassist.engine;

import in.govassist.model.Clause;
import in.govassist.model.Condition;
import in.govassist.model.ConditionResult;
import in.govassist.model.EvalResult;
import in.govassist.model.Scheme;
import in.govassist.model.Verdict;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Evaluates one scheme's conditions against a profile. Pure code: the same
 * answers always give the same verdict. Port of Python's decide().
 */
public final class RuleEngine {
    private RuleEngine() {}

    public static EvalResult decide(Scheme scheme, Map<String, Object> profile) {
        boolean all = scheme.decision().equals("ALL");
        List<ConditionResult> results = new ArrayList<>();
        Object combined = all ? Boolean.TRUE : Boolean.FALSE;
        for (Condition condition : scheme.conditions()) {
            Expr.Result r = Expr.evaluate(condition.expr(), profile);
            results.add(new ConditionResult(condition, r.value(), r.missing()));
            combined = all ? Expr.and(combined, r.value()) : Expr.or(combined, r.value());
        }

        Verdict verdict = Boolean.TRUE.equals(combined) ? Verdict.ELIGIBLE
                : Boolean.FALSE.equals(combined) ? Verdict.NOT_ELIGIBLE : Verdict.INSUFFICIENT_INFO;

        // Cite only conditions that decided something: an unknown one told us nothing.
        List<Clause> citations = new ArrayList<>();
        List<Clause> failed = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (ConditionResult r : results) {
            for (String attribute : r.missing()) if (!missing.contains(attribute)) missing.add(attribute);
            Clause clause = scheme.clauses().get(r.condition().clauseId());
            if (r.unknown() || clause == null) continue;
            citations.add(clause);
            if (r.failed()) failed.add(clause);
        }
        return new EvalResult(scheme, verdict, results, citations, failed, missing);
    }
}
