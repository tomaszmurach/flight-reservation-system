package com.pgl.flightreservation.flight;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import com.pgl.flightreservation.common.exception.BusinessValidationException;
import com.pgl.flightreservation.common.exception.DuplicateResourceException;
import com.pgl.flightreservation.common.exception.FlightAlreadyDepartedException;
import com.pgl.flightreservation.common.exception.ResourceInUseException;
import com.pgl.flightreservation.common.exception.ResourceNotFoundException;
import com.pgl.flightreservation.flight.dto.FlightRequest;
import com.pgl.flightreservation.flight.dto.FlightResponse;
import com.pgl.flightreservation.flight.dto.FlightSeatsResponse;
import com.pgl.flightreservation.reservation.ReservationRepository;
import com.pgl.flightreservation.reservation.ReservedSeatView;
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
    private final ReservationRepository reservationRepository;
    private final Clock clock;

    public FlightService(FlightRepository flightRepository, ReservationRepository reservationRepository,
            Clock clock) {
        this.flightRepository = flightRepository;
        this.reservationRepository = reservationRepository;
        this.clock = clock;
    }

    /**
     * Reserved seats of all returned flights are loaded with a single query to avoid N+1 queries.
     */
    public List<FlightResponse> findAll(String origin, String destination, String tripType) {
        List<Flight> flights = flightRepository.findAll(
                FlightSpecifications.matchesFilters(origin, destination, parseTripType(tripType)), DEFAULT_SORT);
        if (flights.isEmpty()) {
            return List.of();
        }
        Map<Long, List<String>> reservedSeatsByFlightId = reservationRepository
                .findReservedSeatsByFlightIds(flights.stream().map(Flight::getId).toList()).stream()
                .collect(Collectors.groupingBy(ReservedSeatView::getFlightId,
                        Collectors.mapping(ReservedSeatView::getSeatNumber, Collectors.toList())));
        LocalDateTime now = LocalDateTime.now(clock);
        return flights.stream()
                .map(flight -> toResponse(flight, now,
                        sorted(reservedSeatsByFlightId.getOrDefault(flight.getId(), List.of()))))
                .toList();
    }

    public FlightResponse findById(Long id) {
        Flight flight = getFlight(id);
        return toResponse(flight, LocalDateTime.now(clock), reservedSeats(id));
    }

    public FlightSeatsResponse getSeats(Long id) {
        getFlight(id);
        return FlightSeatsResponse.of(reservedSeats(id));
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
        return toResponse(flightRepository.saveAndFlush(flight), LocalDateTime.now(clock), List.of());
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
        return toResponse(flightRepository.saveAndFlush(flight), now, reservedSeats(id));
    }

    @Transactional
    public void delete(Long id) {
        Flight flight = getFlight(id);
        long reservationCount = reservationRepository.countByFlightId(id);
        if (reservationCount > 0) {
            throw new ResourceInUseException(RESOURCE, id, reservationCount);
        }
        flightRepository.delete(flight);
    }

    private Flight getFlight(Long id) {
        return flightRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(RESOURCE, id));
    }

    private List<String> reservedSeats(Long flightId) {
        return sorted(reservationRepository.findSeatNumbersByFlightId(flightId));
    }

    private static List<String> sorted(List<String> seatNumbers) {
        return seatNumbers.stream().sorted(CabinLayout.SEAT_NUMBER_ORDER).toList();
    }

    private static FlightResponse toResponse(Flight flight, LocalDateTime now, List<String> reservedSeats) {
        return FlightResponse.from(flight, flight.isDepartedAt(now), reservedSeats);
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
