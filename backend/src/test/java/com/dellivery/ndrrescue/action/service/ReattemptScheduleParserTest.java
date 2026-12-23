package com.dellivery.ndrrescue.action.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class ReattemptScheduleParserTest {

    private final ReattemptScheduleParser parser = new ReattemptScheduleParser();

    @Test
    void parsesExplicitDateAndSlotUsingTheTmsRequestShape() {
        LocalDate date = nextValidDate();

        var parsed = parser.parse("Deliver on " + date + " in the afternoon");

        assertTrue(parsed.isPresent());
        assertEquals(date.toString(), parsed.get().date());
        assertEquals("afternoon", parsed.get().slot());
        assertEquals("Customer-confirmed delivery reattempt", parsed.get().note());
    }

    @Test
    void doesNotInferMissingScheduleDetailsOrAcceptUnsupportedDates() {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));

        assertTrue(parser.parse("Please deliver tomorrow").isEmpty());
        assertTrue(parser.parse(
                "Deliver on " + today.plusDays(4) + " in the morning"
        ).isEmpty());

        LocalDate sunday = today;
        while (sunday.getDayOfWeek() != DayOfWeek.SUNDAY) {
            sunday = sunday.plusDays(1);
        }
        assertTrue(parser.parse("Deliver on " + sunday + " in the evening").isEmpty());
    }

    @Test
    void normalizesSupportedRelativeEnglishDatesAndHindiSlots() {
        LocalDate tomorrow = LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(1);
        if (tomorrow.getDayOfWeek() == DayOfWeek.SUNDAY) {
            assertFalse(parser.parse("कल सुबह डिलीवरी करें").isPresent());
            return;
        }

        var parsed = parser.parse("कल सुबह डिलीवरी करें");

        assertTrue(parsed.isPresent());
        assertEquals(tomorrow.toString(), parsed.get().date());
        assertEquals("morning", parsed.get().slot());
    }

    private LocalDate nextValidDate() {
        LocalDate date = LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(1);
        while (!parser.isAllowedDate(date)) {
            date = date.plusDays(1);
        }
        return date;
    }
}
