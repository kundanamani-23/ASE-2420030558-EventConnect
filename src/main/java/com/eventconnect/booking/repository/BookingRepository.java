package com.eventconnect.booking.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.eventconnect.booking.model.Booking;

import jakarta.persistence.LockModeType;

/**
 * Repository for Booking entities.
 *
 * Key design points:
 *  - findByIdWithLock uses SELECT … FOR UPDATE (PESSIMISTIC_WRITE) so that
 *    concurrent cancellation requests cannot both update the same booking.
 *  - findByUserIdOrderByCreatedAtDesc fetches with JOIN FETCH to avoid the N+1
 *    problem when building the booking-history list.
 */
public interface BookingRepository extends JpaRepository<Booking, Long> {

    /**
     * Find a booking by ID with a pessimistic write lock.
     * Use this inside a @Transactional method when you need to update the booking
     * (e.g. cancel), preventing concurrent transactions from reading stale state.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Booking b WHERE b.id = :id")
    Optional<Booking> findByIdWithLock(@Param("id") Long id);

    /**
     * All bookings owned by a user, newest first.
     * JOIN FETCH user and event to avoid N+1 queries in the history list.
     */
    @Query("""
        SELECT b FROM Booking b
        JOIN FETCH b.user u
        JOIN FETCH b.event e
        WHERE u.id = :userId
        ORDER BY b.createdAt DESC
        """)
    List<Booking> findByUserIdOrderByCreatedAtDesc(@Param("userId") Long userId);

    /**
     * Single booking with user and event eagerly loaded.
     * Used when building a BookingResponse or generating a PDF ticket.
     */
    @Query("""
        SELECT b FROM Booking b
        JOIN FETCH b.user u
        JOIN FETCH b.event e
        WHERE b.id = :id
        """)
    Optional<Booking> findByIdWithDetails(@Param("id") Long id);

    /** Used for checking if a booking reference already exists (idempotency guard). */
    boolean existsByBookingReference(String bookingReference);
}
