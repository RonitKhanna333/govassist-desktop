package in.govassist.model;

import in.govassist.engine.Expr;
import java.util.List;

/** value is Boolean.TRUE, Boolean.FALSE or {@link Expr#UNKNOWN}. */
public record ConditionResult(Condition condition, Object value, List<String> missing) {
    public boolean satisfied() { return Boolean.TRUE.equals(value); }
    public boolean failed() { return Boolean.FALSE.equals(value); }
    public boolean unknown() { return value == Expr.UNKNOWN; }
}
