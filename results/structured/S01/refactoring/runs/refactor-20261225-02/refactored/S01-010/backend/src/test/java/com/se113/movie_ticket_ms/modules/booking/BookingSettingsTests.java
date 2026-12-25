package com.se113.movie_ticket_ms.modules.booking;

import com.se113.movie_ticket_ms.modules.booking.application.BookingSettings;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BookingSettingsTests {
    @Test void positiveInt32HasNoBusinessCeiling() {
        final int largeFirstValue = 51;
        final int largeSecondValue = 61;
        final int largeThirdValue = 181;
        final int standardValue = 10;
        final int standardThirdValue = 15;
        final int standardFourthValue = 180;
        assertDoesNotThrow(() -> new BookingSettings.Values(largeFirstValue, largeSecondValue, largeThirdValue, Integer.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> new BookingSettings.Values(0, standardValue, standardThirdValue, standardFourthValue));
        assertThrows(IllegalArgumentException.class, () -> new BookingSettings.Values(standardValue, -1, standardThirdValue, standardFourthValue));
    }
    @Test void durationUsesLongSecondsAndRejectsTimestampOverflow() {
        var now = Instant.parse("2026-11-19T00:00:00Z");
        final long expectedMaxDurationSeconds = 128849018820L;
        assertEquals(now.plusSeconds(expectedMaxDurationSeconds), BookingSettings.addMinutes(now, Integer.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> BookingSettings.addMinutes(Instant.MAX, 1));
        assertThrows(IllegalArgumentException.class, () -> BookingSettings.addMinutes(Instant.parse("+294276-12-31T23:59:00Z"), 1));
    }
}
