package com.eventconnect.booking.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Request body for POST /api/bookings.
 *
 * Only eventId and ticketQuantity are accepted from the client.
 * The authenticated user is resolved server-side via the X-User-Id header.
 * Ticket price and total amount are NEVER accepted from the client.
 */
public class BookingRequest {

    @NotNull(message = "Event ID is required")
    private Long eventId;

    @NotNull(message = "Ticket quantity is required")
    @Min(value = 1, message = "Ticket quantity must be at least 1")
    private Integer ticketQuantity;

    public BookingRequest() {}

    public Long getEventId() { return eventId; }
    public void setEventId(Long eventId) { this.eventId = eventId; }

    public Integer getTicketQuantity() { return ticketQuantity; }
    public void setTicketQuantity(Integer ticketQuantity) { this.ticketQuantity = ticketQuantity; }
}
