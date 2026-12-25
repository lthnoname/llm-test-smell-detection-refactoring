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
    final CustomerBookings bookings = mock(CustomerBookings.class);
    final TicketScreenings screenings = mock(TicketScreenings.class);
    final TicketVenues venues = mock(TicketVenues.class);
    final CustomerTicketRepository repository = mock(CustomerTicketRepository.class);
    final TicketQrTokens qr = mock(TicketQrTokens.class);
    final MyTickets service = new MyTickets(bookings, screenings, venues, repository, qr);
    final UUID customer = UUID.randomUUID(), booking = UUID.randomUUID(), showtime = UUID.randomUUID(), hall = UUID.randomUUID();
    final Instant starts = Instant.parse("2026-10-20T12:00:00Z");
    @BeforeEach void setup() {
        when(bookings.confirmed(customer)).thenReturn(List.of(new CustomerBookings.Purchase(booking, showtime, 5)));
        when(screenings.get(showtime)).thenReturn(new TicketScreenings.Screening(hall, starts));
        when(venues.forHall(hall)).thenReturn(new TicketVenues.AdmissionWindow(30, 15));
        when(repository.now()).thenReturn(starts);
        stored(0);
    }
    void stored(int admitted) {
        when(repository.forBooking(booking)).thenReturn(Optional.of(new CustomerTicketRepository.StoredTicket(
            UUID.randomUUID(), booking, "Original customer name", "{}", admitted, 0, 0, 5 - admitted,
            admitted == 5 ? "USED" : admitted == 0 ? "VALID" : "PARTIALLY_USED", new byte[0], "v1", "hash")));
    }
    @Test void partialCheckInStaysUsableAndClosingBoundaryIsInclusive() {
        stored(3);
        when(repository.now()).thenReturn(starts.plusSeconds(15 * 60));
        var ticket = service.forCustomer(customer).tickets().getFirst();
        assertEquals("PARTIALLY_USED", ticket.status(), "Partially admitted ticket must remain usable");
        assertEquals(2, ticket.remainingAdmissions(), "Two admissions must remain after three check-ins");
        assertEquals(starts.minusSeconds(30 * 60), ticket.checkInOpensAt(), "Check-in must open 30 minutes before the screening");
        when(repository.now()).thenReturn(starts.plusSeconds(15 * 60 + 1));
        assertEquals("EXPIRED", service.forCustomer(customer).tickets().getFirst().status(), "Ticket must expire after the closing boundary");
    }
    @Test void fullyAdmittedTicketIsUsed() {
        stored(5);
        var ticket = service.forCustomer(customer).tickets().getFirst();
        assertEquals("USED", ticket.status(), "Fully admitted ticket must be used");
        assertEquals(0, ticket.remainingAdmissions(), "Fully admitted ticket must have no remaining admissions");
    }
    @Test void historyUsesInclusiveShowtimeCutoff() {
        when(repository.now()).thenReturn(starts.minus(60, ChronoUnit.DAYS), starts.plus(30, ChronoUnit.DAYS),
            starts.plus(30, ChronoUnit.DAYS).plusNanos(1));
        assertEquals(1, service.forCustomer(customer).tickets().size(), "Ticket must be included before the screening");
        assertEquals(1, service.forCustomer(customer).tickets().size(), "Ticket must be included at the history cutoff");
        assertTrue(service.forCustomer(customer).tickets().isEmpty(), "Ticket must be excluded after the history cutoff");
    }
    @Test void pendingRefundDoesNotTurnAZeroAllowanceIntoUsed() {
        when(repository.forBooking(booking)).thenReturn(Optional.of(new CustomerTicketRepository.StoredTicket(
            UUID.randomUUID(), booking, "Original customer name", "{}", 3, 0, 2, 0, "AWAITING_REFUND",
            new byte[0], "v1", "hash")));
        when(qr.recover(any(), eq("v1"), eq("hash"))).thenReturn("original-qr");
        var ticket = service.forCustomer(customer).tickets().getFirst();
        assertEquals("AWAITING_REFUND", ticket.status(), "Pending refund must retain its status");
        assertEquals(2, ticket.blockedCount(), "Pending refund must retain the blocked count");
        assertEquals(0, ticket.remainingAdmissions(), "Pending refund must have no remaining admissions");
        assertEquals("original-qr", ticket.qrToken(), "Original QR token must be retained");
    }
    @Test void openCinemaWindowCanExtendBeyondRecentHistoryCutoff() {
        when(venues.forHall(hall)).thenReturn(new TicketVenues.AdmissionWindow(30, 31 * 24 * 60));
        when(repository.now()).thenReturn(starts.plus(31, ChronoUnit.DAYS), starts.plus(31, ChronoUnit.DAYS).plusNanos(1));
        assertEquals(1, service.forCustomer(customer).tickets().size(), "Ticket must remain visible at the extended closing boundary");
        assertTrue(service.forCustomer(customer).tickets().isEmpty(), "Ticket must be excluded after the extended closing boundary");
    }
    @Test void emptyConfirmedBookingsDoNotReadOtherCustomersTickets() {
        when(bookings.confirmed(customer)).thenReturn(List.of());
        assertTrue(service.forCustomer(customer).tickets().isEmpty(), "No tickets should be returned without confirmed bookings");
        verify(repository, never()).forBooking(any());
    }
}
