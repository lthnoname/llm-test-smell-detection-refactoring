package com.se113.movie_ticket_ms.modules.booking;

import com.se113.movie_ticket_ms.modules.booking.application.BookingSettings;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BookingSettingsTests {
    @Test void positiveInt32HasNoBusinessCeiling() {
        assertDoesNotThrow(() -> new BookingSettings.Values(51, 61, 181, Integer.MAX_VALUE), "Positive int32 settings should have no business ceiling");
        assertThrows(IllegalArgumentException.class, () -> new BookingSettings.Values(0, 10, 15, 180), "Zero in the first setting should be rejected");
        assertThrows(IllegalArgumentException.class, () -> new BookingSettings.Values(10, -1, 15, 180), "Negative second setting should be rejected");
    }
    @Test void durationUsesLongSecondsAndRejectsTimestampOverflow() {
        var now = Instant.parse("2026-11-19T00:00:00Z");
        assertEquals(now.plusSeconds(128849018820L), BookingSettings.addMinutes(now, Integer.MAX_VALUE), "Maximum int minutes should be converted using long seconds");
        assertThrows(IllegalArgumentException.class, () -> BookingSettings.addMinutes(Instant.MAX, 1), "Adding a minute to Instant.MAX should be rejected");
        assertThrows(IllegalArgumentException.class, () -> BookingSettings.addMinutes(Instant.parse("+294276-12-31T23:59:00Z"), 1), "Adding a minute past the timestamp limit should be rejected");
    }
}
