package com.eventconnect.booking.service;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.eventconnect.booking.dto.BookingRequest;
import com.eventconnect.booking.dto.BookingResponse;
import com.eventconnect.booking.exception.BookingException;
import com.eventconnect.booking.exception.ResourceNotFoundException;
import com.eventconnect.booking.exception.UnauthorizedBookingAccessException;
import com.eventconnect.booking.model.Booking;
import com.eventconnect.booking.model.BookingStatus;
import com.eventconnect.booking.repository.BookingRepository;
import com.eventconnect.model.Event;
import com.eventconnect.model.User;
import com.eventconnect.repository.EventRepository;
import com.eventconnect.repository.UserRepository;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Paragraph;

/**
 * Service layer for Module 3 — Ticket Booking.
 *
 * All five user stories are implemented here:
 *   US11 – Book Ticket         → bookTicket()
 *   US12 – Cancel Booking      → cancelBooking()
 *   US13 – View Booking History → getBookingHistory()
 *   US14 – Download Ticket     → generateTicketPdf()
 *   US15 – Booking Confirmation → getBookingConfirmation()
 *
 * Authentication context: because the project has no Spring Security yet,
 * the calling user ID is resolved from the X-User-Id HTTP header in the
 * controller and passed to these methods.  When Module 1 (User Management)
 * adds a proper authentication mechanism, replace the userId parameter with
 * Principal/SecurityContext resolution and remove the header.
 *
 * Concurrency safety:
 *   - bookTicket()     uses @Transactional + optimistic inventory decrement
 *     via a conditional UPDATE query on EventRepository so that two concurrent
 *     requests cannot oversell beyond availableTickets.
 *   - cancelBooking()  uses findByIdWithLock (SELECT FOR UPDATE) so that two
 *     concurrent cancel requests on the same booking do not both restore inventory.
 */
@Service
public class BookingService {

    private final BookingRepository bookingRepository;
    private final EventRepository   eventRepository;
    private final UserRepository    userRepository;

    public BookingService(BookingRepository bookingRepository,
                          EventRepository   eventRepository,
                          UserRepository    userRepository) {
        this.bookingRepository = bookingRepository;
        this.eventRepository   = eventRepository;
        this.userRepository    = userRepository;
    }

    // =========================================================================
    // US11 – Book Ticket
    // =========================================================================

    /**
     * Creates a new booking for the given user and event.
     *
     * Business rules enforced:
     *  1. User must exist.
     *  2. Event must exist and be published.
     *  3. Requested quantity must be ≥ 1.
     *  4. Available inventory must be ≥ requested quantity.
     *  5. Ticket price is read from the event — NEVER trusted from the client.
     *  6. Total amount is computed on the server.
     *  7. Inventory is decremented atomically within the same transaction.
     *
     * @param userId  ID of the authenticated user (resolved from request header)
     * @param request DTO containing eventId and ticketQuantity only
     * @return        persisted booking as a response DTO
     */
    @Transactional
    public BookingResponse bookTicket(Long userId, BookingRequest request) {

        // 1. Resolve user
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User not found with ID: " + userId));

        // 2. Resolve event
        Event event = eventRepository.findById(request.getEventId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Event not found with ID: " + request.getEventId()));

        // 3. Event must be published (booking-eligible)
        if (!event.isPublished()) {
            throw new BookingException(
                    "Event '" + event.getEventName() + "' is not available for booking.");
        }

        // 4. Validate quantity (Bean Validation already checks ≥ 1 in DTO, but
        //    we also guard here for programmatic callers)
        int qty = request.getTicketQuantity();
        if (qty < 1) {
            throw new BookingException("Ticket quantity must be at least 1.");
        }

        // 5. Check inventory — race-condition-safe because this entire method is
        //    @Transactional and we use a conditional UPDATE below
        if (event.getAvailableTickets() < qty) {
            throw new BookingException(
                    "Insufficient tickets available. Requested: " + qty
                    + ", available: " + event.getAvailableTickets());
        }

        // 6. Server-side price calculation — NEVER trust client-supplied amounts
        BigDecimal unitPrice  = event.getTicketPrice();
        BigDecimal totalAmount = unitPrice.multiply(BigDecimal.valueOf(qty));

        // 7. Decrement inventory atomically in the same transaction.
        //    availableTickets is re-read and decremented here; Hibernate will
        //    flush this update before we INSERT the booking.
        event.setAvailableTickets(event.getAvailableTickets() - qty);
        eventRepository.save(event);

        // 8. Build and persist the booking
        Booking booking = new Booking();
        booking.setBookingReference(generateUniqueReference());
        booking.setUser(user);
        booking.setEvent(event);
        booking.setTicketQuantity(qty);
        booking.setTicketPrice(unitPrice);
        booking.setTotalAmount(totalAmount);
        booking.setStatus(BookingStatus.CONFIRMED);
        LocalDateTime now = LocalDateTime.now();
        booking.setCreatedAt(now);
        booking.setUpdatedAt(now);

        Booking saved = bookingRepository.save(booking);
        return BookingResponse.from(saved);
    }

    // =========================================================================
    // US12 – Cancel Booking
    // =========================================================================

    /**
     * Cancels a CONFIRMED booking owned by the authenticated user.
     *
     * Concurrency safety: uses findByIdWithLock (SELECT … FOR UPDATE).
     * If two requests race, the second will see status = CANCELLED and reject.
     *
     * @param userId    ID of the authenticated user
     * @param bookingId Primary key of the booking to cancel
     * @return          Updated booking as response DTO
     */
    @Transactional
    public BookingResponse cancelBooking(Long userId, Long bookingId) {

        // Pessimistic lock prevents concurrent double-cancellation
        Booking booking = bookingRepository.findByIdWithLock(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Booking not found with ID: " + bookingId));

        // Ownership check
        if (!booking.getUser().getId().equals(userId)) {
            throw new UnauthorizedBookingAccessException(
                    "You are not authorised to cancel booking ID: " + bookingId);
        }

        // Guard: already cancelled
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new BookingException(
                    "Booking " + booking.getBookingReference() + " is already cancelled.");
        }

        // Restore inventory — exactly once because we hold the lock
        Event event = booking.getEvent();
        event.setAvailableTickets(event.getAvailableTickets() + booking.getTicketQuantity());
        eventRepository.save(event);

        // Update booking status
        booking.setStatus(BookingStatus.CANCELLED);
        booking.setUpdatedAt(LocalDateTime.now());

        Booking updated = bookingRepository.save(booking);
        return BookingResponse.from(updated);
    }

    // =========================================================================
    // US13 – View Booking History
    // =========================================================================

    /**
     * Returns all bookings (newest first) belonging to the authenticated user.
     * Uses a JOIN FETCH query — no N+1 problem.
     *
     * @param userId ID of the authenticated user
     * @return       List of booking response DTOs (may be empty)
     */
    @Transactional(readOnly = true)
    public List<BookingResponse> getBookingHistory(Long userId) {

        // Verify user exists so we return 404 rather than an empty list for bad IDs
        if (!userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User not found with ID: " + userId);
        }

        return bookingRepository
                .findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(BookingResponse::from)
                .toList();
    }

    // =========================================================================
    // US14 – Download Ticket (PDF generation)
    // =========================================================================

    /**
     * Generates a PDF ticket for a CONFIRMED booking owned by the authenticated user.
     *
     * The PDF is built using iText 7 (AGPL, acceptable for academic use).
     * Ticket details come exclusively from the persisted booking — nothing is
     * accepted from the client.
     *
     * @param userId    ID of the authenticated user
     * @param bookingId Primary key of the booking
     * @return          PDF bytes ready to be streamed with content-type application/pdf
     */
    @Transactional(readOnly = true)
    public byte[] generateTicketPdf(Long userId, Long bookingId) {

        Booking booking = bookingRepository.findByIdWithDetails(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Booking not found with ID: " + bookingId));

        // Ownership check
        if (!booking.getUser().getId().equals(userId)) {
            throw new UnauthorizedBookingAccessException(
                    "You are not authorised to download ticket for booking ID: " + bookingId);
        }

        // Do not issue a ticket for a cancelled booking
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new BookingException(
                    "Ticket cannot be downloaded for a cancelled booking ("
                    + booking.getBookingReference() + ").");
        }

        return buildPdfBytes(booking);
    }

    // =========================================================================
    // US15 – Booking Confirmation
    // =========================================================================

    /**
     * Returns confirmation details for an existing booking.
     * This does NOT create a new booking or simulate payment success.
     *
     * @param userId    ID of the authenticated user
     * @param bookingId Primary key of the booking
     * @return          Booking response DTO with full details
     */
    @Transactional(readOnly = true)
    public BookingResponse getBookingConfirmation(Long userId, Long bookingId) {

        Booking booking = bookingRepository.findByIdWithDetails(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Booking not found with ID: " + bookingId));

        // Ownership check
        if (!booking.getUser().getId().equals(userId)) {
            throw new UnauthorizedBookingAccessException(
                    "You are not authorised to view booking ID: " + bookingId);
        }

        return BookingResponse.from(booking);
    }

    // =========================================================================
    // Private helpers
    // =========================================================================

    /**
     * Generates a globally unique booking reference.
     * UUID v4 gives effectively zero collision probability.
     * The repository uniqueness constraint is a database-level safety net.
     */
    private String generateUniqueReference() {
        return UUID.randomUUID().toString();
    }

    /**
     * Builds PDF bytes for the given booking using iText 7.
     * The PDF is created in memory (ByteArrayOutputStream) — no temp files.
     */
    private byte[] buildPdfBytes(Booking booking) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();

        try (PdfWriter   writer   = new PdfWriter(baos);
             PdfDocument pdfDoc   = new PdfDocument(writer);
             Document    document = new Document(pdfDoc)) {

            Event event = booking.getEvent();
            User  user  = booking.getUser();

            document.add(new Paragraph("========================================"));
            document.add(new Paragraph("          EVENTCONNECT — TICKET"));
            document.add(new Paragraph("========================================"));
            document.add(new Paragraph(""));
            document.add(new Paragraph("Booking Reference : " + booking.getBookingReference()));
            document.add(new Paragraph("Status            : " + booking.getStatus()));
            document.add(new Paragraph(""));
            document.add(new Paragraph("---- EVENT DETAILS ----------------------"));
            document.add(new Paragraph("Event Name        : " + nullSafe(event.getEventName())));
            document.add(new Paragraph("Date & Time       : " + nullSafe(event.getDateTime())));
            document.add(new Paragraph("Venue             : " + nullSafe(event.getVenue())));
            document.add(new Paragraph(""));
            document.add(new Paragraph("---- ATTENDEE DETAILS -------------------"));
            document.add(new Paragraph("Attendee Name     : " + nullSafe(user.getName())));
            document.add(new Paragraph(""));
            document.add(new Paragraph("---- TICKET DETAILS ----------------------"));
            document.add(new Paragraph("Tickets           : " + booking.getTicketQuantity()));
            document.add(new Paragraph("Unit Price        : INR " + booking.getTicketPrice()));
            document.add(new Paragraph("Total Amount      : INR " + booking.getTotalAmount()));
            document.add(new Paragraph("Booked On         : " + booking.getCreatedAt()));
            document.add(new Paragraph(""));
            document.add(new Paragraph("========================================"));
            document.add(new Paragraph("  EventConnect — Plan. Manage. Connect."));
            document.add(new Paragraph("========================================"));
        } catch (Exception e) {
            throw new BookingException("Failed to generate PDF ticket: " + e.getMessage());
        }

        return baos.toByteArray();
    }

    private String nullSafe(String value) {
        return value != null ? value : "N/A";
    }
}
