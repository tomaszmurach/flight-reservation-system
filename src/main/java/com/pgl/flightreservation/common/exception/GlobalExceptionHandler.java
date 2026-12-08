package com.pgl.flightreservation.common.exception;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tools.jackson.core.JacksonException;

/**
 * Translates all exceptions leaving the web layer into RFC 7807 {@link ProblemDetail} responses.
 * Every problem carries a {@code urn:pgl:error:*} type (for errors raised by this application) and a
 * {@code timestamp} property taken from the application {@link Clock}.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    static final String TYPE_PREFIX = "urn:pgl:error:";

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String SEAT_CONSTRAINT = "uq_reservations_flight_seat";

    private final Clock clock;

    public GlobalExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    ResponseEntity<Object> handleNotFound(ResourceNotFoundException ex, WebRequest request) {
        return domainProblem(ex, HttpStatus.NOT_FOUND, request);
    }

    @ExceptionHandler({
            DuplicateResourceException.class,
            SeatAlreadyReservedException.class,
            FlightAlreadyDepartedException.class,
            ResourceInUseException.class
    })
    ResponseEntity<Object> handleConflict(DomainException ex, WebRequest request) {
        return domainProblem(ex, HttpStatus.CONFLICT, request);
    }

    @ExceptionHandler(BusinessValidationException.class)
    ResponseEntity<Object> handleBusinessValidation(BusinessValidationException ex, WebRequest request) {
        return domainProblem(ex, HttpStatus.BAD_REQUEST, request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Object> handleDataIntegrityViolation(DataIntegrityViolationException ex, WebRequest request) {
        log.warn("Data integrity violation: {}", ex.getMostSpecificCause().getMessage());
        ProblemDetail problem = isSeatConstraintViolation(ex)
                ? problem(HttpStatus.CONFLICT, "seat-already-reserved", "Seat Already Reserved",
                        "The selected seat is already reserved for this flight")
                : problem(HttpStatus.CONFLICT, "data-integrity-violation", "Data Integrity Violation",
                        "The request conflicts with the current state of the data");
        return createResponseEntity(problem, new HttpHeaders(), HttpStatus.CONFLICT, request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> handleUnexpected(Exception ex, WebRequest request) {
        log.error("Unexpected error while processing request {}", request.getDescription(false), ex);
        ProblemDetail problem = problem(HttpStatus.INTERNAL_SERVER_ERROR, "internal-error", "Internal Server Error",
                "An unexpected error occurred");
        return createResponseEntity(problem, new HttpHeaders(), HttpStatus.INTERNAL_SERVER_ERROR, request);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.groupingBy(FieldError::getField, TreeMap::new,
                        Collectors.mapping(
                                error -> Objects.requireNonNullElse(error.getDefaultMessage(), "is invalid"),
                                Collectors.collectingAndThen(Collectors.toCollection(TreeSet::new),
                                        messages -> String.join("; ", messages)))));
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "validation-failed", "Validation Failed",
                "Request validation failed");
        problem.setProperty("fieldErrors", fieldErrors);
        return handleExceptionInternal(ex, problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String fieldPath = jsonFieldPath(ex);
        String detail = fieldPath.isEmpty()
                ? "Malformed JSON request body"
                : "Invalid value for field '%s'".formatted(fieldPath);
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "malformed-request", "Malformed Request", detail);
        return handleExceptionInternal(ex, problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException ex, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        String parameter = ex instanceof MethodArgumentTypeMismatchException mismatch
                ? mismatch.getName()
                : ex.getPropertyName();
        String expectedType = ex.getRequiredType() != null ? ex.getRequiredType().getSimpleName() : "unknown";
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "type-mismatch", "Type Mismatch",
                "Parameter '%s' has invalid value '%s'; expected type %s"
                        .formatted(parameter, ex.getValue(), expectedType));
        return handleExceptionInternal(ex, problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers,
            HttpStatusCode statusCode, WebRequest request) {
        if (body instanceof ProblemDetail problem) {
            problem.setProperty("timestamp", Instant.now(clock));
        }
        return super.createResponseEntity(body, headers, statusCode, request);
    }

    private ResponseEntity<Object> domainProblem(DomainException ex, HttpStatus status, WebRequest request) {
        ProblemDetail problem = problem(status, ex.errorCode(), ex.title(), ex.getMessage());
        return createResponseEntity(problem, new HttpHeaders(), status, request);
    }

    private static ProblemDetail problem(HttpStatus status, String errorCode, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create(TYPE_PREFIX + errorCode));
        problem.setTitle(title);
        return problem;
    }

    private static boolean isSeatConstraintViolation(DataIntegrityViolationException ex) {
        String message = ex.getMostSpecificCause().getMessage();
        return message != null && message.toLowerCase(Locale.ROOT).contains(SEAT_CONSTRAINT);
    }

    private static String jsonFieldPath(HttpMessageNotReadableException ex) {
        Throwable cause = ex.getCause();
        while (cause != null && !(cause instanceof JacksonException)) {
            cause = cause.getCause();
        }
        if (cause == null) {
            return "";
        }
        StringBuilder path = new StringBuilder();
        for (JacksonException.Reference reference : ((JacksonException) cause).getPath()) {
            if (reference.getPropertyName() != null) {
                if (!path.isEmpty()) {
                    path.append('.');
                }
                path.append(reference.getPropertyName());
            } else if (reference.getIndex() >= 0) {
                path.append('[').append(reference.getIndex()).append(']');
            }
        }
        return path.toString();
    }
}
