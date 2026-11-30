package in.govassist.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The restricted rule language: {@code profile.<attr>}, comparisons
 * ({@code == != < <= > >= in not in}), {@code and / or / not}, literals and
 * parentheses. Nothing else parses, so a rule file cannot execute anything.
 *
 * <p>Missing information is {@link #UNKNOWN}, never false, and evaluation is
 * three-valued (Kleene): {@code A and B} is false when either side is
 * definitely false even if the other is unknown. That is what makes
 * INSUFFICIENT_INFO possible. Mirrors the Python engine's grammar.py.
 */
public final class Expr {
    /** "We have not been told this yet". */
    public static final Object UNKNOWN = new Object() {
        @Override public String toString() { return "UNKNOWN"; }
    };

    public record Result(Object value, List<String> missing) {}

    private interface Node { Object eval(Map<String, Object> profile, List<String> missing); }

    private final Node root;

    private Expr(Node root) { this.root = root; }

    public static Expr parse(String text) {
        if (text == null || text.isBlank()) throw new ExprException("expression is empty");
        return new Parser(tokenize(text)).parseAll();
    }

    public Result evaluate(Map<String, Object> profile) {
        List<String> missing = new ArrayList<>();
        return new Result(root.eval(profile, missing), missing);
    }

    public static Result evaluate(String text, Map<String, Object> profile) {
        return parse(text).evaluate(profile);
    }

    // -- three-valued logic ---------------------------------------------------

    public static Object and(Object a, Object b) {
        if (Boolean.FALSE.equals(a) || Boolean.FALSE.equals(b)) return Boolean.FALSE;
        if (a == UNKNOWN || b == UNKNOWN) return UNKNOWN;
        return Boolean.TRUE;
    }

    public static Object or(Object a, Object b) {
        if (Boolean.TRUE.equals(a) || Boolean.TRUE.equals(b)) return Boolean.TRUE;
        if (a == UNKNOWN || b == UNKNOWN) return UNKNOWN;
        return Boolean.FALSE;
    }

    private static Object not(Object a) {
        return a == UNKNOWN ? UNKNOWN : (Object) !Boolean.TRUE.equals(a);
    }

    // -- comparison -----------------------------------------------------------

    private static boolean equal(Object a, Object b) {
        if (a instanceof Number x && b instanceof Number y) return x.doubleValue() == y.doubleValue();
        return Objects.equals(a, b);
    }

    /** A value of the wrong shape (text against a number) is UNKNOWN, not false. */
    private static Object compare(String op, Object a, Object b) {
        switch (op) {
            case "==": return equal(a, b);
            case "!=": return !equal(a, b);
            case "in", "not in": {
                if (!(b instanceof List<?> list)) return UNKNOWN;
                boolean found = list.stream().anyMatch(x -> equal(a, x));
                return op.equals("in") == found;
            }
            default: break;
        }
        int c;
        if (a instanceof Number x && b instanceof Number y) {
            double dx = x.doubleValue(), dy = y.doubleValue();
            c = dx < dy ? -1 : dx > dy ? 1 : 0;
        } else if (a instanceof String x && b instanceof String y) {
            c = Integer.signum(x.compareTo(y));
        } else {
            return UNKNOWN;
        }
        return switch (op) {
            case "<" -> c < 0;
            case "<=" -> c <= 0;
            case ">" -> c > 0;
            case ">=" -> c >= 0;
            default -> throw new ExprException("unknown operator " + op);
        };
    }

    // -- tokens ---------------------------------------------------------------

    private enum Kind { NUM, STR, ID, OP }

    private record Token(Kind kind, String text) {}

    private static List<Token> tokenize(String s) {
        List<Token> out = new ArrayList<>();
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c)) { i++; continue; }
            if (Character.isDigit(c)) {
                int j = i;
                while (j < s.length() && (Character.isDigit(s.charAt(j)) || s.charAt(j) == '.')) j++;
                out.add(new Token(Kind.NUM, s.substring(i, j)));
                i = j;
            } else if (c == '"' || c == '\'') {
                int j = s.indexOf(c, i + 1);
                if (j < 0) throw new ExprException("unterminated string");
                out.add(new Token(Kind.STR, s.substring(i + 1, j)));
                i = j + 1;
            } else if (Character.isLetter(c) || c == '_') {
                int j = i;
                while (j < s.length() && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '_')) j++;
                out.add(new Token(Kind.ID, s.substring(i, j)));
                i = j;
            } else {
                String two = i + 1 < s.length() ? s.substring(i, i + 2) : "";
                if (List.of("==", "!=", "<=", ">=").contains(two)) { out.add(new Token(Kind.OP, two)); i += 2; }
                else if ("<>()[],.".indexOf(c) >= 0) { out.add(new Token(Kind.OP, String.valueOf(c))); i++; }
                else throw new ExprException("unexpected character '" + c + "'");
            }
        }
        return out;
    }

    // -- parser: or < and < not < comparison < atom ---------------------------

    private static final class Parser {
        private final List<Token> tokens;
        private int pos;

        Parser(List<Token> tokens) { this.tokens = tokens; }

        Expr parseAll() {
            Node node = or();
            if (pos != tokens.size()) throw new ExprException("unexpected '" + tokens.get(pos).text() + "'");
            return new Expr(node);
        }

        private Token peek(int ahead) { return pos + ahead < tokens.size() ? tokens.get(pos + ahead) : null; }

        private boolean at(Kind kind, String text) {
            Token t = peek(0);
            return t != null && t.kind() == kind && t.text().equals(text);
        }

        private void expect(String op) {
            if (!at(Kind.OP, op)) throw new ExprException("expected '" + op + "'");
            pos++;
        }

        private Node or() {
            List<Node> parts = new ArrayList<>(List.of(and()));
            while (at(Kind.ID, "or")) { pos++; parts.add(and()); }
            return fold(parts, Expr::or);
        }

        private Node and() {
            List<Node> parts = new ArrayList<>(List.of(not()));
            while (at(Kind.ID, "and")) { pos++; parts.add(not()); }
            return fold(parts, Expr::and);
        }

        /** Every operand is evaluated, so the missing list names all unanswered attributes. */
        private static Node fold(List<Node> parts, java.util.function.BinaryOperator<Object> combine) {
            if (parts.size() == 1) return parts.get(0);
            return (p, m) -> {
                Object result = parts.get(0).eval(p, m);
                for (Node n : parts.subList(1, parts.size())) result = combine.apply(result, n.eval(p, m));
                return result;
            };
        }

        private Node not() {
            if (at(Kind.ID, "not")) {
                pos++;
                Node inner = not();
                return (p, m) -> Expr.not(inner.eval(p, m));
            }
            return comparison();
        }

        private String compareOp() {
            Token t = peek(0);
            if (t == null) return null;
            if (t.kind() == Kind.OP && List.of("==", "!=", "<", "<=", ">", ">=").contains(t.text())) {
                pos++;
                return t.text();
            }
            if (t.kind() == Kind.ID && t.text().equals("in")) { pos++; return "in"; }
            Token next = peek(1);
            if (t.kind() == Kind.ID && t.text().equals("not")
                    && next != null && next.kind() == Kind.ID && next.text().equals("in")) {
                pos += 2;
                return "not in";
            }
            return null;
        }

        private Node comparison() {
            Node first = atom();
            List<String> ops = new ArrayList<>();
            List<Node> operands = new ArrayList<>();
            for (String op = compareOp(); op != null; op = compareOp()) { ops.add(op); operands.add(atom()); }
            if (ops.isEmpty()) return first;
            return (p, m) -> {
                Object result = Boolean.TRUE;
                Object left = first.eval(p, m);
                for (int i = 0; i < ops.size(); i++) {
                    Object right = operands.get(i).eval(p, m);
                    Object outcome = left == UNKNOWN || right == UNKNOWN ? UNKNOWN : compare(ops.get(i), left, right);
                    result = Expr.and(result, outcome);
                    left = right;
                }
                return result;
            };
        }

        private Node atom() {
            Token t = peek(0);
            if (t == null) throw new ExprException("unexpected end of expression");
            pos++;
            switch (t.kind()) {
                case NUM: { Double n = Double.valueOf(t.text()); return (p, m) -> n; }
                case STR: { String s = t.text(); return (p, m) -> s; }
                case ID: return identifier(t.text());
                default: break;
            }
            if (t.text().equals("(")) {
                Node inner = or();
                expect(")");
                return inner;
            }
            if (t.text().equals("[")) {
                List<Node> items = new ArrayList<>();
                if (!at(Kind.OP, "]")) {
                    items.add(or());
                    while (at(Kind.OP, ",")) { pos++; items.add(or()); }
                }
                expect("]");
                return (p, m) -> {
                    List<Object> list = new ArrayList<>();
                    for (Node n : items) list.add(n.eval(p, m));
                    return list;
                };
            }
            throw new ExprException("unexpected '" + t.text() + "'");
        }

        private Node identifier(String name) {
            switch (name) {
                case "true", "True": return (p, m) -> Boolean.TRUE;
                case "false", "False": return (p, m) -> Boolean.FALSE;
                case "null", "None": return (p, m) -> null;
                case "profile": {
                    expect(".");
                    Token attr = peek(0);
                    if (attr == null || attr.kind() != Kind.ID) throw new ExprException("expected an attribute name");
                    pos++;
                    String a = attr.text();
                    return (p, m) -> {
                        Object v = p.get(a);
                        if (v == null) {
                            if (!m.contains(a)) m.add(a);
                            return UNKNOWN;
                        }
                        return v;
                    };
                }
                default: throw new ExprException("unknown name '" + name + "' -- only profile.<attr> and literals are allowed");
            }
        }
    }
}
