package com.se113.movie_ticket_ms.modules.tickets;

import com.se113.movie_ticket_ms.modules.booking.application.CustomerBookings;
import com.se113.movie_ticket_ms.modules.scheduling.application.TicketScreenings;
import com.se113.movie_ticket_ms.modules.venue.application.TicketVenues;
import com.se113.movie_ticket_ms.modules.tickets.application.MyTickets;
import com.se113.movie_ticket_ms.modules.tickets.infrastructure.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MyTicketsTests {
    private static final int PURCHASED_ADMISSIONS = 5;
    private static final int PARTIALLY_ADMITTED = 3;
    private static final int REMAINING_AFTER_PARTIAL = PURCHASED_ADMISSIONS - PARTIALLY_ADMITTED;
    private static final int OPEN_MINUTES_BEFORE_START = 30;
    private static final int CLOSE_MINUTES_AFTER_START = 15;
    private static final int SECONDS_PER_MINUTE = 60;
    private static final int MINUTES_PER_DAY = 24 * SECONDS_PER_MINUTE;
    private static final int HISTORY_DAYS = 30;
    private static final int EXTENDED_WINDOW_DAYS = 31;
    private static final int FUTURE_SHOWTIME_DAYS = 60;
    final CustomerBookings bookings = mock(CustomerBookings.class);
    final TicketScreenings screenings = mock(TicketScreenings.class);
    final TicketVenues venues = mock(TicketVenues.class);
    final CustomerTicketRepository repository = mock(CustomerTicketRepository.class);
    final TicketQrTokens qr = mock(TicketQrTokens.class);
    final MyTickets service = new MyTickets(bookings, screenings, venues, repository, qr);
    final UUID customer = UUID.randomUUID(), booking = UUID.randomUUID(), showtime = UUID.randomUUID(), hall = UUID.randomUUID();
    final Instant starts = Instant.parse("2026-10-20T12:00:00Z");
    @BeforeEach void setup() {
        when(bookings.confirmed(customer)).thenReturn(List.of(new CustomerBookings.Purchase(booking, showtime, PURCHASED_ADMISSIONS)));
        when(screenings.get(showtime)).thenReturn(new TicketScreenings.Screening(hall, starts));
        when(venues.forHall(hall)).thenReturn(new TicketVenues.AdmissionWindow(OPEN_MINUTES_BEFORE_START, CLOSE_MINUTES_AFTER_START));
        when(repository.now()).thenReturn(starts);
        stored(0);
    }
    void stored(int admitted) {
        when(repository.forBooking(booking)).thenReturn(Optional.of(new CustomerTicketRepository.StoredTicket(
            UUID.randomUUID(), booking, "Original customer name", "{}", admitted, 0, 0, PURCHASED_ADMISSIONS - admitted,
            admitted == PURCHASED_ADMISSIONS ? "USED" : admitted == 0 ? "VALID" : "PARTIALLY_USED", new byte[0], "v1", "hash")));
    }
    @Test void partialCheckInStaysUsableAndClosingBoundaryIsInclusive() {
        stored(PARTIALLY_ADMITTED);
        when(repository.now()).thenReturn(starts.plusSeconds(CLOSE_MINUTES_AFTER_START * SECONDS_PER_MINUTE));
        var ticket = service.forCustomer(customer).tickets().getFirst();
        assertEquals("PARTIALLY_USED", ticket.status());
        assertEquals(REMAINING_AFTER_PARTIAL, ticket.remainingAdmissions());
        assertEquals(starts.minusSeconds(OPEN_MINUTES_BEFORE_START * SECONDS_PER_MINUTE), ticket.checkInOpensAt());
        when(repository.now()).thenReturn(starts.plusSeconds(CLOSE_MINUTES_AFTER_START * SECONDS_PER_MINUTE + 1));
        assertEquals("EXPIRED", service.forCustomer(customer).tickets().getFirst().status());
    }
    @Test void fullyAdmittedTicketIsUsed() {
        stored(PURCHASED_ADMISSIONS);
        var ticket = service.forCustomer(customer).tickets().getFirst();
        assertEquals("USED", ticket.status());
        assertEquals(0, ticket.remainingAdmissions());
    }
    @Test void historyUsesInclusiveShowtimeCutoff() {
        when(repository.now()).thenReturn(starts.minus(FUTURE_SHOWTIME_DAYS, ChronoUnit.DAYS), starts.plus(HISTORY_DAYS, ChronoUnit.DAYS),
            starts.plus(HISTORY_DAYS, ChronoUnit.DAYS).plusNanos(1));
        assertEquals(1, service.forCustomer(customer).tickets().size());
        assertEquals(1, service.forCustomer(customer).tickets().size());
        assertTrue(service.forCustomer(customer).tickets().isEmpty());
    }
    @Test void pendingRefundDoesNotTurnAZeroAllowanceIntoUsed() {
        when(repository.forBooking(booking)).thenReturn(Optional.of(new CustomerTicketRepository.StoredTicket(
            UUID.randomUUID(), booking, "Original customer name", "{}", PARTIALLY_ADMITTED, 0, REMAINING_AFTER_PARTIAL, 0, "AWAITING_REFUND",
            new byte[0], "v1", "hash")));
        when(qr.recover(any(), eq("v1"), eq("hash"))).thenReturn("original-qr");
        var ticket = service.forCustomer(customer).tickets().getFirst();
        assertEquals("AWAITING_REFUND", ticket.status());
        assertEquals(REMAINING_AFTER_PARTIAL, ticket.blockedCount());
        assertEquals(0, ticket.remainingAdmissions());
        assertEquals("original-qr", ticket.qrToken());
    }
    @Test void openCinemaWindowCanExtendBeyondRecentHistoryCutoff() {
        when(venues.forHall(hall)).thenReturn(new TicketVenues.AdmissionWindow(OPEN_MINUTES_BEFORE_START, EXTENDED_WINDOW_DAYS * MINUTES_PER_DAY));
        when(repository.now()).thenReturn(starts.plus(EXTENDED_WINDOW_DAYS, ChronoUnit.DAYS), starts.plus(EXTENDED_WINDOW_DAYS, ChronoUnit.DAYS).plusNanos(1));
        assertEquals(1, service.forCustomer(customer).tickets().size());
        assertTrue(service.forCustomer(customer).tickets().isEmpty());
    }
    @Test void emptyConfirmedBookingsDoNotReadOtherCustomersTickets() {
        when(bookings.confirmed(customer)).thenReturn(List.of());
        assertTrue(service.forCustomer(customer).tickets().isEmpty());
        verify(repository, never()).forBooking(any());
    }
}
