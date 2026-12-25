package com.se113.movie_ticket_ms.modules.booking;

import com.se113.movie_ticket_ms.modules.booking.application.BookingSettings;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BookingSettingsTests {
    private static final int LARGE_FIRST_SETTING = 51;
    private static final int LARGE_SECOND_SETTING = 61;
    private static final int LARGE_THIRD_SETTING = 181;
    private static final int SAMPLE_FIRST_SETTING = 10;
    private static final int SAMPLE_THIRD_SETTING = 15;
    private static final int SAMPLE_FOURTH_SETTING = 180;
    private static final long MAX_INT_MINUTES_IN_SECONDS = 128849018820L;
    @Test void positiveInt32HasNoBusinessCeiling() {
        assertDoesNotThrow(() -> new BookingSettings.Values(LARGE_FIRST_SETTING, LARGE_SECOND_SETTING, LARGE_THIRD_SETTING, Integer.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> new BookingSettings.Values(0, SAMPLE_FIRST_SETTING, SAMPLE_THIRD_SETTING, SAMPLE_FOURTH_SETTING));
        assertThrows(IllegalArgumentException.class, () -> new BookingSettings.Values(SAMPLE_FIRST_SETTING, -1, SAMPLE_THIRD_SETTING, SAMPLE_FOURTH_SETTING));
    }
    @Test void durationUsesLongSecondsAndRejectsTimestampOverflow() {
        var now = Instant.parse("2026-11-19T00:00:00Z");
        assertEquals(now.plusSeconds(MAX_INT_MINUTES_IN_SECONDS), BookingSettings.addMinutes(now, Integer.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> BookingSettings.addMinutes(Instant.MAX, 1));
        assertThrows(IllegalArgumentException.class, () -> BookingSettings.addMinutes(Instant.parse("+294276-12-31T23:59:00Z"), 1));
    }
}
