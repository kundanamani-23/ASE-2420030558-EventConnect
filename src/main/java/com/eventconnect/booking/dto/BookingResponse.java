package com.eventconnect.booking.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.eventconnect.booking.model.Booking;
import com.eventconnect.booking.model.BookingStatus;

/**
 * Read-only response DTO for booking operations.
 *
 * Serialises only the fields needed by clients.
 * Lazy-loaded associations (User, Event) are accessed here — this DTO must be
 * constructed inside an active transaction or after eagerly fetching them.
 */
public class BookingResponse {

    private Long id;
    private String bookingReference;
    private Long userId;
    private String userName;
    private Long eventId;
    private String eventName;
    private String eventDateTime;
    private String eventVenue;
    private int ticketQuantity;
    private BigDecimal ticketPrice;
    private BigDecimal totalAmount;
    private BookingStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** Build a response DTO from the persisted Booking entity. */
    public static BookingResponse from(Booking b) {
        BookingResponse r = new BookingResponse();
        r.id              = b.getId();
        r.bookingReference = b.getBookingReference();
        r.userId          = b.getUser().getId();
        r.userName        = b.getUser().getName();
        r.eventId         = b.getEvent().getId();
        r.eventName       = b.getEvent().getEventName();
        r.eventDateTime   = b.getEvent().getDateTime();
        r.eventVenue      = b.getEvent().getVenue();
        r.ticketQuantity  = b.getTicketQuantity();
        r.ticketPrice     = b.getTicketPrice();
        r.totalAmount     = b.getTotalAmount();
        r.status          = b.getStatus();
        r.createdAt       = b.getCreatedAt();
        r.updatedAt       = b.getUpdatedAt();
        return r;
    }

    // ── Getters (no setters needed — this is a read-only response) ──────────

    public Long getId() { return id; }
    public String getBookingReference() { return bookingReference; }
    public Long getUserId() { return userId; }
    public String getUserName() { return userName; }
    public Long getEventId() { return eventId; }
    public String getEventName() { return eventName; }
    public String getEventDateTime() { return eventDateTime; }
    public String getEventVenue() { return eventVenue; }
    public int getTicketQuantity() { return ticketQuantity; }
    public BigDecimal getTicketPrice() { return ticketPrice; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public BookingStatus getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
