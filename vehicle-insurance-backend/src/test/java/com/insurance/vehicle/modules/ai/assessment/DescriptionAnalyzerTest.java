package com.insurance.vehicle.modules.ai.assessment;

import com.insurance.vehicle.modules.ai.assessment.DescriptionAnalyzer.Result;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class DescriptionAnalyzerTest {
    private final DescriptionAnalyzer analyzer = new DescriptionAnalyzer();

    @Test
    void test1_validDescriptionWithRegistrationDateAndAbbreviations_passes() {
        Result r = analyzer.analyze(ClaimAssessmentEngineTest.GOOD_DESCRIPTION);
        assertTrue(r.valid, String.valueOf(r.issues));
        assertEquals("Passed", r.status);
        assertFalse(r.keyboardSpam, "the registration GJ05AB1234 must not look like keyboard spam");
        assertFalse(r.numericSpam);
        assertTrue(r.issues.isEmpty(), String.valueOf(r.issues));
        assertEquals("GJ05AB1234", r.extractedRegistration);
        assertEquals(LocalDate.of(2026, 12, 5), r.extractedDate);
        assertTrue(r.dateAmbiguous, "05/12/2026 could be read month-first, so it is flagged, not guessed");
        assertEquals("10:30 AM", r.extractedTime);
        assertTrue(r.extractedLocation.contains("Science City Road"), r.extractedLocation);
        assertTrue(r.hasAccidentContext && r.describesDamage);
    }

    @Test
    void registrationNumberAloneInTextDoesNotTriggerSpam() {
        Result r = analyzer.analyze("My car GJ05AB1234 was hit by a truck at the signal and the rear bumper and tail light are broken.");
        assertFalse(r.keyboardSpam);
        assertFalse(r.numericSpam);
        assertTrue(r.valid);
    }

    @Test
    void test2_keyboardSequences_fail() {
        for (String s : new String[]{"asdfghjkl qwertyuiop zxcvbnm asdfghjkl qwerty", "qwerty asdf zxcv hjkl qwerty asdfgh",
                "I had an accident asdfghjkl and the bumper is damaged"}) {
            Result r = analyzer.analyze(s);
            assertTrue(r.keyboardSpam, s);
            assertFalse(r.valid, s);
            assertEquals("Failed", r.status, s);
        }
    }

    @Test
    void numbersOnlyAndRepeatedText_fail() {
        assertTrue(analyzer.analyze("1234567890 987654321 1122334455 667788 9900").numericSpam);
        assertTrue(analyzer.analyze("ggggggggggggggggg ggggggggggggg gggggggggg ggggggg").repeatedChars);
        assertTrue(analyzer.analyze("accident accident accident accident accident accident accident").repeatedWords);
        assertTrue(analyzer.analyze("hello").tooShort);
        assertEquals("Failed", analyzer.analyze("").status);
    }

    @Test
    void normalSentencesWithFewDigitsAreFine() {
        Result r = analyzer.analyze("At 9 PM on NH48 a truck hit the left side of my Swift. The left door and mirror are dented and the glass cracked.");
        assertTrue(r.valid, String.valueOf(r.issues));
    }

    @Test
    void dateFormats_dayFirstIsoAndNamedMonths() {
        assertEquals(LocalDate.of(2026, 12, 25), analyzer.analyze("The accident happened on 25/12/2026 near the mall when a car hit my bumper.").extractedDate);
        assertFalse(analyzer.analyze("The accident happened on 25/12/2026 near the mall when a car hit my bumper.").dateAmbiguous, "25 cannot be a month");
        assertEquals(LocalDate.of(2026, 12, 5), analyzer.analyze("It was on 2026-12-05 at the junction when a car hit my bumper hard.").extractedDate);
        assertEquals(LocalDate.of(2026, 12, 5), analyzer.analyze("On 5 December 2026 near the market a scooter hit my front bumper.").extractedDate);
    }

    @Test
    void impossibleOrConflictingDates_areNotAssumed() {
        assertNull(analyzer.analyze("It happened on 31/02/2026 near the gate when someone hit my bumper and scratched the door.").extractedDate);
        Result two = analyzer.analyze("It happened on 05/12/2026 but I only noticed on 07/12/2026 that the bumper was damaged and cracked.");
        assertNull(two.extractedDate);
        assertTrue(two.multipleDates);
    }

    @Test
    void noDateInDescription_leavesDateEmpty() {
        Result r = analyzer.analyze("Another car hit the rear of my vehicle while I was waiting at the signal, the bumper is cracked.");
        assertNull(r.extractedDate);
        assertNull(r.extractedDateText);
    }
}
