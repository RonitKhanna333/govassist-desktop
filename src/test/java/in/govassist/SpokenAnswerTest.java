package in.govassist;

import static org.junit.jupiter.api.Assertions.assertEquals;

import in.govassist.engine.SpokenAnswer;
import in.govassist.engine.SpokenAnswer.Status;
import org.junit.jupiter.api.Test;

/** Cases from the web app's parser and from real calls; the Java port must read them the same way. */
class SpokenAnswerTest {
    private static Object number(String s) {
        SpokenAnswer.Reading r = SpokenAnswer.readNumber(s);
        return r.status() == Status.VALUE ? r.value() : r.status();
    }

    private static Object yesNo(String s) {
        SpokenAnswer.Reading r = SpokenAnswer.readYesNo(s);
        return r.status() == Status.VALUE ? r.value() : r.status();
    }

    @Test void hindiAndEnglishNumbers() {
        assertEquals(25.0, number("पच्चीस लाल."));            // a real call: "साल" heard as "लाल"
        assertEquals(35.0, number("पैंतीस साल, 35"));          // said twice, one answer
        assertEquals(120.0, number("एक सौ बीस"));
        assertEquals(3.5, number("साढ़े तीन"));
        assertEquals(25.0, number("twenty five"));
        assertEquals(25.0, number("२५"));
        assertEquals(-25.0, number("-25"));
    }

    @Test void yesNoInHindiAndEnglish() {
        assertEquals(true, yesNo("हां,"));
        assertEquals(true, yesNo("हां सही है."));
        assertEquals(false, yesNo("नहीं."));
        assertEquals(true, yesNo("haan ji"));
        assertEquals(false, yesNo("No, never"));
    }

    @Test void neverRecordsAHedgeAQuestionOrAContradiction() {
        assertEquals(Status.AMBIGUOUS, yesNo("पता नहीं"));
        assertEquals(Status.AMBIGUOUS, yesNo("मुझे नहीं पता"));
        assertEquals(Status.AMBIGUOUS, yesNo("haan, nahi liya"));
        assertEquals(Status.QUESTION, yesNo("क्या मुझे देना होगा?"));
        assertEquals(Status.AMBIGUOUS, number("I am not 25, I am 17"));
        assertEquals(Status.QUESTION, number("Do I need to be over 18"));
        assertEquals(Status.AMBIGUOUS, number("25 or 26"));
        assertEquals(Status.NONE, number("hello"));
    }
}
