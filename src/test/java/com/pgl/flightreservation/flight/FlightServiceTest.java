package com.pgl.flightreservation.flight;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import com.pgl.flightreservation.common.exception.BusinessValidationException;
import com.pgl.flightreservation.common.exception.DuplicateResourceException;
import com.pgl.flightreservation.common.exception.FlightAlreadyDepartedException;
import com.pgl.flightreservation.common.exception.ResourceInUseException;
import com.pgl.flightreservation.common.exception.ResourceNotFoundException;
import com.pgl.flightreservation.config.ClockConfig;
import com.pgl.flightreservation.flight.dto.FlightRequest;
import com.pgl.flightreservation.flight.dto.FlightResponse;
import com.pgl.flightreservation.flight.dto.FlightSeatsResponse;
import com.pgl.flightreservation.reservation.ReservationRepository;
import com.pgl.flightreservation.reservation.ReservedSeatView;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class FlightServiceTest {

    private static final long FLIGHT_ID = 1L;
    private static final LocalDateTime NOW = LocalDateTime.of(2027, 1, 15, 10, 0);
    private static final Clock FIXED_CLOCK =
            Clock.fixed(NOW.atZone(ClockConfig.APP_ZONE).toInstant(), ClockConfig.APP_ZONE);
    private static final LocalDateTime FUTURE_DEPARTURE = NOW.plusDays(30);
    private static final String ROUND_TRIP_ARRIVAL_MESSAGE =
            "returnDepartureDateTime must be after the outbound arrival (departureDateTime + durationMinutes)";

    @Mock
    private FlightRepository flightRepository;

    @Mock
    private ReservationRepository reservationRepository;

    private FlightService flightService;

    @BeforeEach
    void setUp() {
        flightService = new FlightService(flightRepository, reservationRepository, FIXED_CLOCK);
    }

    @Test
    void findByIdReturnsUpcomingFlightWithEmptySeatList() {
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight(FLIGHT_ID, "LO381",
                FUTURE_DEPARTURE)));

        FlightResponse response = flightService.findById(FLIGHT_ID);

        assertThat(response).isEqualTo(new FlightResponse(FLIGHT_ID, "LO381", "Warsaw (WAW)", "London (LHR)",
                FUTURE_DEPARTURE, null, 165, TripType.ONE_WAY, false, List.of()));
    }

    @Test
    void findByIdReturnsReservedSeatsInNaturalOrder() {
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight(FLIGHT_ID, "LO381",
                FUTURE_DEPARTURE)));
        when(reservationRepository.findSeatNumbersByFlightId(FLIGHT_ID))
                .thenReturn(List.of("10A", "2B", "1F", "2A", "20C"));

        assertThat(flightService.findById(FLIGHT_ID).reservedSeats())
                .containsExactly("1F", "2A", "2B", "10A", "20C");
    }

    @Test
    void findByIdMarksPastFlightAsDeparted() {
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight(FLIGHT_ID, "LO381",
                NOW.minusNanos(1))));

        assertThat(flightService.findById(FLIGHT_ID).departed()).isTrue();
    }

    @Test
    void findByIdTreatsFlightDepartingExactlyNowAsUpcoming() {
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight(FLIGHT_ID, "LO381", NOW)));

        assertThat(flightService.findById(FLIGHT_ID).departed()).isFalse();
    }

    @Test
    void findByIdThrowsWhenFlightDoesNotExist() {
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> flightService.findById(FLIGHT_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Flight with id 1 not found");
    }

    @Test
    @SuppressWarnings("unchecked")
    void findAllQueriesRepositoryWithDeterministicSortAndComputesDepartedPerFlight() {
        when(flightRepository.findAll(any(Specification.class), eq(FlightService.DEFAULT_SORT)))
                .thenReturn(List.of(flight(1L, "LH1347", NOW.minusDays(3)), flight(2L, "LO381", FUTURE_DEPARTURE)));

        List<FlightResponse> flights = flightService.findAll("waw", "  ", "one_way");

        assertThat(flights).extracting(FlightResponse::flightNumber, FlightResponse::departed)
                .containsExactly(
                        tuple("LH1347", true),
                        tuple("LO381", false));
        assertThat(FlightService.DEFAULT_SORT).extracting(order -> order.getProperty() + ":" + order.getDirection())
                .containsExactly("departureDateTime:ASC", "flightNumber:ASC");
    }

    @Test
    @SuppressWarnings("unchecked")
    void findAllLoadsReservedSeatsOfAllFlightsWithSingleQueryInNaturalOrder() {
        when(flightRepository.findAll(any(Specification.class), eq(FlightService.DEFAULT_SORT)))
                .thenReturn(List.of(flight(1L, "LO381", FUTURE_DEPARTURE), flight(2L, "FR1902", FUTURE_DEPARTURE),
                        flight(3L, "LO27", FUTURE_DEPARTURE)));
        when(reservationRepository.findReservedSeatsByFlightIds(List.of(1L, 2L, 3L))).thenReturn(List.of(
                reservedSeat(1L, "12B"), reservedSeat(2L, "3C"), reservedSeat(1L, "2A"), reservedSeat(1L, "10A")));

        List<FlightResponse> flights = flightService.findAll(null, null, null);

        assertThat(flights).extracting(FlightResponse::flightNumber, FlightResponse::reservedSeats)
                .containsExactly(
                        tuple("LO381", List.of("2A", "10A", "12B")),
                        tuple("FR1902", List.of("3C")),
                        tuple("LO27", List.of()));
        verify(reservationRepository).findReservedSeatsByFlightIds(List.of(1L, 2L, 3L));
        verify(reservationRepository, never()).findSeatNumbersByFlightId(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void findAllSkipsReservedSeatsQueryWhenNoFlightMatches() {
        when(flightRepository.findAll(any(Specification.class), eq(FlightService.DEFAULT_SORT)))
                .thenReturn(List.of());

        assertThat(flightService.findAll("nowhere", null, null)).isEmpty();
        verifyNoInteractions(reservationRepository);
    }

    @Test
    @SuppressWarnings("unchecked")
    void findAllAcceptsBlankAndCaseInsensitiveTripType() {
        when(flightRepository.findAll(any(Specification.class), eq(FlightService.DEFAULT_SORT)))
                .thenReturn(List.of());

        assertThat(flightService.findAll(null, null, " ")).isEmpty();
        assertThat(flightService.findAll(null, null, " Round_Trip ")).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void findAllRejectsUnknownTripType() {
        assertThatThrownBy(() -> flightService.findAll(null, null, " ONE-WAY "))
                .isInstanceOf(BusinessValidationException.class)
                .hasMessage("Unsupported tripType 'ONE-WAY'; allowed values: ONE_WAY, ROUND_TRIP");
        verify(flightRepository, never()).findAll(any(Specification.class), eq(FlightService.DEFAULT_SORT));
    }

    @Test
    void createSavesOneWayFlight() {
        FlightRequest request = new FlightRequest(" lo381 ", " Warsaw (WAW) ", "London (LHR)", FUTURE_DEPARTURE,
                null, 165, TripType.ONE_WAY);
        when(flightRepository.existsByFlightNumber("LO381")).thenReturn(false);
        when(flightRepository.saveAndFlush(any(Flight.class))).thenAnswer(invocation -> withId(invocation
                .getArgument(0), 42L));

        FlightResponse response = flightService.create(request);

        ArgumentCaptor<Flight> captor = ArgumentCaptor.forClass(Flight.class);
        verify(flightRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue())
                .extracting(Flight::getFlightNumber, Flight::getOrigin, Flight::getDestination,
                        Flight::getDepartureDateTime, Flight::getReturnDepartureDateTime,
                        Flight::getDurationMinutes, Flight::getTripType)
                .containsExactly("LO381", "Warsaw (WAW)", "London (LHR)", FUTURE_DEPARTURE, null, 165,
                        TripType.ONE_WAY);
        assertThat(response).isEqualTo(new FlightResponse(42L, "LO381", "Warsaw (WAW)", "London (LHR)",
                FUTURE_DEPARTURE, null, 165, TripType.ONE_WAY, false, List.of()));
        verifyNoInteractions(reservationRepository);
    }

    @Test
    void createSavesRoundTripFlightWithReturnOneMinuteAfterArrival() {
        LocalDateTime returnDeparture = FUTURE_DEPARTURE.plusMinutes(570 + 1);
        FlightRequest request = new FlightRequest("LO27", "Warsaw (WAW)", "New York (JFK)", FUTURE_DEPARTURE,
                returnDeparture, 570, TripType.ROUND_TRIP);
        when(flightRepository.saveAndFlush(any(Flight.class))).thenAnswer(invocation -> withId(invocation
                .getArgument(0), 7L));

        FlightResponse response = flightService.create(request);

        assertThat(response.tripType()).isEqualTo(TripType.ROUND_TRIP);
        assertThat(response.returnDepartureDateTime()).isEqualTo(returnDeparture);
    }

    @Test
    void createAllowsFlightInThePastAndMarksItAsDeparted() {
        FlightRequest request = oneWayRequest("LH1347", "Gdansk (GDN)", "Frankfurt (FRA)", NOW.minusDays(1));
        when(flightRepository.saveAndFlush(any(Flight.class))).thenAnswer(invocation -> withId(invocation
                .getArgument(0), 3L));

        assertThat(flightService.create(request).departed()).isTrue();
    }

    @Test
    void createRejectsSameOriginAndDestinationIgnoringCase() {
        FlightRequest request = oneWayRequest("LO381", "Warsaw (WAW)", "WARSAW (waw)", FUTURE_DEPARTURE);

        assertBusinessValidationFails(() -> flightService.create(request), "origin and destination must be different");
    }

    @Test
    void createRejectsOneWayFlightWithReturnDeparture() {
        FlightRequest request = new FlightRequest("LO381", "Warsaw (WAW)", "London (LHR)", FUTURE_DEPARTURE,
                FUTURE_DEPARTURE.plusDays(7), 165, TripType.ONE_WAY);

        assertBusinessValidationFails(() -> flightService.create(request),
                "returnDepartureDateTime must be null for ONE_WAY flights");
    }

    @Test
    void createRejectsRoundTripFlightWithoutReturnDeparture() {
        FlightRequest request = new FlightRequest("LO27", "Warsaw (WAW)", "New York (JFK)", FUTURE_DEPARTURE,
                null, 570, TripType.ROUND_TRIP);

        assertBusinessValidationFails(() -> flightService.create(request),
                "returnDepartureDateTime is required for ROUND_TRIP flights");
    }

    @Test
    void createRejectsRoundTripFlightReturningBeforeOutboundArrival() {
        FlightRequest request = new FlightRequest("LO27", "Warsaw (WAW)", "New York (JFK)", FUTURE_DEPARTURE,
                FUTURE_DEPARTURE.minusHours(1), 570, TripType.ROUND_TRIP);

        assertBusinessValidationFails(() -> flightService.create(request), ROUND_TRIP_ARRIVAL_MESSAGE);
    }

    @Test
    void createRejectsRoundTripFlightReturningExactlyAtOutboundArrival() {
        FlightRequest request = new FlightRequest("LO27", "Warsaw (WAW)", "New York (JFK)", FUTURE_DEPARTURE,
                FUTURE_DEPARTURE.plusMinutes(570), 570, TripType.ROUND_TRIP);

        assertBusinessValidationFails(() -> flightService.create(request), ROUND_TRIP_ARRIVAL_MESSAGE);
    }

    @Test
    void createRejectsDuplicateFlightNumber() {
        when(flightRepository.existsByFlightNumber("LO381")).thenReturn(true);

        assertThatThrownBy(() -> flightService.create(oneWayRequest("lo381", "Warsaw (WAW)", "London (LHR)",
                FUTURE_DEPARTURE)))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Flight with flightNumber 'LO381' already exists");
        verify(flightRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateChangesFlightData() {
        Flight flight = flight(FLIGHT_ID, "LO381", FUTURE_DEPARTURE);
        LocalDateTime newDeparture = FUTURE_DEPARTURE.plusDays(1);
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight));
        when(flightRepository.existsByFlightNumberAndIdNot("LO382", FLIGHT_ID)).thenReturn(false);
        when(flightRepository.saveAndFlush(flight)).thenReturn(flight);
        when(reservationRepository.findSeatNumbersByFlightId(FLIGHT_ID)).thenReturn(List.of("12A", "3F"));

        FlightResponse response = flightService.update(FLIGHT_ID, new FlightRequest("lo382", "Warsaw (WAW)",
                "Paris (CDG)", newDeparture, newDeparture.plusDays(3), 140, TripType.ROUND_TRIP));

        assertThat(response).isEqualTo(new FlightResponse(FLIGHT_ID, "LO382", "Warsaw (WAW)", "Paris (CDG)",
                newDeparture, newDeparture.plusDays(3), 140, TripType.ROUND_TRIP, false, List.of("3F", "12A")));
    }

    @Test
    void updateAllowsKeepingOwnFlightNumber() {
        Flight flight = flight(FLIGHT_ID, "LO381", FUTURE_DEPARTURE);
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight));
        when(flightRepository.existsByFlightNumberAndIdNot("LO381", FLIGHT_ID)).thenReturn(false);
        when(flightRepository.saveAndFlush(flight)).thenReturn(flight);

        FlightResponse response = flightService.update(FLIGHT_ID,
                oneWayRequest("LO381", "Warsaw (WAW)", "Oslo (OSL)", FUTURE_DEPARTURE));

        assertThat(response.destination()).isEqualTo("Oslo (OSL)");
    }

    @Test
    void updateRejectsFlightNumberOfAnotherFlight() {
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight(FLIGHT_ID, "LO381",
                FUTURE_DEPARTURE)));
        when(flightRepository.existsByFlightNumberAndIdNot("FR1902", FLIGHT_ID)).thenReturn(true);

        assertThatThrownBy(() -> flightService.update(FLIGHT_ID,
                oneWayRequest("FR1902", "Warsaw (WAW)", "London (LHR)", FUTURE_DEPARTURE)))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Flight with flightNumber 'FR1902' already exists");
        verify(flightRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateThrowsWhenFlightDoesNotExist() {
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> flightService.update(FLIGHT_ID,
                oneWayRequest("LO381", "Warsaw (WAW)", "London (LHR)", FUTURE_DEPARTURE)))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(flightRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateRejectsFlightThatHasAlreadyDeparted() {
        Flight departed = flight(FLIGHT_ID, "LH1347", NOW.minusMinutes(1));
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(departed));

        assertThatThrownBy(() -> flightService.update(FLIGHT_ID,
                oneWayRequest("LH1347", "Gdansk (GDN)", "Frankfurt (FRA)", FUTURE_DEPARTURE)))
                .isInstanceOf(FlightAlreadyDepartedException.class)
                .hasMessage("Flight LH1347 has already departed");
        assertThat(departed.getDepartureDateTime()).isEqualTo(NOW.minusMinutes(1));
        verify(flightRepository, never()).existsByFlightNumberAndIdNot(any(), any());
        verify(flightRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateReportsDepartedFlightBeforeBusinessRuleViolations() {
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight(FLIGHT_ID, "LH1347",
                NOW.minusMinutes(1))));

        assertThatThrownBy(() -> flightService.update(FLIGHT_ID,
                oneWayRequest("LH1347", "Gdansk (GDN)", "GDANSK (gdn)", FUTURE_DEPARTURE)))
                .isInstanceOf(FlightAlreadyDepartedException.class)
                .hasMessage("Flight LH1347 has already departed");
        verify(flightRepository, never()).existsByFlightNumberAndIdNot(any(), any());
        verify(flightRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateAllowsMovingUpcomingFlightIntoThePastAndThenBlocksFurtherUpdates() {
        Flight flight = flight(FLIGHT_ID, "LO381", FUTURE_DEPARTURE);
        LocalDateTime pastDeparture = NOW.minusDays(2);
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight));
        when(flightRepository.existsByFlightNumberAndIdNot("LO381", FLIGHT_ID)).thenReturn(false);
        when(flightRepository.saveAndFlush(flight)).thenReturn(flight);

        FlightResponse response = flightService.update(FLIGHT_ID,
                oneWayRequest("LO381", "Warsaw (WAW)", "London (LHR)", pastDeparture));

        assertThat(response.departureDateTime()).isEqualTo(pastDeparture);
        assertThat(response.departed()).isTrue();
        assertThatThrownBy(() -> flightService.update(FLIGHT_ID,
                oneWayRequest("LO381", "Warsaw (WAW)", "London (LHR)", FUTURE_DEPARTURE)))
                .isInstanceOf(FlightAlreadyDepartedException.class)
                .hasMessage("Flight LO381 has already departed");
        assertThat(flight.getDepartureDateTime()).isEqualTo(pastDeparture);
        verify(flightRepository).saveAndFlush(flight);
    }

    @Test
    void updateRejectsRequestBreakingBusinessRules() {
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight(FLIGHT_ID, "LO381",
                FUTURE_DEPARTURE)));

        assertBusinessValidationFails(() -> flightService.update(FLIGHT_ID, new FlightRequest("LO381",
                        "Warsaw (WAW)", "London (LHR)", FUTURE_DEPARTURE, null, 165, TripType.ROUND_TRIP)),
                "returnDepartureDateTime is required for ROUND_TRIP flights");
    }

    @Test
    void deleteRemovesFlightWithoutReservations() {
        Flight flight = flight(FLIGHT_ID, "LO381", FUTURE_DEPARTURE);
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight));
        when(reservationRepository.countByFlightId(FLIGHT_ID)).thenReturn(0L);

        flightService.delete(FLIGHT_ID);

        verify(flightRepository).delete(flight);
    }

    @Test
    void deleteRejectsFlightWithReservations() {
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight(FLIGHT_ID, "LO381",
                FUTURE_DEPARTURE)));
        when(reservationRepository.countByFlightId(FLIGHT_ID)).thenReturn(3L);

        assertThatThrownBy(() -> flightService.delete(FLIGHT_ID))
                .isInstanceOf(ResourceInUseException.class)
                .hasMessage("Flight with id 1 cannot be deleted because it has 3 reservation(s)");
        verify(flightRepository, never()).delete(any(Flight.class));
    }

    @Test
    void deleteThrowsWhenFlightDoesNotExist() {
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> flightService.delete(FLIGHT_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Flight with id 1 not found");
        verify(flightRepository, never()).delete(any(Flight.class));
        verify(reservationRepository, never()).countByFlightId(any());
    }

    @Test
    void getSeatsReturnsFullCabinLayoutWithAllSeatsAvailable() {
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight(FLIGHT_ID, "LO381",
                FUTURE_DEPARTURE)));

        FlightSeatsResponse seats = flightService.getSeats(FLIGHT_ID);

        assertThat(seats.rows()).containsExactlyElementsOf(IntStream.rangeClosed(1, 20).boxed().toList());
        assertThat(seats.columns()).containsExactly("A", "B", "C", "D", "E", "F");
        assertThat(seats.reservedSeats()).isEmpty();
        assertThat(seats.availableSeatsCount()).isEqualTo(120);
    }

    @Test
    void getSeatsReturnsReservedSeatsInNaturalOrderAndRemainingCount() {
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.of(flight(FLIGHT_ID, "LO381",
                FUTURE_DEPARTURE)));
        when(reservationRepository.findSeatNumbersByFlightId(FLIGHT_ID)).thenReturn(List.of("12B", "2A"));

        FlightSeatsResponse seats = flightService.getSeats(FLIGHT_ID);

        assertThat(seats.reservedSeats()).containsExactly("2A", "12B");
        assertThat(seats.availableSeatsCount()).isEqualTo(118);
    }

    @Test
    void getSeatsThrowsWhenFlightDoesNotExist() {
        when(flightRepository.findById(FLIGHT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> flightService.getSeats(FLIGHT_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Flight with id 1 not found");
        verifyNoInteractions(reservationRepository);
    }

    private void assertBusinessValidationFails(ThrowingCallable call,
            String expectedMessage) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessValidationException.class)
                .hasMessage(expectedMessage);
        verify(flightRepository, never()).existsByFlightNumber(any());
        verify(flightRepository, never()).existsByFlightNumberAndIdNot(any(), any());
        verify(flightRepository, never()).saveAndFlush(any());
    }

    private static FlightRequest oneWayRequest(String flightNumber, String origin, String destination,
            LocalDateTime departure) {
        return new FlightRequest(flightNumber, origin, destination, departure, null, 165, TripType.ONE_WAY);
    }

    private static Flight flight(long id, String flightNumber, LocalDateTime departure) {
        return withId(new Flight(flightNumber, "Warsaw (WAW)", "London (LHR)", departure, null, 165,
                TripType.ONE_WAY), id);
    }

    private static ReservedSeatView reservedSeat(long flightId, String seatNumber) {
        return new ReservedSeatView() {
            @Override
            public Long getFlightId() {
                return flightId;
            }

            @Override
            public String getSeatNumber() {
                return seatNumber;
            }
        };
    }

    private static Flight withId(Flight flight, long id) {
        ReflectionTestUtils.setField(flight, "id", id);
        return flight;
    }
}
