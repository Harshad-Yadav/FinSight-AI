package com.finsight.exception;

import jakarta.validation.ConstraintViolationException;
import com.finsight.service.TransactionService.DuplicateTransactionException;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<?> invalid(IllegalArgumentException exception) { return response(HttpStatus.BAD_REQUEST, exception.getMessage()); }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<?> invalidBody(MethodArgumentNotValidException exception) {
        String message = exception.getBindingResult().getFieldErrors().stream().findFirst().map(error -> error.getField() + " " + error.getDefaultMessage()).orElse("Request validation failed.");
        return response(HttpStatus.BAD_REQUEST, message);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<?> invalidParameter(ConstraintViolationException exception) { return response(HttpStatus.BAD_REQUEST, "Request validation failed."); }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<?> forbidden(AccessDeniedException exception) { return response(HttpStatus.FORBIDDEN, "You do not have access to this resource."); }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<?> status(ResponseStatusException exception) { return response(HttpStatus.valueOf(exception.getStatusCode().value()), exception.getReason() == null ? "Request failed." : exception.getReason()); }

    @ExceptionHandler(DuplicateTransactionException.class)
    ResponseEntity<?> duplicate(DuplicateTransactionException exception) { return response(HttpStatus.CONFLICT, exception.getMessage()); }

    @ExceptionHandler(Exception.class)
    ResponseEntity<?> internal(Exception exception) {
        log.error("Unhandled API exception", exception);
        return response(HttpStatus.INTERNAL_SERVER_ERROR, "The request could not be completed.");
    }

    private ResponseEntity<Map<String, Object>> response(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("status", status.value(), "error", status.getReasonPhrase(), "message", message, "timestamp", Instant.now()));
    }
}
