package com.insurance.vehicle.modules.ai.assessment;

import org.springframework.stereotype.Component;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class DescriptionAnalyzer {
    public static final int MIN_CHARS = 30;
    public static final int MIN_WORDS = 6;

    private static final List<String> KEYBOARD_ROWS = List.of(
            "qwertyuiop", "asdfghjkl", "zxcvbnm",
            "poiuytrewq", "lkjhgfdsa", "mnbvcxz");

    private static final List<String> ACCIDENT_STEMS = List.of(
            "accident", "collid", "collision", "crash", "hit", "struck", "strike", "impact", "bump", "skid",
            "slip", "overturn", "rollover", "rammed", "ram", "collapse", "fell", "fall", "scrap", "scratch",
            "dent", "damag", "broke", "crack", "smash", "knock", "swerv", "brak", "lane", "overtak", "reverse",
            "theft", "stolen", "fire", "flood", "tree");

    private static final List<String> COMPONENT_STEMS = List.of(
            "bumper", "fender", "headlight", "headlamp", "taillight", "tail light", "door", "bonnet", "hood",
            "windshield", "windscreen", "glass", "mirror", "wheel", "tyre", "tire", "panel", "grille", "grill",
            "boot", "trunk", "quarter", "arch", "radiator", "engine", "roof", "pillar", "axle", "suspension");

    private static final Pattern REGISTRATION =
            Pattern.compile("\\b([A-Za-z]{2})[\\s-]?(\\d{1,2})[\\s-]?([A-Za-z]{1,3})[\\s-]?(\\d{4})\\b");
    private static final Pattern DATE_ISO = Pattern.compile("\\b(\\d{4})-(\\d{1,2})-(\\d{1,2})\\b");
    private static final Pattern DATE_NUMERIC = Pattern.compile("\\b(\\d{1,2})[/.\\-](\\d{1,2})[/.\\-](\\d{4})\\b");
    private static final Pattern DATE_NAMED = Pattern.compile(
            "\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+(?:of\\s+)?(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\\.?,?\\s+(\\d{4})\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TIME_12H = Pattern.compile("\\b(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)", Pattern.CASE_INSENSITIVE);
    private static final Pattern TIME_24H = Pattern.compile("\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b");
    private static final Pattern LOCATION = Pattern.compile(
            "\\b(?:near|at|on|along|opposite|outside|towards|beside)\\s+((?:the\\s+)?[A-Z][A-Za-z0-9.'\\-]*(?:\\s+[A-Z][A-Za-z0-9.'\\-]*)*(?:,\\s*[A-Z][A-Za-z.'\\-]*(?:\\s+[A-Z][A-Za-z.'\\-]*)*)*)");

    private static final Map<String, Integer> MONTHS = Map.ofEntries(
            Map.entry("jan", 1), Map.entry("feb", 2), Map.entry("mar", 3), Map.entry("apr", 4), Map.entry("may", 5),
            Map.entry("jun", 6), Map.entry("jul", 7), Map.entry("aug", 8), Map.entry("sep", 9), Map.entry("sept", 9),
            Map.entry("oct", 10), Map.entry("nov", 11), Map.entry("dec", 12));

    public static class Result {
        public boolean valid;
        public String status;
        public final List<String> issues = new ArrayList<>();
        public boolean tooShort, keyboardSpam, numericSpam, repeatedChars, repeatedWords, unreadable;
        public boolean hasAccidentContext, describesDamage;
        public LocalDate extractedDate;
        public String extractedDateText;
        public boolean dateAmbiguous;
        public boolean multipleDates;
        public String extractedTime;
        public String extractedLocation;
        public String extractedRegistration;
    }

    public Result analyze(String text) {
        Result r = new Result();
        String raw = text == null ? "" : text.trim().replaceAll("\\s+", " ");

        extractDate(raw, r);
        r.extractedTime = extractTime(raw);
        r.extractedRegistration = extractRegistration(raw);
        r.extractedLocation = extractLocation(raw);

        String prose = raw;
        prose = REGISTRATION.matcher(prose).replaceAll(" ");
        prose = DATE_ISO.matcher(prose).replaceAll(" ");
        prose = DATE_NUMERIC.matcher(prose).replaceAll(" ");
        prose = DATE_NAMED.matcher(prose).replaceAll(" ");
        prose = TIME_12H.matcher(prose).replaceAll(" ");
        prose = TIME_24H.matcher(prose).replaceAll(" ");

        List<String> words = new ArrayList<>();
        for (String t : prose.split("[^\\p{L}\\p{N}]+")) {
            if (!t.isEmpty()) words.add(t);
        }
        List<String> alpha = words.stream().filter(w -> w.chars().allMatch(Character::isLetter)).map(String::toLowerCase).toList();

        r.tooShort = raw.length() < MIN_CHARS || words.size() < MIN_WORDS;
        if (r.tooShort) {
            r.issues.add("The description is too short. Please describe what happened in at least a couple of sentences.");
        }

        long letters = prose.chars().filter(Character::isLetter).count();
        long digits = prose.chars().filter(Character::isDigit).count();
        r.numericSpam = !raw.isEmpty() && (alpha.size() < 3 || (letters + digits > 0 && digits * 1.0 / (letters + digits) > 0.4));
        if (r.numericSpam && !r.tooShort) {
            r.issues.add("The description is mostly numbers rather than a readable account of the accident.");
        } else if (r.numericSpam) {
            r.issues.add("The description contains too few real words.");
        }

        int spamWords = 0;
        boolean longSpamWord = false;
        for (String w : alpha) {
            if (isKeyboardRun(w)) {
                spamWords++;
                if (w.length() >= 6) longSpamWord = true;
            }
        }
        r.keyboardSpam = spamWords > 0 && (longSpamWord || spamWords * 1.0 / Math.max(alpha.size(), 1) >= 0.2);
        if (r.keyboardSpam) r.issues.add("The description contains random keyboard sequences (for example 'asdfghjkl' or 'qwerty').");

        r.repeatedChars = hasRun(raw.toLowerCase(), 5)
                || (alpha.size() >= 2 && alpha.stream().allMatch(w -> distinctChars(w) <= 2 && w.length() >= 3));
        if (r.repeatedChars) r.issues.add("The description contains long runs of the same character.");

        if (alpha.size() >= 4) {
            Map<String, Integer> freq = new HashMap<>();
            alpha.forEach(w -> freq.merge(w, 1, Integer::sum));
            int top = Collections.max(freq.values());
            r.repeatedWords = top * 1.0 / alpha.size() > 0.5 || consecutiveRepeat(alpha, 4);
            if (r.repeatedWords) r.issues.add("The description repeats the same word over and over.");
        }

        long vowelless = alpha.stream().filter(w -> w.length() >= 6 && !w.matches(".*[aeiouy].*")).count();
        r.unreadable = !alpha.isEmpty() && vowelless * 1.0 / alpha.size() > 0.3;
        if (r.unreadable) r.issues.add("Much of the text does not form readable words.");

        String lower = raw.toLowerCase();
        r.hasAccidentContext = ACCIDENT_STEMS.stream().anyMatch(lower::contains);
        r.describesDamage = COMPONENT_STEMS.stream().anyMatch(lower::contains) || lower.contains("damag");
        if (!r.tooShort && !r.hasAccidentContext) {
            r.issues.add("The description does not say what kind of incident happened (for example a collision, scratch or breakdown).");
        }
        if (!r.tooShort && !r.describesDamage) {
            r.issues.add("The description does not mention which parts of the vehicle were damaged.");
        }

        boolean junk = r.tooShort || r.keyboardSpam || r.numericSpam || r.repeatedChars || r.repeatedWords || r.unreadable;
        r.valid = !junk && r.hasAccidentContext;
        r.status = junk ? ClaimAssessment.FAILED : (r.valid && r.describesDamage ? ClaimAssessment.PASSED : ClaimAssessment.MANUAL_REVIEW);
        return r;
    }

    public List<String> describedComponents(String text) {
        String lower = text == null ? "" : text.toLowerCase();
        List<String> out = new ArrayList<>();
        for (String c : COMPONENT_STEMS) {
            if (lower.contains(c) && out.stream().noneMatch(o -> o.equals(c))) out.add(c);
        }
        return out;
    }

    private boolean isKeyboardRun(String w) {
        if (w.length() < 4) return false;
        for (String row : KEYBOARD_ROWS) {
            if (row.contains(w)) return true;
        }
        return false;
    }

    private boolean hasRun(String s, int len) {
        int run = 1;
        for (int i = 1; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == s.charAt(i - 1) && !Character.isWhitespace(c)) {
                if (++run >= len) return true;
            } else {
                run = 1;
            }
        }
        return false;
    }

    private int distinctChars(String w) {
        return (int) w.chars().distinct().count();
    }

    private boolean consecutiveRepeat(List<String> words, int times) {
        int run = 1;
        for (int i = 1; i < words.size(); i++) {
            run = words.get(i).equals(words.get(i - 1)) ? run + 1 : 1;
            if (run >= times) return true;
        }
        return false;
    }

    private String extractRegistration(String raw) {
        Matcher m = REGISTRATION.matcher(raw);
        return m.find() ? (m.group(1) + m.group(2) + m.group(3) + m.group(4)).toUpperCase() : null;
    }

    private String extractTime(String raw) {
        Matcher m = TIME_12H.matcher(raw);
        if (m.find()) {
            String mins = m.group(2) != null ? m.group(2) : "00";
            return m.group(1) + ":" + mins + " " + m.group(3).replace(".", "").toUpperCase();
        }
        m = TIME_24H.matcher(raw);
        return m.find() ? String.format("%02d:%s", Integer.parseInt(m.group(1)), m.group(2)) : null;
    }

    private String extractLocation(String raw) {
        Matcher m = LOCATION.matcher(raw);
        String best = null;
        while (m.find()) {
            String cand = m.group(1).trim().replaceAll("[,.\\s]+$", "");
            if (cand.contains(",") || cand.matches("(?i).*\\b(road|rd|street|st|highway|nh\\d*|circle|chowk|bridge|flyover|nagar|colony|sector|junction|crossing|city|market)\\b.*")) {
                best = cand;
                break;
            }
            if (best == null) best = cand;
        }
        return best;
    }

    private void extractDate(String raw, Result r) {
        List<LocalDate> found = new ArrayList<>();
        String firstText = null;
        boolean ambiguous = false;

        Matcher m = DATE_ISO.matcher(raw);
        while (m.find()) {
            LocalDate d = safeDate(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
            if (d != null) {
                found.add(d);
                if (firstText == null) firstText = m.group();
            }
        }
        m = DATE_NUMERIC.matcher(raw);
        while (m.find()) {
            int a = Integer.parseInt(m.group(1));
            int b = Integer.parseInt(m.group(2));
            int y = Integer.parseInt(m.group(3));
            LocalDate d = safeDate(y, b, a);
            if (d != null) {
                found.add(d);
                if (firstText == null) firstText = m.group();
                if (a <= 12 && b <= 12 && a != b) ambiguous = true;
            }
        }
        m = DATE_NAMED.matcher(raw);
        while (m.find()) {
            Integer month = MONTHS.get(m.group(2).toLowerCase());
            LocalDate d = safeDate(Integer.parseInt(m.group(3)), month, Integer.parseInt(m.group(1)));
            if (d != null) {
                found.add(d);
                if (firstText == null) firstText = m.group();
            }
        }

        Set<LocalDate> distinct = new LinkedHashSet<>(found);
        r.multipleDates = distinct.size() > 1;
        if (distinct.size() == 1) {
            r.extractedDate = distinct.iterator().next();
            r.extractedDateText = firstText;
            r.dateAmbiguous = ambiguous;
        } else if (distinct.size() > 1) {
            r.extractedDate = null;
            r.extractedDateText = firstText;
        }
    }

    private LocalDate safeDate(int year, Integer month, int day) {
        if (month == null) return null;
        try {
            return LocalDate.of(year, month, day);
        } catch (DateTimeException e) {
            return null;
        }
    }
}
