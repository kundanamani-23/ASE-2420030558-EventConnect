package com.eventconnect.booking.exception;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Centralised exception handler for the booking module.
 *
 * Returns a consistent JSON error envelope:
 * {
 *   "timestamp": "...",
 *   "status": 400,
 *   "error": "Bad Request",
 *   "message": "..."
 * }
 *
 * Internal stack traces are NEVER exposed to clients.
 */
@RestControllerAdvice
public class BookingExceptionHandler {

    // ── BookingException → 400 Bad Request ──────────────────────────────────
    @ExceptionHandler(BookingException.class)
    public ResponseEntity<Map<String, Object>> handleBookingException(BookingException ex) {
        return buildResponse(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    // ── ResourceNotFoundException → 404 Not Found ───────────────────────────
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(ResourceNotFoundException ex) {
        return buildResponse(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    // ── UnauthorizedBookingAccessException → 403 Forbidden ──────────────────
    @ExceptionHandler(UnauthorizedBookingAccessException.class)
    public ResponseEntity<Map<String, Object>> handleUnauthorized(UnauthorizedBookingAccessException ex) {
        return buildResponse(HttpStatus.FORBIDDEN, ex.getMessage());
    }

    // ── Bean Validation failures → 400 Bad Request ──────────────────────────
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        // Collect all field-level validation messages
        StringBuilder sb = new StringBuilder();
        ex.getBindingResult().getFieldErrors().forEach(fe ->
                sb.append(fe.getField()).append(": ").append(fe.getDefaultMessage()).append("; "));
        return buildResponse(HttpStatus.BAD_REQUEST, sb.toString().trim());
    }

    // ── Missing Request Header → 400 Bad Request ────────────────────────────
    @ExceptionHandler(org.springframework.web.bind.MissingRequestHeaderException.class)
    public ResponseEntity<Map<String, Object>> handleMissingHeader(org.springframework.web.bind.MissingRequestHeaderException ex) {
        return buildResponse(HttpStatus.BAD_REQUEST, "Required header '" + ex.getHeaderName() + "' is missing");
    }

    // ── Catch-all → 500 Internal Server Error ───────────────────────────────
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleUnexpected(Exception ex) {
        // Log the real error server-side only; return a generic message to the client
        // In production replace with a proper logger (e.g. SLF4J)
        System.err.println("[BookingExceptionHandler] Unexpected error: " + ex.getMessage());
        return buildResponse(HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred. Please contact support.");
    }

    // ── Private helper ───────────────────────────────────────────────────────

    private ResponseEntity<Map<String, Object>> buildResponse(HttpStatus status, String message) {
        Map<String, Object> body = new HashMap<>();
        body.put("timestamp", LocalDateTime.now().toString());
        body.put("status",    status.value());
        body.put("error",     status.getReasonPhrase());
        body.put("message",   message);
        return ResponseEntity.status(status).body(body);
    }
}
