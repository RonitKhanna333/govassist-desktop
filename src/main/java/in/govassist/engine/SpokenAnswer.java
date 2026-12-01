package in.govassist.engine;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a spoken answer ("हां जी", "पच्चीस साल", "nahi") into a value, with no
 * model. Port of the GovAssist web app's api/rules/spoken.py (deterministic
 * layer). It only records an answer that can mean exactly one thing: a
 * question, a hedge ("पता नहीं") or a contradiction is never a value.
 */
public final class SpokenAnswer {
    private SpokenAnswer() {}

    /** VALUE: record it. NONE: no signal. AMBIGUOUS: hedged or conflicting. QUESTION: they asked something. */
    public enum Status { VALUE, NONE, AMBIGUOUS, QUESTION }

    public record Reading(Status status, Object value) {
        static final Reading NONE = new Reading(Status.NONE, null);
        static final Reading AMBIGUOUS = new Reading(Status.AMBIGUOUS, null);
        static final Reading QUESTION = new Reading(Status.QUESTION, null);
    }

    private static final Set<String> YES = Set.of(
            "yes", "yeah", "yep", "yup", "ya", "sure", "correct", "right", "ok", "okay", "absolutely", "definitely", "indeed",
            "हाँ", "हां", "हा", "जी", "हाँजी", "हांजी", "बिल्कुल", "बिलकुल", "सही",
            "haan", "han", "haa", "ha", "ji", "haanji", "hanji", "bilkul", "sahi",
            "ਹਾਂ", "ਹਾਂਜੀ", "ਜੀ", "ਬਿਲਕੁਲ", "ਸਹੀ",
            "ஆம்", "ஆமா", "ஆமாம்", "ஆமாங்க", "ஆம்ங்க", "சரி", "சரிங்க", "aam", "aama", "aamaa", "aamam", "sari");

    private static final Set<String> NO = Set.of(
            "no", "nope", "nah", "not", "never", "don't", "dont", "haven't", "havent", "didn't", "didnt", "isn't", "isnt", "none",
            "नहीं", "नही", "ना", "न", "मत", "nahi", "nahin", "nai", "na",
            "ਨਹੀਂ", "ਨਹੀ", "ਨਾ", "ਨਾਂ", "nhi",
            "இல்லை", "இல்ல", "இல்லீங்க", "இல்லைங்க", "வேண்டாம்", "illai", "illa", "illeenga");

    /** "I don't know" contains a no-word, so hedges are checked as phrases first. */
    private static final List<String> UNSURE = List.of(
            "not sure", "unsure", "don't know", "dont know", "do not know", "no idea", "not certain", "maybe", "perhaps",
            "i think", "pata nahi", "pata nahin", "maloom nahi", "पता नहीं", "पता नही", "मालूम नहीं", "ਪਤਾ ਨਹੀਂ", "ਪਤਾ ਨਹੀ",
            "नहीं पता", "नहीं मालूम", "याद नहीं", "नहीं याद", "nahi pata", "nahi maloom", "yaad nahi", "ਨਹੀਂ ਪਤਾ",
            "ਨਹੀਂ ਮਾਲੂਮ", "can't say", "cant say", "theriyala", "தெரியாது", "தெரியல", "theriyadhu");

    private static final Set<String> QUESTION_STARTS = Set.of("do", "does", "did", "is", "are", "can", "could", "should",
            "would", "will", "shall", "must", "may", "what", "why", "how", "when", "where", "which", "who", "whom", "whose");
    private static final Set<String> FILLERS = Set.of("ok", "okay", "so", "and", "but", "then", "please", "sir", "madam",
            "um", "uh", "hmm", "well");
    private static final Set<String> QUESTION_WORDS = Set.of(
            "क्या", "क्यों", "क्यूँ", "कैसे", "कब", "कितना", "कितने", "कितनी",
            "kya", "kyaa", "kyon", "kyun", "kaise", "kitna", "kitne", "kitni",
            "ਕੀ", "ਕਿਉਂ", "ਕਿਵੇਂ", "ਕਦੋਂ", "ਕਿੰਨਾ", "ਕਿੰਨੇ", "ਕਿੰਨੀ",
            "என்ன", "ஏன்", "எப்படி", "எப்போது", "எவ்வளவு", "எத்தனை");

    private static final Map<String, Integer> EN_UNITS = new HashMap<>();
    private static final Map<String, Integer> EN_TENS = new HashMap<>();
    private static final Map<String, Double> HI_NUMBERS = new HashMap<>();
    private static final Map<String, Double> HI_FRACTIONS = Map.of("डेढ़", 1.5, "डेढ", 1.5, "ढाई", 2.5, "आधा", 0.5,
            "dedh", 1.5, "dhai", 2.5);
    private static final Set<String> HI_HUNDRED = Set.of("सौ", "sau");
    private static final Set<String> HI_AND_A_HALF = Set.of("साढ़े", "साढे", "sadhe");

    static {
        String[] units = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven",
                "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"};
        for (int i = 0; i < units.length; i++) EN_UNITS.put(units[i], i);
        String[] tens = {"twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"};
        for (int i = 0; i < tens.length; i++) EN_TENS.put(tens[i], (i + 2) * 10);
        // Every Hindi number from 1 to 99 is its own word; common spelling variants included.
        Object[] hi = {
            "शून्य", 0, "एक", 1, "दो", 2, "तीन", 3, "चार", 4, "पाँच", 5, "पांच", 5, "छह", 6, "छः", 6, "छे", 6, "सात", 7,
            "आठ", 8, "नौ", 9, "दस", 10, "ग्यारह", 11, "बारह", 12, "तेरह", 13, "चौदह", 14, "पंद्रह", 15, "पन्द्रह", 15,
            "सोलह", 16, "सत्रह", 17, "अठारह", 18, "अट्ठारह", 18, "उन्नीस", 19, "बीस", 20, "इक्कीस", 21, "बाईस", 22,
            "तेईस", 23, "चौबीस", 24, "पच्चीस", 25, "पचीस", 25, "छब्बीस", 26, "सत्ताईस", 27, "अट्ठाईस", 28, "अठाईस", 28,
            "उनतीस", 29, "तीस", 30, "इकतीस", 31, "इकत्तीस", 31, "बत्तीस", 32, "तैंतीस", 33, "तेंतीस", 33, "चौंतीस", 34,
            "चौतीस", 34, "पैंतीस", 35, "पैतीस", 35, "छत्तीस", 36, "सैंतीस", 37, "सैतीस", 37, "अड़तीस", 38, "अडतीस", 38,
            "उनतालीस", 39, "उनचालीस", 39, "चालीस", 40, "इकतालीस", 41, "बयालीस", 42, "बियालीस", 42, "तैंतालीस", 43,
            "तेंतालीस", 43, "चवालीस", 44, "चौवालीस", 44, "पैंतालीस", 45, "पैंतालिस", 45, "छियालीस", 46, "सैंतालीस", 47,
            "अड़तालीस", 48, "अडतालीस", 48, "उनचास", 49, "पचास", 50, "इक्यावन", 51, "बावन", 52, "तिरपन", 53, "तिरेपन", 53,
            "चौवन", 54, "चव्वन", 54, "पचपन", 55, "छप्पन", 56, "सत्तावन", 57, "अट्ठावन", 58, "उनसठ", 59, "साठ", 60,
            "इकसठ", 61, "बासठ", 62, "तिरसठ", 63, "चौंसठ", 64, "चौसठ", 64, "पैंसठ", 65, "छियासठ", 66, "सड़सठ", 67,
            "सरसठ", 67, "अड़सठ", 68, "उनहत्तर", 69, "सत्तर", 70, "इकहत्तर", 71, "बहत्तर", 72, "तिहत्तर", 73,
            "चौहत्तर", 74, "पचहत्तर", 75, "छिहत्तर", 76, "सतहत्तर", 77, "अठहत्तर", 78, "उन्यासी", 79, "उनासी", 79,
            "अस्सी", 80, "इक्यासी", 81, "बयासी", 82, "तिरासी", 83, "चौरासी", 84, "पचासी", 85, "छियासी", 86,
            "सत्तासी", 87, "अट्ठासी", 88, "नवासी", 89, "नब्बे", 90, "इक्यानवे", 91, "बानवे", 92, "तिरानवे", 93,
            "चौरानवे", 94, "पचानवे", 95, "पंचानवे", 95, "छियानवे", 96, "सत्तानवे", 97, "अट्ठानवे", 98, "निन्यानवे", 99,
            // Romanized; "do" and "saath" are left out: they are also English "do" and Hindi "with".
            "ek", 1, "teen", 3, "char", 4, "paanch", 5, "panch", 5, "chhe", 6, "saat", 7, "aath", 8, "nau", 9, "das", 10,
            "bees", 20, "pachchees", 25, "pachees", 25, "tees", 30, "chalees", 40, "chalis", 40, "pachaas", 50,
            "pachas", 50, "sattar", 70, "assi", 80, "nabbe", 90};
        for (int i = 0; i < hi.length; i += 2) HI_NUMBERS.put((String) hi[i], ((Integer) hi[i + 1]).doubleValue());
    }

    /** Split on separators, not on "non-word" characters: Indic combining marks must stay inside the word. */
    private static final Pattern SEPARATORS = Pattern.compile("[\\s,.!?;:।॥\"()\\[\\]{}\\-–—]+");
    /** A number with its sign; "1,000" only in exact three-digit groups so "25,17" stays two numbers. */
    private static final Pattern NUMBER = Pattern.compile("(?<![\\d.])([-−]\\s*)?(\\d{1,3}(?:,\\d{3})+|\\d+)(\\.\\d+)?(?!\\d)");

    static List<String> tokens(String text) {
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String t : SEPARATORS.split(normalized)) {
            String s = t.replaceAll("^'+|'+$", "");
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    public static boolean isQuestion(String text) {
        if (text.contains("?") || text.contains("？")) return true;
        List<String> tokens = tokens(text);
        if (tokens.stream().anyMatch(QUESTION_WORDS::contains)) return true;
        List<String> leading = tokens.stream().filter(t -> !FILLERS.contains(t)).toList();
        return !leading.isEmpty() && QUESTION_STARTS.contains(leading.get(0));
    }

    private static boolean hedged(String text) {
        String lowered = String.join(" ", tokens(text));
        return UNSURE.stream().anyMatch(lowered::contains);
    }

    public static Reading readYesNo(String text) {
        if (isQuestion(text)) return Reading.QUESTION;
        if (hedged(text)) return Reading.AMBIGUOUS;
        Set<String> tokens = new LinkedHashSet<>(tokens(text));
        boolean yes = tokens.stream().anyMatch(YES::contains);
        boolean no = tokens.stream().anyMatch(NO::contains);
        if (yes && no) return Reading.AMBIGUOUS;   // "haan, nahi liya": never guess which
        if (yes || no) return new Reading(Status.VALUE, yes);
        return Reading.NONE;
    }

    public static Reading readNumber(String text) {
        if (isQuestion(text)) return Reading.QUESTION;
        if (hedged(text)) return Reading.AMBIGUOUS;
        List<Double> numbers = numbers(text);
        // "I am not 25, I am 17": a negation around a number is for the person to settle.
        if (tokens(text).stream().anyMatch(NO::contains)) return Reading.AMBIGUOUS;
        if (new LinkedHashSet<>(numbers).size() == 1) numbers = numbers.subList(0, 1);   // "पैंतीस साल, 35"
        if (numbers.size() > 1) return Reading.AMBIGUOUS;
        if (numbers.size() == 1) return new Reading(Status.VALUE, numbers.get(0));
        return Reading.NONE;
    }

    private static List<Double> numbers(String text) {
        StringBuilder ascii = new StringBuilder();
        for (char c : Normalizer.normalize(text, Normalizer.Form.NFC).toCharArray()) {
            int digit = Character.isDigit(c) ? Character.digit(c, 10) : -1;   // Devanagari, Gurmukhi, Tamil digits too
            ascii.append(digit >= 0 ? (char) ('0' + digit) : c);
        }
        List<Double> found = new ArrayList<>();
        Matcher m = NUMBER.matcher(ascii);
        StringBuilder remainder = new StringBuilder();
        int last = 0;
        while (m.find()) {
            double value = Double.parseDouble(m.group(2).replace(",", "") + (m.group(3) == null ? "" : m.group(3)));
            found.add(m.group(1) != null ? -value : value);
            remainder.append(ascii, last, m.start()).append(' ');
            last = m.end();
        }
        remainder.append(ascii.substring(last));
        List<String> tokens = tokens(remainder.toString());
        boolean minus = tokens.contains("minus");
        for (int g : englishGroups(tokens)) found.add(minus ? -g : (double) g);
        if (!minus) found.addAll(hindi(tokens));
        return found;
    }

    /** Each run of English number words as one number: "twenty five" is 25, "one son and twenty workers" is two. */
    private static List<Integer> englishGroups(List<String> tokens) {
        List<Integer> groups = new ArrayList<>();
        int total = 0;
        boolean found = false;
        List<String> all = new ArrayList<>(tokens);
        all.add("");
        for (String t : all) {
            if (EN_TENS.containsKey(t)) { total += EN_TENS.get(t); found = true; }
            else if (EN_UNITS.containsKey(t)) { total += EN_UNITS.get(t); found = true; }
            else if (t.equals("hundred") && found) total *= 100;
            else if (found) { groups.add(total); total = 0; found = false; }
        }
        return groups;
    }

    /** Hindi words never add up with neighbours, except across "सौ": "एक सौ बीस" is 120; "साढ़े तीन" is 3.5. */
    private static List<Double> hindi(List<String> tokens) {
        List<Double> found = new ArrayList<>();
        Double hundreds = null;
        boolean half = false, previousWasNumber = false;
        for (String t : tokens) {
            if (HI_AND_A_HALF.contains(t)) { half = true; previousWasNumber = false; continue; }
            if (HI_HUNDRED.contains(t)) {
                double base = previousWasNumber && !found.isEmpty() ? found.remove(found.size() - 1) : 1;
                hundreds = base * 100;
                previousWasNumber = false;
                continue;
            }
            Double value = HI_NUMBERS.getOrDefault(t, HI_FRACTIONS.get(t));
            if (value == null) {
                if (hundreds != null) { found.add(hundreds); hundreds = null; }
                half = false;
                previousWasNumber = false;
                continue;
            }
            if (half) { value += 0.5; half = false; }
            if (hundreds != null) { value += hundreds; hundreds = null; }
            found.add(value);
            previousWasNumber = true;
        }
        if (hundreds != null) found.add(hundreds);
        return found;
    }
}
