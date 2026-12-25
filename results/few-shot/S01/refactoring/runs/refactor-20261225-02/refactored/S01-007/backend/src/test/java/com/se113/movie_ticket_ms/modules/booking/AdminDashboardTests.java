package com.se113.movie_ticket_ms.modules.booking;

import com.se113.movie_ticket_ms.modules.booking.application.AdminDashboard;
import com.se113.movie_ticket_ms.modules.booking.application.BookingReports;
import com.se113.movie_ticket_ms.modules.booking.infrastructure.AdminBookingRepository;
import com.se113.movie_ticket_ms.modules.booking.infrastructure.AdminBookingRepository.*;
import com.se113.movie_ticket_ms.modules.catalog.application.AdminCatalog;
import com.se113.movie_ticket_ms.modules.identity.application.AdminAccounts;
import com.se113.movie_ticket_ms.modules.scheduling.application.AdminScreenings;
import com.se113.movie_ticket_ms.modules.tickets.application.ReportingAdmissions;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminDashboardTests {
    final AdminBookingRepository bookings = mock(AdminBookingRepository.class);
    final AdminAccounts accounts = mock(AdminAccounts.class);
    final AdminCatalog catalog = mock(AdminCatalog.class);
    final AdminScreenings screenings = mock(AdminScreenings.class);
    final ReportingAdmissions admissions = mock(ReportingAdmissions.class);
    final BookingReports reports = mock(BookingReports.class);
    final AdminDashboard dashboard = new AdminDashboard(bookings, accounts, catalog, screenings, admissions, reports);
    final Instant now = Instant.parse("2026-10-31T18:00:00Z"); // Nov 1 in Vietnam.
    @BeforeEach void setup() {
        when(bookings.now()).thenReturn(now);
        when(admissions.byMovie(any(), any())).thenReturn(Map.of());
        when(bookings.totals(any(), any())).thenReturn(new Totals(0, BigDecimal.ZERO));
    }
    @Test void emptyDatabaseReturnsEmptyOverviewAndVietnamCalendarBoundaries() {
        var result = dashboard.overview(7);
        assertEquals(LocalDate.parse("2026-10-26"), result.from(), "Overview should start on the Vietnam calendar week boundary");
        assertEquals(LocalDate.parse("2026-11-01"), result.through(), "Overview should end on the current Vietnam date");
        assertEquals(0, result.current().bookings(), "Empty database should have no current bookings");
        assertTrue(result.topMovies().isEmpty(), "Empty database should have no top movies");
        assertTrue(result.genres().isEmpty(), "Empty database should have no genres");
        verify(bookings).totals(Instant.parse("2026-10-25T17:00:00Z"), Instant.parse("2026-11-01T17:00:00Z"));
        verify(bookings).totals(Instant.parse("2026-10-18T17:00:00Z"), Instant.parse("2026-10-25T17:00:00Z"));
    }
    @Test void acceptedAdmissionsDrivePopularityAndRecentKeepsOriginalCurrencyAndStatus() {
        UUID movie = UUID.randomUUID(), second = UUID.randomUUID(), customer = UUID.randomUUID();
        when(admissions.byMovie(any(), any())).thenReturn(Map.of(movie, 5L));
        when(bookings.recent(any(), any())).thenReturn(List.of(new Recent(UUID.randomUUID(), customer, second, now,
            3, new BigDecimal("10.00"), "USD", "HELD", null)));
        when(screenings.movieIds(any())).thenReturn(Map.of(second, movie));
        when(catalog.movies(any())).thenReturn(Map.of(movie, new AdminCatalog.Movie(movie, "Historical movie", "/poster.png", "Drama")));
        when(accounts.names(any())).thenReturn(Map.of(customer, "Alex"));
        var result = dashboard.overview(30);
        assertEquals(1, result.topMovies().size(), "One movie should appear in the ranking");
        assertEquals(5, result.topMovies().getFirst().admissions(), "Movie popularity should use accepted admissions");
        assertEquals(5, result.genres().getFirst().admissions(), "Genre popularity should use accepted admissions");
        assertEquals("Historical movie", result.recentBookings().getFirst().movie(), "Recent booking should retain the movie title");
        assertEquals("USD", result.recentBookings().getFirst().currency(), "Recent booking should retain its original currency");
        assertEquals("HELD", result.recentBookings().getFirst().status(), "Recent booking should retain its original status");
        assertEquals("Alex", result.recentBookings().getFirst().customer(), "Recent booking should resolve the customer name");
    }
    @Test void invalidPeriodDoesNotReadData() {
        assertThrows(IllegalArgumentException.class, () -> dashboard.overview(365), "Invalid overview period should be rejected");
        verifyNoInteractions(bookings, accounts, catalog, screenings, admissions, reports);
    }
}
