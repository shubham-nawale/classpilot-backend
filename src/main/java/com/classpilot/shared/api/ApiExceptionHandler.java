package com.classpilot.shared.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class ApiExceptionHandler {

        private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

        @ExceptionHandler(MethodArgumentNotValidException.class)
        public ResponseEntity<ApiResponse<Void>> handleMethodArgumentNotValid(
                        MethodArgumentNotValidException ex,
                        HttpServletRequest request) {
                String correlationId = request.getHeader("X-Correlation-Id");
                List<String> errors = ex.getBindingResult()
                                .getFieldErrors()
                                .stream()
                                .map(this::formatFieldError)
                                .toList();

                log.warn("Validation failed for {}: {}", request.getRequestURI(), errors);
                return ResponseEntity.badRequest()
                                .body(ApiResponse.failure("Request validation failed", correlationId, errors));
        }

        @ExceptionHandler(ConstraintViolationException.class)
        public ResponseEntity<ApiResponse<Void>> handleConstraintViolation(
                        ConstraintViolationException ex,
                        HttpServletRequest request) {
                String correlationId = request.getHeader("X-Correlation-Id");
                List<String> errors = ex.getConstraintViolations()
                                .stream()
                                .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
                                .toList();

                log.warn("Constraint violation for {}: {}", request.getRequestURI(), errors);
                return ResponseEntity.badRequest()
                                .body(ApiResponse.failure("Validation constraint violated", correlationId, errors));
        }

        @ExceptionHandler(ResponseStatusException.class)
        public ResponseEntity<ApiResponse<Void>> handleResponseStatusException(
                        ResponseStatusException ex,
                        HttpServletRequest request) {
                String correlationId = request.getHeader("X-Correlation-Id");
                String message = ex.getReason() == null ? "Request failed" : ex.getReason();
                HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
                if (status == null) {
                        status = HttpStatus.INTERNAL_SERVER_ERROR;
                }

                log.warn("Request failed for {} with {}: {}", request.getRequestURI(), status, message);
                return ResponseEntity.status(status)
                                .body(ApiResponse.failure(message, correlationId, List.of(message)));
        }

        @ExceptionHandler(OptimisticLockingFailureException.class)
        public ResponseEntity<ApiResponse<Void>> handleOptimisticLockingFailure(
                        OptimisticLockingFailureException ex,
                        HttpServletRequest request) {
                String correlationId = request.getHeader("X-Correlation-Id");
                String message = "This record changed while you were editing it. Refresh and try again.";
                log.warn("Concurrent update for {}: {}", request.getRequestURI(), ex.getMessage());
                return ResponseEntity.status(HttpStatus.CONFLICT)
                                .body(ApiResponse.failure(message, correlationId, List.of(message)));
        }

        @ExceptionHandler(AccessDeniedException.class)
        public ResponseEntity<ApiResponse<Void>> handleAccessDenied(
                        AccessDeniedException ex,
                        HttpServletRequest request) {
                String correlationId = request.getHeader("X-Correlation-Id");
                String message = "Access denied";
                log.warn("Access denied for {}: {}", request.getRequestURI(), ex.getMessage());
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                                .body(ApiResponse.failure(message, correlationId, List.of(message)));
        }

        @ExceptionHandler(NoResourceFoundException.class)
        public ResponseEntity<ApiResponse<Void>> handleNoResourceFound(
                        NoResourceFoundException ex,
                        HttpServletRequest request) {
                String correlationId = request.getHeader("X-Correlation-Id");
                log.warn("Resource not found for {}: {}", request.getRequestURI(), ex.getMessage());
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                                .body(ApiResponse.failure("Resource not found", correlationId,
                                                List.of(ex.getMessage())));
        }

        @ExceptionHandler(Exception.class)
        public ResponseEntity<ApiResponse<Void>> handleUnexpectedException(
                        Exception ex,
                        HttpServletRequest request) {
                String correlationId = request.getHeader("X-Correlation-Id");
                log.error("Unexpected error for {}", request.getRequestURI(), ex);
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                                .body(ApiResponse.failure("Unexpected server error", correlationId,
                                                List.of("Please contact support.")));
        }

        private String formatFieldError(FieldError fieldError) {
                return fieldError.getField() + ": " + fieldError.getDefaultMessage();
        }
}
