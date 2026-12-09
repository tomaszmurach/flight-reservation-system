package com.pgl.flightreservation.flight;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import com.pgl.flightreservation.common.exception.BusinessValidationException;
import com.pgl.flightreservation.common.exception.DuplicateResourceException;
import com.pgl.flightreservation.common.exception.FlightAlreadyDepartedException;
import com.pgl.flightreservation.common.exception.ResourceNotFoundException;
import com.pgl.flightreservation.flight.dto.FlightRequest;
import com.pgl.flightreservation.flight.dto.FlightResponse;
import com.pgl.flightreservation.flight.dto.FlightSeatsResponse;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class FlightService {

    static final String RESOURCE = "Flight";
    static final Sort DEFAULT_SORT = Sort.by("departureDateTime", "flightNumber");

    private static final String ALLOWED_TRIP_TYPES = Arrays.stream(TripType.values())
            .map(TripType::name)
            .collect(Collectors.joining(", "));

    private final FlightRepository flightRepository;
    private final Clock clock;

    public FlightService(FlightRepository flightRepository, Clock clock) {
        this.flightRepository = flightRepository;
        this.clock = clock;
    }

    public List<FlightResponse> findAll(String origin, String destination, String tripType) {
        LocalDateTime now = LocalDateTime.now(clock);
        return flightRepository.findAll(
                        FlightSpecifications.matchesFilters(origin, destination, parseTripType(tripType)),
                        DEFAULT_SORT).stream()
                .map(flight -> toResponse(flight, now))
                .toList();
    }

    public FlightResponse findById(Long id) {
        return toResponse(getFlight(id), LocalDateTime.now(clock));
    }

    public FlightSeatsResponse getSeats(Long id) {
        getFlight(id);
        return FlightSeatsResponse.of(List.of());
    }

    @Transactional
    public FlightResponse create(FlightRequest request) {
        validateBusinessRules(request);
        if (flightRepository.existsByFlightNumber(request.flightNumber())) {
            throw new DuplicateResourceException(RESOURCE, "flightNumber", request.flightNumber());
        }
        Flight flight = new Flight(request.flightNumber(), request.origin(), request.destination(),
                request.departureDateTime(), request.returnDepartureDateTime(), request.durationMinutes(),
                request.tripType());
        return toResponse(flightRepository.saveAndFlush(flight), LocalDateTime.now(clock));
    }

    @Transactional
    public FlightResponse update(Long id, FlightRequest request) {
        Flight flight = getFlight(id);
        LocalDateTime now = LocalDateTime.now(clock);
        if (flight.isDepartedAt(now)) {
            throw new FlightAlreadyDepartedException(flight.getFlightNumber());
        }
        validateBusinessRules(request);
        if (flightRepository.existsByFlightNumberAndIdNot(request.flightNumber(), id)) {
            throw new DuplicateResourceException(RESOURCE, "flightNumber", request.flightNumber());
        }
        flight.update(request.flightNumber(), request.origin(), request.destination(),
                request.departureDateTime(), request.returnDepartureDateTime(), request.durationMinutes(),
                request.tripType());
        return toResponse(flightRepository.saveAndFlush(flight), now);
    }

    @Transactional
    public void delete(Long id) {
        flightRepository.delete(getFlight(id));
    }

    private Flight getFlight(Long id) {
        return flightRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(RESOURCE, id));
    }

    private static FlightResponse toResponse(Flight flight, LocalDateTime now) {
        return FlightResponse.from(flight, flight.isDepartedAt(now), List.of());
    }

    /**
     * Cross-field rules that cannot be expressed with field-level Bean Validation. The request has already
     * passed {@code @Valid}, so all required fields are non-null here.
     */
    private static void validateBusinessRules(FlightRequest request) {
        if (request.origin().equalsIgnoreCase(request.destination())) {
            throw new BusinessValidationException("origin and destination must be different");
        }
        LocalDateTime returnDeparture = request.returnDepartureDateTime();
        if (request.tripType() == TripType.ONE_WAY) {
            if (returnDeparture != null) {
                throw new BusinessValidationException("returnDepartureDateTime must be null for ONE_WAY flights");
            }
            return;
        }
        if (returnDeparture == null) {
            throw new BusinessValidationException("returnDepartureDateTime is required for ROUND_TRIP flights");
        }
        LocalDateTime arrival = request.departureDateTime().plusMinutes(request.durationMinutes());
        if (!returnDeparture.isAfter(arrival)) {
            throw new BusinessValidationException(
                    "returnDepartureDateTime must be after the outbound arrival (departureDateTime + durationMinutes)");
        }
    }

    private static TripType parseTripType(String tripType) {
        if (tripType == null || tripType.isBlank()) {
            return null;
        }
        String normalized = tripType.strip().toUpperCase(Locale.ROOT);
        return Arrays.stream(TripType.values())
                .filter(value -> value.name().equals(normalized))
                .findFirst()
                .orElseThrow(() -> new BusinessValidationException(
                        "Unsupported tripType '%s'; allowed values: %s".formatted(tripType.strip(),
                                ALLOWED_TRIP_TYPES)));
    }
}
