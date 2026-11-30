package in.govassist.model;

import java.util.List;

/** citations repeat a clause once per condition that used it; callers dedupe for display. */
public record EvalResult(Scheme scheme, Verdict verdict, List<ConditionResult> results,
                         List<Clause> citations, List<Clause> failedCitations,
                         List<String> missingAttributes) {
    public long met() { return results.stream().filter(ConditionResult::satisfied).count(); }
    public long failed() { return results.stream().filter(ConditionResult::failed).count(); }
    public long unknown() { return results.stream().filter(ConditionResult::unknown).count(); }
}
