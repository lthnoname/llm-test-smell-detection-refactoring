package com.se113.movie_ticket_ms.modules.booking;

import com.se113.movie_ticket_ms.modules.booking.application.BookingSettings;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BookingSettingsTests {
    @Test void positiveInt32HasNoBusinessCeiling() {
        assertDoesNotThrow(() -> new BookingSettings.Values(51, 61, 181, Integer.MAX_VALUE), "Positive settings have no business ceiling");
        assertThrows(IllegalArgumentException.class, () -> new BookingSettings.Values(0, 10, 15, 180), "Zero first setting is invalid");
        assertThrows(IllegalArgumentException.class, () -> new BookingSettings.Values(10, -1, 15, 180), "Negative second setting is invalid");
    }
    @Test void durationUsesLongSecondsAndRejectsTimestampOverflow() {
        var now = Instant.parse("2026-11-19T00:00:00Z");
        assertEquals(now.plusSeconds(128849018820L), BookingSettings.addMinutes(now, Integer.MAX_VALUE), "Maximum int minutes use long seconds");
        assertThrows(IllegalArgumentException.class, () -> BookingSettings.addMinutes(Instant.MAX, 1), "Adding to Instant.MAX overflows");
        assertThrows(IllegalArgumentException.class, () -> BookingSettings.addMinutes(Instant.parse("+294276-12-31T23:59:00Z"), 1), "Adding beyond the timestamp limit fails");
    }
}
