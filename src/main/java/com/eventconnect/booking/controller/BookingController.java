package com.eventconnect.booking.controller;

import java.util.List;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.eventconnect.booking.dto.BookingRequest;
import com.eventconnect.booking.dto.BookingResponse;
import com.eventconnect.booking.service.BookingService;

import jakarta.validation.Valid;

/**
 * REST controller for Module 3 — Ticket Booking.
 *
 * Base path: /api/bookings
 *
 * Authentication:
 *   Because the project currently has no Spring Security, the authenticated
 *   user is identified by the X-User-Id HTTP request header.  Every endpoint
 *   requires this header.
 *
 *   INTEGRATION NOTE for Module 1 (User Management):
 *   When Spring Security and JWT/session-based authentication are added, replace
 *   the @RequestHeader("X-User-Id") Long userId parameter with:
 *       @AuthenticationPrincipal UserDetails principal
 *   and resolve the user ID from the principal.  Remove the header entirely.
 *
 * Endpoints:
 *   POST   /api/bookings                        — US11 Book Ticket
 *   GET    /api/bookings                        — US13 View Booking History
 *   POST   /api/bookings/{bookingId}/cancel     — US12 Cancel Booking
 *   GET    /api/bookings/{bookingId}/ticket     — US14 Download Ticket (PDF)
 *   GET    /api/bookings/{bookingId}/confirmation — US15 Booking Confirmation
 */
@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    // =========================================================================
    // US11 — Book Ticket
    // =========================================================================

    /**
     * POST /api/bookings
     * Creates a new ticket booking for the authenticated user.
     *
     * Request headers:
     *   X-User-Id: <userId>     (temporary; replace with Security context later)
     *
     * Request body:
     *   { "eventId": 1, "ticketQuantity": 2 }
     *
     * Response 201: BookingResponse
     * Response 400: validation failure, business rule violation
     * Response 404: event or user not found
     */
    @PostMapping
    public ResponseEntity<BookingResponse> bookTicket(
            @RequestHeader("X-User-Id") Long userId,
            @Valid @RequestBody BookingRequest request) {

        BookingResponse response = bookingService.bookTicket(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // =========================================================================
    // US12 — Cancel Booking
    // =========================================================================

    /**
     * POST /api/bookings/{bookingId}/cancel
     * Cancels a CONFIRMED booking that belongs to the authenticated user.
     *
     * Response 200: updated BookingResponse (status = CANCELLED)
     * Response 400: booking is already cancelled
     * Response 403: booking belongs to a different user
     * Response 404: booking not found
     */
    @PostMapping("/{bookingId}/cancel")
    public ResponseEntity<BookingResponse> cancelBooking(
            @RequestHeader("X-User-Id") Long userId,
            @PathVariable Long bookingId) {

        BookingResponse response = bookingService.cancelBooking(userId, bookingId);
        return ResponseEntity.ok(response);
    }

    // =========================================================================
    // US13 — View Booking History
    // =========================================================================

    /**
     * GET /api/bookings
     * Returns all bookings belonging to the authenticated user, newest first.
     *
     * Response 200: List<BookingResponse> (may be empty)
     * Response 404: user not found
     */
    @GetMapping
    public ResponseEntity<List<BookingResponse>> getBookingHistory(
            @RequestHeader("X-User-Id") Long userId) {

        List<BookingResponse> history = bookingService.getBookingHistory(userId);
        return ResponseEntity.ok(history);
    }

    // =========================================================================
    // US14 — Download Ticket (PDF)
    // =========================================================================

    /**
     * GET /api/bookings/{bookingId}/ticket
     * Generates and returns a PDF ticket for a CONFIRMED booking.
     *
     * Response 200: application/pdf (binary)
     *   Content-Disposition: attachment; filename="ticket-<reference>.pdf"
     * Response 400: booking is cancelled
     * Response 403: booking belongs to a different user
     * Response 404: booking not found
     */
    @GetMapping("/{bookingId}/ticket")
    public ResponseEntity<byte[]> downloadTicket(
            @RequestHeader("X-User-Id") Long userId,
            @PathVariable Long bookingId) {

        // Get the booking reference for the filename before generating PDF
        BookingResponse confirmation = bookingService.getBookingConfirmation(userId, bookingId);
        byte[] pdfBytes = bookingService.generateTicketPdf(userId, bookingId);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("ticket-" + confirmation.getBookingReference() + ".pdf")
                .build());
        headers.setContentLength(pdfBytes.length);

        return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
    }

    // =========================================================================
    // US15 — Booking Confirmation
    // =========================================================================

    /**
     * GET /api/bookings/{bookingId}/confirmation
     * Returns the confirmation details for an existing booking.
     * Does NOT create a booking or simulate payment.
     *
     * Response 200: BookingResponse
     * Response 403: booking belongs to a different user
     * Response 404: booking not found
     */
    @GetMapping("/{bookingId}/confirmation")
    public ResponseEntity<BookingResponse> getBookingConfirmation(
            @RequestHeader("X-User-Id") Long userId,
            @PathVariable Long bookingId) {

        BookingResponse response = bookingService.getBookingConfirmation(userId, bookingId);
        return ResponseEntity.ok(response);
    }
}
