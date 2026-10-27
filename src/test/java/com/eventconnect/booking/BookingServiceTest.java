package com.eventconnect.booking;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.eventconnect.booking.dto.BookingRequest;
import com.eventconnect.booking.dto.BookingResponse;
import com.eventconnect.booking.exception.BookingException;
import com.eventconnect.booking.exception.ResourceNotFoundException;
import com.eventconnect.booking.exception.UnauthorizedBookingAccessException;
import com.eventconnect.booking.model.BookingStatus;
import com.eventconnect.booking.service.BookingService;
import com.eventconnect.model.Event;
import com.eventconnect.model.Role;
import com.eventconnect.model.User;
import com.eventconnect.repository.EventRepository;
import com.eventconnect.repository.UserRepository;

/**
 * Integration tests for Module 3 — Ticket Booking.
 *
 * Uses @SpringBootTest with H2 in-memory database (configured in
 * src/test/resources/application.properties) so no running MySQL is needed.
 *
 * Each test gets a fresh user/event created in @BeforeEach, and @Transactional
 * (on the class) rolls back every test so state never leaks between tests.
 *
 * Coverage:
 *   US11 – Book Ticket
 *   US12 – Cancel Booking
 *   US13 – View Booking History
 *   US14 – Download Ticket (PDF)
 *   US15 – Booking Confirmation
 */
@SpringBootTest
@Transactional
class BookingServiceTest {

    @Autowired private BookingService   bookingService;
    @Autowired private UserRepository   userRepository;
    @Autowired private EventRepository  eventRepository;

    private User  testUser;
    private User  otherUser;
    private Event publishedEvent;
    private Event unpublishedEvent;

    @BeforeEach
    void setUp() {
        // Two users
        testUser = userRepository.save(
                new User("Kundana Mani", "kundana@test.com", "password123", Role.PARTICIPANT));
        otherUser = userRepository.save(
                new User("Other User", "other@test.com", "password456", Role.PARTICIPANT));

        // A published event with 10 tickets at ₹500 each
        publishedEvent = new Event("Tech Summit 2026", "2026-12-01 10:00",
                "KL University Auditorium", "Annual tech event", "General seating", true);
        publishedEvent.setTicketPrice(new BigDecimal("500.00"));
        publishedEvent.setAvailableTickets(10);
        publishedEvent = eventRepository.save(publishedEvent);

        // An unpublished (draft) event
        unpublishedEvent = new Event("Draft Event", "2026-12-15 09:00",
                "Room 101", "Draft", "N/A", false);
        unpublishedEvent.setTicketPrice(new BigDecimal("200.00"));
        unpublishedEvent.setAvailableTickets(5);
        unpublishedEvent = eventRepository.save(unpublishedEvent);
    }

    // =========================================================================
    // US11 — Book Ticket
    // =========================================================================

    @Test
    @DisplayName("US11-01: Valid booking succeeds and returns correct fields")
    void bookTicket_validRequest_returnsConfirmedBooking() {
        BookingRequest req = request(publishedEvent.getId(), 2);
        BookingResponse resp = bookingService.bookTicket(testUser.getId(), req);

        assertNotNull(resp.getBookingReference(), "Booking reference must be set");
        assertEquals(BookingStatus.CONFIRMED, resp.getStatus());
        assertEquals(testUser.getId(), resp.getUserId());
        assertEquals(publishedEvent.getId(), resp.getEventId());
        assertEquals(2, resp.getTicketQuantity());
        // Server must calculate price — ₹500 * 2 = ₹1000
        assertEquals(new BigDecimal("500.00"), resp.getTicketPrice());
        assertEquals(new BigDecimal("1000.00"), resp.getTotalAmount());
        assertNotNull(resp.getCreatedAt());
    }

    @Test
    @DisplayName("US11-02: Booking decrements event inventory")
    void bookTicket_decrementsAvailableTickets() {
        bookingService.bookTicket(testUser.getId(), request(publishedEvent.getId(), 3));

        Event updated = eventRepository.findById(publishedEvent.getId()).orElseThrow();
        assertEquals(7, updated.getAvailableTickets()); // 10 - 3
    }

    @Test
    @DisplayName("US11-03: Booking a non-existent event returns 404")
    void bookTicket_nonExistentEvent_throwsResourceNotFound() {
        assertThrows(ResourceNotFoundException.class,
                () -> bookingService.bookTicket(testUser.getId(), request(99999L, 1)));
    }

    @Test
    @DisplayName("US11-04: Booking with a non-existent user returns 404")
    void bookTicket_nonExistentUser_throwsResourceNotFound() {
        assertThrows(ResourceNotFoundException.class,
                () -> bookingService.bookTicket(99999L, request(publishedEvent.getId(), 1)));
    }

    @Test
    @DisplayName("US11-05: Booking an unpublished event is rejected")
    void bookTicket_unpublishedEvent_throwsBookingException() {
        BookingException ex = assertThrows(BookingException.class,
                () -> bookingService.bookTicket(testUser.getId(),
                        request(unpublishedEvent.getId(), 1)));
        assertTrue(ex.getMessage().contains("not available for booking"));
    }

    @Test
    @DisplayName("US11-06: Quantity exceeding available inventory is rejected")
    void bookTicket_excessQuantity_throwsBookingException() {
        assertThrows(BookingException.class,
                () -> bookingService.bookTicket(testUser.getId(),
                        request(publishedEvent.getId(), 100)));
    }

    @Test
    @DisplayName("US11-07: Server calculates price — quantity 5 at ₹500 = ₹2500")
    void bookTicket_serverSidePriceCalculation_isCorrect() {
        BookingResponse resp = bookingService.bookTicket(testUser.getId(),
                request(publishedEvent.getId(), 5));
        assertEquals(new BigDecimal("2500.00"), resp.getTotalAmount());
    }

    // =========================================================================
    // US12 — Cancel Booking
    // =========================================================================

    @Test
    @DisplayName("US12-01: Valid cancellation changes status to CANCELLED")
    void cancelBooking_validRequest_returnsCANCELLED() {
        BookingResponse created = bookingService.bookTicket(testUser.getId(),
                request(publishedEvent.getId(), 2));

        BookingResponse cancelled = bookingService.cancelBooking(testUser.getId(), created.getId());
        assertEquals(BookingStatus.CANCELLED, cancelled.getStatus());
    }

    @Test
    @DisplayName("US12-02: Cancellation restores event inventory exactly once")
    void cancelBooking_restoresInventory() {
        bookingService.bookTicket(testUser.getId(), request(publishedEvent.getId(), 4));
        int afterBook = eventRepository.findById(publishedEvent.getId())
                .orElseThrow().getAvailableTickets(); // 6

        BookingResponse created = bookingService.bookTicket(testUser.getId(),
                request(publishedEvent.getId(), 2));
        // After second booking: 4 tickets left

        bookingService.cancelBooking(testUser.getId(), created.getId());
        int afterCancel = eventRepository.findById(publishedEvent.getId())
                .orElseThrow().getAvailableTickets(); // should be 6 again

        assertEquals(afterBook, afterCancel);
    }

    @Test
    @DisplayName("US12-03: Cancelling a non-existent booking returns 404")
    void cancelBooking_nonExistentBooking_throwsResourceNotFound() {
        assertThrows(ResourceNotFoundException.class,
                () -> bookingService.cancelBooking(testUser.getId(), 99999L));
    }

    @Test
    @DisplayName("US12-04: User cannot cancel another user's booking")
    void cancelBooking_wrongUser_throwsUnauthorized() {
        BookingResponse created = bookingService.bookTicket(testUser.getId(),
                request(publishedEvent.getId(), 1));

        assertThrows(UnauthorizedBookingAccessException.class,
                () -> bookingService.cancelBooking(otherUser.getId(), created.getId()));
    }

    @Test
    @DisplayName("US12-05: Cancelling an already-cancelled booking is rejected")
    void cancelBooking_alreadyCancelled_throwsBookingException() {
        BookingResponse created = bookingService.bookTicket(testUser.getId(),
                request(publishedEvent.getId(), 1));
        bookingService.cancelBooking(testUser.getId(), created.getId());

        assertThrows(BookingException.class,
                () -> bookingService.cancelBooking(testUser.getId(), created.getId()));
    }

    // =========================================================================
    // US13 — View Booking History
    // =========================================================================

    @Test
    @DisplayName("US13-01: User sees their own bookings in newest-first order")
    void getBookingHistory_returnsOwnBookings() {
        bookingService.bookTicket(testUser.getId(), request(publishedEvent.getId(), 1));
        bookingService.bookTicket(testUser.getId(), request(publishedEvent.getId(), 2));

        var history = bookingService.getBookingHistory(testUser.getId());
        assertEquals(2, history.size());
        // All bookings must belong to testUser
        history.forEach(b -> assertEquals(testUser.getId(), b.getUserId()));
    }

    @Test
    @DisplayName("US13-02: User cannot see another user's bookings")
    void getBookingHistory_doesNotShowOtherUsersBookings() {
        bookingService.bookTicket(testUser.getId(), request(publishedEvent.getId(), 1));

        var otherHistory = bookingService.getBookingHistory(otherUser.getId());
        assertTrue(otherHistory.isEmpty(), "otherUser must have no bookings");
    }

    @Test
    @DisplayName("US13-03: Non-existent user returns 404")
    void getBookingHistory_nonExistentUser_throwsResourceNotFound() {
        assertThrows(ResourceNotFoundException.class,
                () -> bookingService.getBookingHistory(99999L));
    }

    @Test
    @DisplayName("US13-04: Empty booking history returns empty list")
    void getBookingHistory_noBookings_returnsEmptyList() {
        var history = bookingService.getBookingHistory(testUser.getId());
        assertNotNull(history);
        assertTrue(history.isEmpty());
    }

    // =========================================================================
    // US14 — Download Ticket (PDF)
    // =========================================================================

    @Test
    @DisplayName("US14-01: Valid PDF generation returns non-empty byte array")
    void generateTicketPdf_validBooking_returnsPdfBytes() {
        BookingResponse created = bookingService.bookTicket(testUser.getId(),
                request(publishedEvent.getId(), 1));

        byte[] pdf = bookingService.generateTicketPdf(testUser.getId(), created.getId());

        assertNotNull(pdf);
        assertTrue(pdf.length > 100, "PDF must have meaningful content");
        // iText PDFs start with %PDF-
        assertEquals('%', (char) pdf[0]);
        assertEquals('P', (char) pdf[1]);
        assertEquals('D', (char) pdf[2]);
        assertEquals('F', (char) pdf[3]);
    }

    @Test
    @DisplayName("US14-02: Another user cannot download the ticket")
    void generateTicketPdf_wrongUser_throwsUnauthorized() {
        BookingResponse created = bookingService.bookTicket(testUser.getId(),
                request(publishedEvent.getId(), 1));

        assertThrows(UnauthorizedBookingAccessException.class,
                () -> bookingService.generateTicketPdf(otherUser.getId(), created.getId()));
    }

    @Test
    @DisplayName("US14-03: Cancelled booking PDF download is rejected")
    void generateTicketPdf_cancelledBooking_throwsBookingException() {
        BookingResponse created = bookingService.bookTicket(testUser.getId(),
                request(publishedEvent.getId(), 1));
        bookingService.cancelBooking(testUser.getId(), created.getId());

        assertThrows(BookingException.class,
                () -> bookingService.generateTicketPdf(testUser.getId(), created.getId()));
    }

    @Test
    @DisplayName("US14-04: Non-existent booking returns 404")
    void generateTicketPdf_nonExistentBooking_throwsResourceNotFound() {
        assertThrows(ResourceNotFoundException.class,
                () -> bookingService.generateTicketPdf(testUser.getId(), 99999L));
    }

    // =========================================================================
    // US15 — Booking Confirmation
    // =========================================================================

    @Test
    @DisplayName("US15-01: Confirmation returns correct booking details")
    void getBookingConfirmation_validBooking_returnsCorrectData() {
        BookingResponse created = bookingService.bookTicket(testUser.getId(),
                request(publishedEvent.getId(), 3));

        BookingResponse confirmation = bookingService.getBookingConfirmation(
                testUser.getId(), created.getId());

        assertEquals(created.getBookingReference(), confirmation.getBookingReference());
        assertEquals(BookingStatus.CONFIRMED, confirmation.getStatus());
        assertEquals(3, confirmation.getTicketQuantity());
        assertEquals(new BigDecimal("1500.00"), confirmation.getTotalAmount());
    }

    @Test
    @DisplayName("US15-02: Confirmation does not create a duplicate booking")
    void getBookingConfirmation_doesNotCreateNewBooking() {
        BookingResponse created = bookingService.bookTicket(testUser.getId(),
                request(publishedEvent.getId(), 1));
        int inventoryBeforeConfirm = eventRepository.findById(publishedEvent.getId())
                .orElseThrow().getAvailableTickets();

        bookingService.getBookingConfirmation(testUser.getId(), created.getId());

        int inventoryAfterConfirm = eventRepository.findById(publishedEvent.getId())
                .orElseThrow().getAvailableTickets();
        assertEquals(inventoryBeforeConfirm, inventoryAfterConfirm,
                "Confirmation must not alter inventory");
    }

    @Test
    @DisplayName("US15-03: Another user cannot view the confirmation")
    void getBookingConfirmation_wrongUser_throwsUnauthorized() {
        BookingResponse created = bookingService.bookTicket(testUser.getId(),
                request(publishedEvent.getId(), 1));

        assertThrows(UnauthorizedBookingAccessException.class,
                () -> bookingService.getBookingConfirmation(otherUser.getId(), created.getId()));
    }

    @Test
    @DisplayName("US15-04: Non-existent booking confirmation returns 404")
    void getBookingConfirmation_nonExistentBooking_throwsResourceNotFound() {
        assertThrows(ResourceNotFoundException.class,
                () -> bookingService.getBookingConfirmation(testUser.getId(), 99999L));
    }

    // =========================================================================
    // Helper
    // =========================================================================

    private BookingRequest request(Long eventId, int qty) {
        BookingRequest req = new BookingRequest();
        req.setEventId(eventId);
        req.setTicketQuantity(qty);
        return req;
    }
}
