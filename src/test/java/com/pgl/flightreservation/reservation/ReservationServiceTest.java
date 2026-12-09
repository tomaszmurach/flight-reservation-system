package com.pgl.flightreservation.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.pgl.flightreservation.common.exception.FlightAlreadyDepartedException;
import com.pgl.flightreservation.common.exception.ResourceNotFoundException;
import com.pgl.flightreservation.common.exception.SeatAlreadyReservedException;
import com.pgl.flightreservation.config.ClockConfig;
import com.pgl.flightreservation.flight.Flight;
import com.pgl.flightreservation.flight.FlightRepository;
import com.pgl.flightreservation.flight.TripType;
import com.pgl.flightreservation.notification.ReservationConfirmationMail;
import com.pgl.flightreservation.notification.ReservationCreatedEvent;
import com.pgl.flightreservation.passenger.Passenger;
import com.pgl.flightreservation.passenger.PassengerRepository;
import com.pgl.flightreservation.reservation.dto.ReservationRequest;
import com.pgl.flightreservation.reservation.dto.ReservationResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ReservationServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2027, 1, 15, 10, 0);
    private static final Clock FIXED_CLOCK =
            Clock.fixed(NOW.atZone(ClockConfig.APP_ZONE).toInstant(), ClockConfig.APP_ZONE);
    private static final LocalDateTime FUTURE_DEPARTURE = NOW.plusDays(30);
    private static final long RESERVATION_ID = 100L;
    private static final long FLIGHT_ID = 1L;
    private static final long OTHER_FLIGHT_ID = 2L;
    private static final long PASSENGER_ID = 10L;
    private static final long OTHER_PASSENGER_ID = 11L;

    @Mock
    private ReservationRepository reservationRepository;

    @Mock
    private FlightRepository flightRepository;

    @Mock
    private PassengerRepository passengerRepository;

    @Mock
    private ReservationNumberGenerator reservationNumberGenerator;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private ReservationService reservationService;

    @BeforeEach
    void setUp() {
        reservationService = new ReservationService(reservationRepository, flightRepository, passengerRepository,
                reservationNumberGenerator, eventPublisher, FIXED_CLOCK);
    }

    @Test
    void createSavesReservationAndPublishesConfirmationEventWithExactData() {
        Flight flight = flight(FLIGHT_ID, "LO381", FUTURE_DEPARTURE);
        Passenger passenger = passenger(PASSENGER_ID, "Jan", "Kowalski", "jan.kowalski@example.com");
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight));
        when(passengerRepository.findById(PASSENGER_ID)).thenReturn(Optional.of(passenger));
        when(reservationRepository.existsByFlightIdAndSeatNumber(FLIGHT_ID, "12A")).thenReturn(false);
        when(reservationNumberGenerator.generate()).thenReturn("PGL-8F3A2C1B");
        when(reservationRepository.existsByReservationNumber("PGL-8F3A2C1B")).thenReturn(false);
        when(reservationRepository.saveAndFlush(any(Reservation.class)))
                .thenAnswer(invocation -> withId(invocation.getArgument(0), RESERVATION_ID));

        ReservationResponse response = reservationService.create(new ReservationRequest(FLIGHT_ID, PASSENGER_ID,
                " 12a "));

        ArgumentCaptor<Reservation> saved = ArgumentCaptor.forClass(Reservation.class);
        verify(reservationRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue())
                .extracting(Reservation::getReservationNumber, Reservation::getFlight, Reservation::getPassenger,
                        Reservation::getSeatNumber)
                .containsExactly("PGL-8F3A2C1B", flight, passenger, "12A");
        assertThat(response).isEqualTo(new ReservationResponse(RESERVATION_ID, "PGL-8F3A2C1B", FLIGHT_ID, "LO381",
                "Warsaw (WAW)", "London (LHR)", FUTURE_DEPARTURE, "12A", PASSENGER_ID, "Jan Kowalski",
                "jan.kowalski@example.com", "+48 600 123 456", false));

        ArgumentCaptor<ReservationCreatedEvent> event = ArgumentCaptor.forClass(ReservationCreatedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue().mail()).isEqualTo(new ReservationConfirmationMail("jan.kowalski@example.com",
                "Jan Kowalski", "PGL-8F3A2C1B", "LO381", "Warsaw (WAW)", "London (LHR)", FUTURE_DEPARTURE, "12A"));
    }

    @Test
    void createAllowsFlightDepartingExactlyNow() {
        stubSuccessfulCreate(flight(FLIGHT_ID, "LO381", NOW));
        when(reservationNumberGenerator.generate()).thenReturn("PGL-00000001");

        assertThat(reservationService.create(new ReservationRequest(FLIGHT_ID, PASSENGER_ID, "1A")).departed())
                .isFalse();
    }

    @Test
    void createRetriesWhenGeneratedReservationNumberIsAlreadyTaken() {
        stubSuccessfulCreate(flight(FLIGHT_ID, "LO381", FUTURE_DEPARTURE));
        when(reservationNumberGenerator.generate()).thenReturn("PGL-00000001", "PGL-00000002");
        when(reservationRepository.existsByReservationNumber("PGL-00000001")).thenReturn(true);
        when(reservationRepository.existsByReservationNumber("PGL-00000002")).thenReturn(false);

        ReservationResponse response = reservationService.create(new ReservationRequest(FLIGHT_ID, PASSENGER_ID,
                "1A"));

        assertThat(response.reservationNumber()).isEqualTo("PGL-00000002");
    }

    @Test
    void createFailsWhenNoUniqueReservationNumberCanBeGenerated() {
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight(FLIGHT_ID, "LO381",
                FUTURE_DEPARTURE)));
        when(passengerRepository.findById(PASSENGER_ID)).thenReturn(Optional.of(defaultPassenger()));
        when(reservationNumberGenerator.generate()).thenReturn("PGL-00000001");
        when(reservationRepository.existsByReservationNumber("PGL-00000001")).thenReturn(true);

        assertThatThrownBy(() -> reservationService.create(new ReservationRequest(FLIGHT_ID, PASSENGER_ID, "1A")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Could not generate a unique reservation number after 5 attempts");
        verify(reservationNumberGenerator, times(ReservationService.MAX_RESERVATION_NUMBER_ATTEMPTS)).generate();
        verify(reservationRepository, never()).saveAndFlush(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void createThrowsWhenFlightDoesNotExist() {
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> reservationService.create(new ReservationRequest(FLIGHT_ID, PASSENGER_ID, "1A")))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Flight with id 1 not found");
        verifyNoInteractions(passengerRepository, eventPublisher);
        verify(reservationRepository, never()).saveAndFlush(any());
    }

    @Test
    void createThrowsWhenPassengerDoesNotExist() {
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight(FLIGHT_ID, "LO381",
                FUTURE_DEPARTURE)));
        when(passengerRepository.findById(PASSENGER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> reservationService.create(new ReservationRequest(FLIGHT_ID, PASSENGER_ID, "1A")))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Passenger with id 10 not found");
        verify(reservationRepository, never()).saveAndFlush(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void createRejectsFlightThatHasAlreadyDeparted() {
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight(FLIGHT_ID, "LH1347",
                NOW.minusNanos(1))));
        when(passengerRepository.findById(PASSENGER_ID)).thenReturn(Optional.of(defaultPassenger()));

        assertThatThrownBy(() -> reservationService.create(new ReservationRequest(FLIGHT_ID, PASSENGER_ID, "1A")))
                .isInstanceOf(FlightAlreadyDepartedException.class)
                .hasMessage("Flight LH1347 has already departed");
        verify(reservationRepository, never()).existsByFlightIdAndSeatNumber(anyLong(), anyString());
        verify(reservationRepository, never()).saveAndFlush(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void createRejectsSeatAlreadyReservedOnTheFlight() {
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight(FLIGHT_ID, "LO381",
                FUTURE_DEPARTURE)));
        when(passengerRepository.findById(PASSENGER_ID)).thenReturn(Optional.of(defaultPassenger()));
        when(reservationRepository.existsByFlightIdAndSeatNumber(FLIGHT_ID, "12A")).thenReturn(true);

        assertThatThrownBy(() -> reservationService.create(new ReservationRequest(FLIGHT_ID, PASSENGER_ID, "12a")))
                .isInstanceOf(SeatAlreadyReservedException.class)
                .hasMessage("Seat 12A is already reserved for flight LO381");
        verify(reservationRepository, never()).saveAndFlush(any());
        verifyNoInteractions(reservationNumberGenerator, eventPublisher);
    }

    @Test
    void updateKeepingTheSameSeatExcludesOwnReservationFromConflictCheck() {
        Flight flight = flight(FLIGHT_ID, "LO381", FUTURE_DEPARTURE);
        Passenger passenger = defaultPassenger();
        Reservation reservation = reservation(flight, passenger, "12A");
        when(reservationRepository.findWithDetailsById(RESERVATION_ID)).thenReturn(Optional.of(reservation));
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight));
        when(passengerRepository.findById(PASSENGER_ID)).thenReturn(Optional.of(passenger));
        when(reservationRepository.existsByFlightIdAndSeatNumberAndIdNot(FLIGHT_ID, "12A", RESERVATION_ID))
                .thenReturn(false);
        when(reservationRepository.saveAndFlush(reservation)).thenReturn(reservation);

        ReservationResponse response = reservationService.update(RESERVATION_ID,
                new ReservationRequest(FLIGHT_ID, PASSENGER_ID, "12A"));

        assertThat(response.seatNumber()).isEqualTo("12A");
        assertThat(response.reservationNumber()).isEqualTo("PGL-8F3A2C1B");
        verify(reservationRepository, never()).existsByFlightIdAndSeatNumber(anyLong(), anyString());
        verifyNoInteractions(eventPublisher, reservationNumberGenerator);
    }

    @Test
    void updateMovesReservationToAnotherFlightPassengerAndSeatWithoutSendingMail() {
        Reservation reservation = reservation(flight(FLIGHT_ID, "LO381", FUTURE_DEPARTURE), defaultPassenger(),
                "12A");
        Flight otherFlight = flight(OTHER_FLIGHT_ID, "FR1902", FUTURE_DEPARTURE.plusDays(1));
        Passenger otherPassenger = passenger(OTHER_PASSENGER_ID, "Anna", "Nowak", "anna.nowak@example.com");
        when(reservationRepository.findWithDetailsById(RESERVATION_ID)).thenReturn(Optional.of(reservation));
        when(flightRepository.findById(OTHER_FLIGHT_ID)).thenReturn(Optional.of(otherFlight));
        when(passengerRepository.findById(OTHER_PASSENGER_ID)).thenReturn(Optional.of(otherPassenger));
        when(reservationRepository.existsByFlightIdAndSeatNumberAndIdNot(OTHER_FLIGHT_ID, "3C", RESERVATION_ID))
                .thenReturn(false);
        when(reservationRepository.saveAndFlush(reservation)).thenReturn(reservation);

        ReservationResponse response = reservationService.update(RESERVATION_ID,
                new ReservationRequest(OTHER_FLIGHT_ID, OTHER_PASSENGER_ID, " 3c "));

        assertThat(response).isEqualTo(new ReservationResponse(RESERVATION_ID, "PGL-8F3A2C1B", OTHER_FLIGHT_ID,
                "FR1902", "Warsaw (WAW)", "London (LHR)", FUTURE_DEPARTURE.plusDays(1), "3C", OTHER_PASSENGER_ID,
                "Anna Nowak", "anna.nowak@example.com", "+48 600 123 456", false));
        assertThat(reservation)
                .extracting(Reservation::getFlight, Reservation::getPassenger, Reservation::getSeatNumber)
                .containsExactly(otherFlight, otherPassenger, "3C");
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void updateRejectsSeatReservedByAnotherReservation() {
        Flight flight = flight(FLIGHT_ID, "LO381", FUTURE_DEPARTURE);
        Passenger passenger = defaultPassenger();
        Reservation reservation = reservation(flight, passenger, "12A");
        when(reservationRepository.findWithDetailsById(RESERVATION_ID)).thenReturn(Optional.of(reservation));
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight));
        when(passengerRepository.findById(PASSENGER_ID)).thenReturn(Optional.of(passenger));
        when(reservationRepository.existsByFlightIdAndSeatNumberAndIdNot(FLIGHT_ID, "14B", RESERVATION_ID))
                .thenReturn(true);

        assertThatThrownBy(() -> reservationService.update(RESERVATION_ID,
                new ReservationRequest(FLIGHT_ID, PASSENGER_ID, "14B")))
                .isInstanceOf(SeatAlreadyReservedException.class)
                .hasMessage("Seat 14B is already reserved for flight LO381");
        assertThat(reservation.getSeatNumber()).isEqualTo("12A");
        verify(reservationRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateRejectsReservationWhoseCurrentFlightHasDeparted() {
        Reservation reservation = reservation(flight(FLIGHT_ID, "LH1347", NOW.minusDays(1)), defaultPassenger(),
                "7F");
        when(reservationRepository.findWithDetailsById(RESERVATION_ID)).thenReturn(Optional.of(reservation));

        assertThatThrownBy(() -> reservationService.update(RESERVATION_ID,
                new ReservationRequest(OTHER_FLIGHT_ID, PASSENGER_ID, "1A")))
                .isInstanceOf(FlightAlreadyDepartedException.class)
                .hasMessage("Flight LH1347 has already departed");
        verifyNoInteractions(flightRepository, passengerRepository);
        verify(reservationRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateRejectsMovingReservationToDepartedFlight() {
        Reservation reservation = reservation(flight(FLIGHT_ID, "LO381", FUTURE_DEPARTURE), defaultPassenger(),
                "12A");
        when(reservationRepository.findWithDetailsById(RESERVATION_ID)).thenReturn(Optional.of(reservation));
        when(flightRepository.findById(OTHER_FLIGHT_ID)).thenReturn(Optional.of(flight(OTHER_FLIGHT_ID, "LH1347",
                NOW.minusNanos(1))));
        when(passengerRepository.findById(PASSENGER_ID)).thenReturn(Optional.of(defaultPassenger()));

        assertThatThrownBy(() -> reservationService.update(RESERVATION_ID,
                new ReservationRequest(OTHER_FLIGHT_ID, PASSENGER_ID, "12A")))
                .isInstanceOf(FlightAlreadyDepartedException.class)
                .hasMessage("Flight LH1347 has already departed");
        assertThat(reservation.getFlight().getId()).isEqualTo(FLIGHT_ID);
        verify(reservationRepository, never()).existsByFlightIdAndSeatNumberAndIdNot(anyLong(), anyString(),
                anyLong());
        verify(reservationRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateThrowsWhenReservationDoesNotExist() {
        when(reservationRepository.findWithDetailsById(RESERVATION_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> reservationService.update(RESERVATION_ID,
                new ReservationRequest(FLIGHT_ID, PASSENGER_ID, "1A")))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Reservation with id 100 not found");
        verifyNoInteractions(flightRepository, passengerRepository);
    }

    @Test
    void updateThrowsWhenTargetFlightDoesNotExist() {
        Reservation reservation = reservation(flight(FLIGHT_ID, "LO381", FUTURE_DEPARTURE), defaultPassenger(),
                "12A");
        when(reservationRepository.findWithDetailsById(RESERVATION_ID)).thenReturn(Optional.of(reservation));
        when(flightRepository.findById(OTHER_FLIGHT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> reservationService.update(RESERVATION_ID,
                new ReservationRequest(OTHER_FLIGHT_ID, PASSENGER_ID, "1A")))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Flight with id 2 not found");
        verify(reservationRepository, never()).saveAndFlush(any());
    }

    @Test
    void deleteRemovesReservationOfUpcomingFlight() {
        Reservation reservation = reservation(flight(FLIGHT_ID, "LO381", NOW), defaultPassenger(), "12A");
        when(reservationRepository.findWithDetailsById(RESERVATION_ID)).thenReturn(Optional.of(reservation));

        reservationService.delete(RESERVATION_ID);

        verify(reservationRepository).delete(reservation);
    }

    @Test
    void deleteRejectsReservationOfDepartedFlight() {
        Reservation reservation = reservation(flight(FLIGHT_ID, "LH1347", NOW.minusNanos(1)), defaultPassenger(),
                "7F");
        when(reservationRepository.findWithDetailsById(RESERVATION_ID)).thenReturn(Optional.of(reservation));

        assertThatThrownBy(() -> reservationService.delete(RESERVATION_ID))
                .isInstanceOf(FlightAlreadyDepartedException.class)
                .hasMessage("Flight LH1347 has already departed");
        verify(reservationRepository, never()).delete(any(Reservation.class));
    }

    @Test
    void deleteThrowsWhenReservationDoesNotExist() {
        when(reservationRepository.findWithDetailsById(RESERVATION_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> reservationService.delete(RESERVATION_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Reservation with id 100 not found");
        verify(reservationRepository, never()).delete(any(Reservation.class));
    }

    @Test
    void findByIdComputesDepartedFlagDynamically() {
        when(reservationRepository.findWithDetailsById(RESERVATION_ID)).thenReturn(Optional.of(
                reservation(flight(FLIGHT_ID, "LH1347", NOW.minusNanos(1)), defaultPassenger(), "7F")));

        assertThat(reservationService.findById(RESERVATION_ID).departed()).isTrue();
    }

    @Test
    void findByIdThrowsWhenReservationDoesNotExist() {
        when(reservationRepository.findWithDetailsById(RESERVATION_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> reservationService.findById(RESERVATION_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Reservation with id 100 not found");
    }

    @Test
    @SuppressWarnings("unchecked")
    void findAllQueriesRepositoryWithDeterministicSortAndComputesDepartedPerReservation() {
        Passenger passenger = defaultPassenger();
        when(reservationRepository.findAll(any(Specification.class), eq(ReservationService.DEFAULT_SORT)))
                .thenReturn(List.of(
                        reservation(flight(OTHER_FLIGHT_ID, "LH1347", NOW.minusDays(3)), passenger, "7F"),
                        reservation(flight(FLIGHT_ID, "LO381", FUTURE_DEPARTURE), passenger, "12A")));

        List<ReservationResponse> reservations = reservationService.findAll(FLIGHT_ID, null, " pgl ");

        assertThat(reservations).extracting(ReservationResponse::flightNumber, ReservationResponse::departed)
                .containsExactly(tuple("LH1347", true), tuple("LO381", false));
        assertThat(ReservationService.DEFAULT_SORT)
                .extracting(order -> order.getProperty() + ":" + order.getDirection())
                .containsExactly("flight.departureDateTime:ASC", "flight.flightNumber:ASC", "id:ASC");
    }

    private void stubSuccessfulCreate(Flight flight) {
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight));
        when(passengerRepository.findById(PASSENGER_ID)).thenReturn(Optional.of(defaultPassenger()));
        when(reservationRepository.existsByFlightIdAndSeatNumber(FLIGHT_ID, "1A")).thenReturn(false);
        when(reservationRepository.saveAndFlush(any(Reservation.class)))
                .thenAnswer(invocation -> withId(invocation.getArgument(0), RESERVATION_ID));
    }

    private static Flight flight(long id, String flightNumber, LocalDateTime departure) {
        Flight flight = new Flight(flightNumber, "Warsaw (WAW)", "London (LHR)", departure, null, 165,
                TripType.ONE_WAY);
        ReflectionTestUtils.setField(flight, "id", id);
        return flight;
    }

    private static Passenger defaultPassenger() {
        return passenger(PASSENGER_ID, "Jan", "Kowalski", "jan.kowalski@example.com");
    }

    private static Passenger passenger(long id, String firstName, String lastName, String email) {
        Passenger passenger = new Passenger(firstName, lastName, email, "+48 600 123 456");
        ReflectionTestUtils.setField(passenger, "id", id);
        return passenger;
    }

    private static Reservation reservation(Flight flight, Passenger passenger, String seatNumber) {
        return withId(new Reservation("PGL-8F3A2C1B", flight, passenger, seatNumber), RESERVATION_ID);
    }

    private static Reservation withId(Reservation reservation, long id) {
        ReflectionTestUtils.setField(reservation, "id", id);
        return reservation;
    }
}
