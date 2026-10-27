package com.eventconnect.model;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/**
 * Event entity — managed by Module 2 (Event Management).
 *
 * Module 3 adds ticketPrice and availableTickets so the booking module
 * can read authoritative inventory without duplicating data.
 * Hibernate DDL-auto=update will add the two new columns non-destructively.
 */
@Entity
public class Event {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String eventName;

    private String dateTime;

    private String venue;

    private String description;

    private String ticketInformation;

    private boolean published;

    /**
     * Ticket price in the system currency.
     * BigDecimal stored as DECIMAL(10,2) — monetary values must not be floating-point.
     * Default 0.00 means free event.
     */
    @Column(name = "ticket_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal ticketPrice = BigDecimal.ZERO;

    /**
     * Number of tickets currently available for booking.
     * Decremented on booking, incremented on cancellation.
     */
    @Column(name = "available_tickets", nullable = false)
    private int availableTickets = 0;

    public Event() {
    }

    public Event(String eventName, String dateTime, String venue,
                 String description, String ticketInformation,
                 boolean published) {
        this.eventName = eventName;
        this.dateTime = dateTime;
        this.venue = venue;
        this.description = description;
        this.ticketInformation = ticketInformation;
        this.published = published;
    }

    // -----------------------------------------------------------------------
    // Getters & Setters — original fields
    // -----------------------------------------------------------------------

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getEventName() { return eventName; }
    public void setEventName(String eventName) { this.eventName = eventName; }

    public String getDateTime() { return dateTime; }
    public void setDateTime(String dateTime) { this.dateTime = dateTime; }

    public String getVenue() { return venue; }
    public void setVenue(String venue) { this.venue = venue; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getTicketInformation() { return ticketInformation; }
    public void setTicketInformation(String ticketInformation) { this.ticketInformation = ticketInformation; }

    public boolean isPublished() { return published; }
    public void setPublished(boolean published) { this.published = published; }

    // -----------------------------------------------------------------------
    // Getters & Setters — Module 3 additions
    // -----------------------------------------------------------------------

    public BigDecimal getTicketPrice() { return ticketPrice; }
    public void setTicketPrice(BigDecimal ticketPrice) { this.ticketPrice = ticketPrice; }

    public int getAvailableTickets() { return availableTickets; }
    public void setAvailableTickets(int availableTickets) { this.availableTickets = availableTickets; }
}
