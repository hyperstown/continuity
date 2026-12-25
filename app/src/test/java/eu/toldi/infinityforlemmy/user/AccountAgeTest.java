package eu.toldi.infinityforlemmy.user;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.LocalDate;

public class AccountAgeTest {
    private static String on(String today, String joined) {
        return AccountAge.describe(joined, true, LocalDate.parse(today));
    }

    @Test
    public void newAccountsSayHowOldTheyAre() {
        assertEquals("👶 < 1 d", on("2026-03-01", "2026-03-01"));
        assertEquals("👶 < 1 d", on("2026-03-01", "2026-03-02"));
        assertEquals("👶 1 d", on("2026-03-01", "2026-02-28"));
        assertEquals("👶 30 d", on("2026-03-31", "2026-03-01"));
        assertEquals("", on("2026-04-01", "2026-03-01"));
        assertEquals("", AccountAge.describe("2026-03-01", false, LocalDate.parse("2026-03-02")));
    }

    @Test
    public void everyAnniversaryHasACake() {
        assertEquals("🍰", on("2026-06-30", "2023-06-30"));
        assertEquals("", on("2026-06-29", "2023-06-30"));
        assertEquals("", on("2026-07-01", "2023-06-30"));
        assertEquals("🍰", AccountAge.describe("2023-06-30", false, LocalDate.parse("2024-06-30")));
    }

    @Test
    public void aLeapDayIsTheFirstOfMarchInOtherYears() {
        assertEquals("🍰", on("2028-02-29", "2024-02-29"));
        assertEquals("", on("2028-03-01", "2024-02-29"));
        assertEquals("🍰", on("2026-03-01", "2024-02-29"));
        assertEquals("", on("2026-02-28", "2024-02-29"));
    }

    @Test
    public void whoDoesNotSayItHasNoSign() {
        assertEquals("", on("2026-03-01", ""));
    }
}
