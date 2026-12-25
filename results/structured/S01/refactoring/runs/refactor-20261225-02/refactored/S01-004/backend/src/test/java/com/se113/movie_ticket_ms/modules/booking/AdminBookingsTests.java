package com.se113.movie_ticket_ms.modules.booking;

import com.se113.movie_ticket_ms.modules.booking.application.AdminBookings;
import com.se113.movie_ticket_ms.modules.booking.infrastructure.AdminBookingRepository;
import com.se113.movie_ticket_ms.modules.catalog.application.AdminCatalog;
import com.se113.movie_ticket_ms.modules.identity.application.AdminAccounts;
import com.se113.movie_ticket_ms.modules.scheduling.application.AdminScreenings;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminBookingsTests {
    final AdminBookingRepository bookings = mock(AdminBookingRepository.class);
    final AdminAccounts accounts = mock(AdminAccounts.class);
    final AdminCatalog catalog = mock(AdminCatalog.class);
    final AdminScreenings screenings = mock(AdminScreenings.class);
    final AdminBookings service = new AdminBookings(bookings, accounts, catalog, screenings);
    private static final int PAGE_SIZE = 25;
    private static final int BOOKING_TICKET_COUNT = 2;
    private static final int TOTAL_BOOKINGS = 80;
    private static final int INVALID_NEGATIVE_PAGE = -1;
    private static final int EXCESSIVE_PAGE_SIZE = 101;
    @Test void listIncludesOldUnconfirmedBookingsWithOriginalMoneyAndAllPages() {
        UUID customer = UUID.randomUUID(), showtime = UUID.randomUUID(), movie = UUID.randomUUID(),booking=UUID.randomUUID();
        var old = Instant.parse("2024-01-01T00:00:00Z");
        when(bookings.list(PAGE_SIZE, PAGE_SIZE)).thenReturn(List.of(new AdminBookingRepository.Recent(booking, customer, showtime,
            old, BOOKING_TICKET_COUNT, new BigDecimal("12.50"), "USD", "CANCELLED", null)));
        when(bookings.count()).thenReturn((long) TOTAL_BOOKINGS);
        when(accounts.names(any())).thenReturn(Map.of(customer, "Customer"));
        when(bookings.capturedVersions(any())).thenReturn(Map.of(booking,1L));
        when(screenings.movieIdsAtRevision(any())).thenReturn(Map.of(new AdminScreenings.Revision(showtime,1), movie));
        when(catalog.movies(any())).thenReturn(Map.of(movie, new AdminCatalog.Movie(movie, "Archived movie", "", "Drama")));
        var result = service.list(1, PAGE_SIZE);
        assertEquals(TOTAL_BOOKINGS, result.total());
        assertEquals("CANCELLED", result.items().getFirst().status());
        assertEquals("USD", result.items().getFirst().currency());
        assertEquals(new BigDecimal("12.50"), result.items().getFirst().amount());
        assertEquals(old, result.items().getFirst().createdAt());
        assertEquals("Archived movie", result.items().getFirst().movie());
        verify(bookings).list(PAGE_SIZE, PAGE_SIZE);
        verify(bookings, never()).recent(any(), any());
    }
    @Test void invalidPagesDoNotReadRepositories() {
        assertThrows(IllegalArgumentException.class, () -> service.list(INVALID_NEGATIVE_PAGE, PAGE_SIZE));
        assertThrows(IllegalArgumentException.class, () -> service.list(0, 0));
        assertThrows(IllegalArgumentException.class, () -> service.list(0, EXCESSIVE_PAGE_SIZE));
        verifyNoInteractions(bookings, accounts, catalog, screenings);
    }
}
