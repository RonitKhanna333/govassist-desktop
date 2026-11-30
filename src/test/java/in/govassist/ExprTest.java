package in.govassist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import in.govassist.engine.Expr;
import in.govassist.engine.ExprException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ExprTest {
    private static Object eval(String expr, Map<String, Object> profile) {
        return Expr.evaluate(expr, profile).value();
    }

    @Test void comparesNumbersAndBooleans() {
        Map<String, Object> p = Map.of("age", 30.0, "has_account", true);
        assertEquals(true, eval("profile.age >= 18 and profile.age <= 40", p));
        assertEquals(false, eval("profile.age > 40", p));
        assertEquals(true, eval("profile.has_account == true", p));
    }

    @Test void missingInformationIsUnknownNeverFalse() {
        Expr.Result r = Expr.evaluate("profile.age >= 18", Map.of());
        assertSame(Expr.UNKNOWN, r.value());
        assertEquals(List.of("age"), r.missing());
    }

    @Test void oneDefiniteFalseSettlesAnAnd() {
        Map<String, Object> p = Map.of("a", false);
        assertEquals(false, eval("profile.a == true and profile.b == true", p));
        assertSame(Expr.UNKNOWN, eval("profile.b == true and profile.a == false", p));
        assertEquals(true, eval("profile.a == false or profile.b == true", p));
    }

    @Test void everyUnansweredAttributeIsReported() {
        assertEquals(List.of("x", "y"), Expr.evaluate("profile.x == 1 and profile.y == 2", Map.of()).missing());
    }

    @Test void notOrInAndParentheses() {
        Map<String, Object> p = Map.of("c", "sc", "age", 70.0);
        assertEquals(true, eval("profile.c in [\"sc\", \"st\"]", p));
        assertEquals(true, eval("profile.c not in [\"obc\"]", p));
        assertEquals(false, eval("not (profile.age > 60)", p));
        assertSame(Expr.UNKNOWN, eval("not profile.nothing == 1", p));
    }

    @Test void aValueOfTheWrongShapeIsUnknown() {
        assertSame(Expr.UNKNOWN, eval("profile.age > 18", Map.of("age", "thirty")));
    }

    @Test void onlyProfileAttributesAndLiteralsParse() {
        for (String bad : List.of("__import__('os')", "age > 1", "profile.age +", "profile.a.b == 1", "", "1 ? 2")) {
            assertThrows(ExprException.class, () -> Expr.parse(bad), bad);
        }
    }
}
