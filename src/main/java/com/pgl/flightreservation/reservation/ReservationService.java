package com.pgl.flightreservation.reservation;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import com.pgl.flightreservation.common.exception.FlightAlreadyDepartedException;
import com.pgl.flightreservation.common.exception.ResourceNotFoundException;
import com.pgl.flightreservation.common.exception.SeatAlreadyReservedException;
import com.pgl.flightreservation.flight.Flight;
import com.pgl.flightreservation.flight.FlightRepository;
import com.pgl.flightreservation.notification.ReservationConfirmationMail;
import com.pgl.flightreservation.notification.ReservationCreatedEvent;
import com.pgl.flightreservation.passenger.Passenger;
import com.pgl.flightreservation.passenger.PassengerRepository;
import com.pgl.flightreservation.reservation.dto.ReservationRequest;
import com.pgl.flightreservation.reservation.dto.ReservationResponse;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ReservationService {

    static final String RESOURCE = "Reservation";
    static final Sort DEFAULT_SORT = Sort.by("flight.departureDateTime", "flight.flightNumber", "id");
    static final int MAX_RESERVATION_NUMBER_ATTEMPTS = 5;

    private final ReservationRepository reservationRepository;
    private final FlightRepository flightRepository;
    private final PassengerRepository passengerRepository;
    private final ReservationNumberGenerator reservationNumberGenerator;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public ReservationService(ReservationRepository reservationRepository, FlightRepository flightRepository,
            PassengerRepository passengerRepository, ReservationNumberGenerator reservationNumberGenerator,
            ApplicationEventPublisher eventPublisher, Clock clock) {
        this.reservationRepository = reservationRepository;
        this.flightRepository = flightRepository;
        this.passengerRepository = passengerRepository;
        this.reservationNumberGenerator = reservationNumberGenerator;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    public List<ReservationResponse> findAll(Long flightId, Long passengerId, String reservationNumber) {
        LocalDateTime now = LocalDateTime.now(clock);
        return reservationRepository.findAll(
                        ReservationSpecifications.matchesFilters(flightId, passengerId, reservationNumber),
                        DEFAULT_SORT).stream()
                .map(reservation -> toResponse(reservation, now))
                .toList();
    }

    public ReservationResponse findById(Long id) {
        return toResponse(getReservation(id), LocalDateTime.now(clock));
    }

    /**
     * Creates a reservation and publishes {@link ReservationCreatedEvent}; the confirmation mail is sent only
     * after the transaction commits.
     */
    @Transactional
    public ReservationResponse create(ReservationRequest request) {
        Flight flight = getFlight(request.flightId());
        Passenger passenger = getPassenger(request.passengerId());
        LocalDateTime now = LocalDateTime.now(clock);
        ensureNotDeparted(flight, now);
        if (reservationRepository.existsByFlightIdAndSeatNumber(flight.getId(), request.seatNumber())) {
            throw new SeatAlreadyReservedException(request.seatNumber(), flight.getFlightNumber());
        }
        Reservation reservation = reservationRepository.saveAndFlush(
                new Reservation(nextReservationNumber(), flight, passenger, request.seatNumber()));
        eventPublisher.publishEvent(new ReservationCreatedEvent(toConfirmationMail(reservation)));
        return toResponse(reservation, now);
    }

    /**
     * Moves a reservation to another flight, passenger and/or seat. Both the current and the target flight must
     * not have departed. No confirmation mail is sent.
     */
    @Transactional
    public ReservationResponse update(Long id, ReservationRequest request) {
        Reservation reservation = getReservation(id);
        LocalDateTime now = LocalDateTime.now(clock);
        ensureNotDeparted(reservation.getFlight(), now);
        Flight flight = getFlight(request.flightId());
        Passenger passenger = getPassenger(request.passengerId());
        ensureNotDeparted(flight, now);
        if (reservationRepository.existsByFlightIdAndSeatNumberAndIdNot(flight.getId(), request.seatNumber(), id)) {
            throw new SeatAlreadyReservedException(request.seatNumber(), flight.getFlightNumber());
        }
        reservation.reassign(flight, passenger, request.seatNumber());
        return toResponse(reservationRepository.saveAndFlush(reservation), now);
    }

    @Transactional
    public void delete(Long id) {
        Reservation reservation = getReservation(id);
        ensureNotDeparted(reservation.getFlight(), LocalDateTime.now(clock));
        reservationRepository.delete(reservation);
    }

    private Reservation getReservation(Long id) {
        return reservationRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException(RESOURCE, id));
    }

    private Flight getFlight(Long id) {
        return flightRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Flight", id));
    }

    private Passenger getPassenger(Long id) {
        return passengerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Passenger", id));
    }

    private static void ensureNotDeparted(Flight flight, LocalDateTime now) {
        if (flight.isDepartedAt(now)) {
            throw new FlightAlreadyDepartedException(flight.getFlightNumber());
        }
    }

    private String nextReservationNumber() {
        for (int attempt = 0; attempt < MAX_RESERVATION_NUMBER_ATTEMPTS; attempt++) {
            String candidate = reservationNumberGenerator.generate();
            if (!reservationRepository.existsByReservationNumber(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not generate a unique reservation number after %d attempts"
                .formatted(MAX_RESERVATION_NUMBER_ATTEMPTS));
    }

    private static ReservationResponse toResponse(Reservation reservation, LocalDateTime now) {
        return ReservationResponse.from(reservation, reservation.getFlight().isDepartedAt(now));
    }

    private static ReservationConfirmationMail toConfirmationMail(Reservation reservation) {
        Flight flight = reservation.getFlight();
        Passenger passenger = reservation.getPassenger();
        return new ReservationConfirmationMail(
                passenger.getEmail(),
                passenger.getFirstName() + " " + passenger.getLastName(),
                reservation.getReservationNumber(),
                flight.getFlightNumber(),
                flight.getOrigin(),
                flight.getDestination(),
                flight.getDepartureDateTime(),
                reservation.getSeatNumber());
    }
}
