package com.eventconnect.booking;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.eventconnect.booking.dto.BookingRequest;
import com.eventconnect.booking.dto.BookingResponse;
import com.eventconnect.booking.service.BookingService;
import com.eventconnect.model.Event;
import com.eventconnect.model.Role;
import com.eventconnect.model.User;
import com.eventconnect.repository.EventRepository;
import com.eventconnect.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BookingControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private EventRepository eventRepository;
    @Autowired private BookingService bookingService;

    private User testUser;
    private User otherUser;
    private Event testEvent;

    @BeforeEach
    void setUp() {
        testUser = userRepository.save(
                new User("Alice Smith", "alice@test.com", "pass123", Role.PARTICIPANT));
        otherUser = userRepository.save(
                new User("Bob Jones", "bob@test.com", "pass123", Role.PARTICIPANT));

        Event event = new Event();
        event.setEventName("Spring Boot Hackathon");
        event.setDescription("Annual Tech Hackathon");
        event.setVenue("Auditorium 1");
        event.setDateTime("2026-11-01 10:00:00");
        event.setTicketPrice(new BigDecimal("150.00"));
        event.setAvailableTickets(50);
        event.setPublished(true);
        testEvent = eventRepository.save(event);
    }

    @Test
    @DisplayName("POST /api/bookings - Success returns 201 Created")
    void testBookTicketSuccess() throws Exception {
        BookingRequest request = new BookingRequest();
        request.setEventId(testEvent.getId());
        request.setTicketQuantity(2);

        mockMvc.perform(post("/api/bookings")
                .header("X-User-Id", testUser.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id", notNullValue()))
                .andExpect(jsonPath("$.bookingReference", notNullValue()))
                .andExpect(jsonPath("$.status", is("CONFIRMED")))
                .andExpect(jsonPath("$.ticketQuantity", is(2)))
                .andExpect(jsonPath("$.totalAmount", is(300.0)));
    }

    @Test
    @DisplayName("POST /api/bookings - Missing header returns 400 Bad Request")
    void testBookTicketMissingHeader() throws Exception {
        BookingRequest request = new BookingRequest();
        request.setEventId(testEvent.getId());
        request.setTicketQuantity(2);

        mockMvc.perform(post("/api/bookings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET /api/bookings - Returns list of bookings for authenticated user")
    void testGetBookingHistory() throws Exception {
        BookingRequest request = new BookingRequest();
        request.setEventId(testEvent.getId());
        request.setTicketQuantity(1);
        bookingService.bookTicket(testUser.getId(), request);

        mockMvc.perform(get("/api/bookings")
                .header("X-User-Id", testUser.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].eventName", is("Spring Boot Hackathon")));
    }

    @Test
    @DisplayName("POST /api/bookings/{id}/cancel - Cancels booking")
    void testCancelBooking() throws Exception {
        BookingRequest request = new BookingRequest();
        request.setEventId(testEvent.getId());
        request.setTicketQuantity(1);
        BookingResponse booking = bookingService.bookTicket(testUser.getId(), request);

        mockMvc.perform(post("/api/bookings/" + booking.getId() + "/cancel")
                .header("X-User-Id", testUser.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("CANCELLED")));
    }

    @Test
    @DisplayName("POST /api/bookings/{id}/cancel - Another user gets 403 Forbidden")
    void testCancelBookingUnauthorized() throws Exception {
        BookingRequest request = new BookingRequest();
        request.setEventId(testEvent.getId());
        request.setTicketQuantity(1);
        BookingResponse booking = bookingService.bookTicket(testUser.getId(), request);

        mockMvc.perform(post("/api/bookings/" + booking.getId() + "/cancel")
                .header("X-User-Id", otherUser.getId()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /api/bookings/{id}/confirmation - Returns confirmation details")
    void testGetConfirmation() throws Exception {
        BookingRequest request = new BookingRequest();
        request.setEventId(testEvent.getId());
        request.setTicketQuantity(2);
        BookingResponse booking = bookingService.bookTicket(testUser.getId(), request);

        mockMvc.perform(get("/api/bookings/" + booking.getId() + "/confirmation")
                .header("X-User-Id", testUser.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingReference", is(booking.getBookingReference())))
                .andExpect(jsonPath("$.totalAmount", is(300.0)));
    }

    @Test
    @DisplayName("GET /api/bookings/{id}/ticket - Returns PDF byte stream")
    void testDownloadTicketPdf() throws Exception {
        BookingRequest request = new BookingRequest();
        request.setEventId(testEvent.getId());
        request.setTicketQuantity(1);
        BookingResponse booking = bookingService.bookTicket(testUser.getId(), request);

        mockMvc.perform(get("/api/bookings/" + booking.getId() + "/ticket")
                .header("X-User-Id", testUser.getId()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition",
                        containsString("attachment; filename=\"ticket-" + booking.getBookingReference() + ".pdf\"")))
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));
    }
}
