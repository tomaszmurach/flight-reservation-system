package com.pgl.flightreservation.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import com.jayway.jsonpath.JsonPath;
import com.pgl.flightreservation.notification.NotificationService;
import com.pgl.flightreservation.notification.ReservationConfirmationMail;
import com.pgl.flightreservation.reservation.dto.ReservationRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.jdbc.JdbcTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Not annotated with {@code @Transactional}: every request commits on its own, so the
 * {@code AFTER_COMMIT} notification listener runs exactly as in production.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReservationControllerIntegrationTest {

    private static final String BASE_URL = "/api/v1/reservations";
    private static final String PROBLEM_TYPE_PREFIX = "urn:pgl:error:";
    private static final String RESERVATION_NUMBER_PATTERN = "^PGL-[0-9A-F]{8}$";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private Clock clock;

    @Autowired
    private ReservationService reservationService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private NotificationService notificationService;

    @MockitoSpyBean
    private ReservationRepository reservationRepository;

    /**
     * Reference point for relative dates, truncated to minutes so that values survive the TIMESTAMP round trip
     * and compare equal to the JSON representation.
     */
    private LocalDateTime now;

    @BeforeEach
    void setUp() {
        cleanDatabase();
        now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MINUTES);
    }

    @AfterEach
    void cleanDatabaseAfterTest() {
        cleanDatabase();
    }

    @Test
    void documentsStatusesAndIntegerIdFiltersInOpenApi() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/reservations'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/reservations'].post.responses['200']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/reservations/{id}'].delete.responses['204']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/reservations/{id}'].delete.responses['200']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/reservations'].get.parameters[?(@.name == 'flightId')]"
                        + ".schema.type", contains("integer")))
                .andExpect(jsonPath("$.paths['/api/v1/reservations'].get.parameters[?(@.name == 'passengerId')]"
                        + ".schema.type", contains("integer")))
                .andExpect(jsonPath("$.paths['/api/v1/reservations'].get.parameters[?(@.name == "
                        + "'reservationNumber')].schema.type", contains("string")));
    }

    @Test
    void createsReservationWithNormalizedSeatAndSendsConfirmationAfterCommit() throws Exception {
        LocalDateTime departure = now.plusDays(7);
        long flightId = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", departure);
        long passengerId = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");

        ResultActions result = mockMvc.perform(jsonRequest(post(BASE_URL).param("source", "test"),
                reservationJson(flightId, passengerId, " 12a ")));

        long id = extractId(result.andExpect(status().isCreated()));
        String reservationNumber = JsonPath.read(result.andReturn().getResponse().getContentAsString(),
                "$.reservationNumber");
        result
                .andExpect(header().string(HttpHeaders.LOCATION, endsWith(BASE_URL + "/" + id)))
                .andExpect(jsonPath("$.reservationNumber", matchesPattern(RESERVATION_NUMBER_PATTERN)))
                .andExpect(jsonPath("$.flightId").value(flightId))
                .andExpect(jsonPath("$.flightNumber").value("LO381"))
                .andExpect(jsonPath("$.origin").value("Warsaw (WAW)"))
                .andExpect(jsonPath("$.destination").value("London (LHR)"))
                .andExpect(jsonPath("$.departureDateTime").value(iso(departure)))
                .andExpect(jsonPath("$.seatNumber").value("12A"))
                .andExpect(jsonPath("$.passengerId").value(passengerId))
                .andExpect(jsonPath("$.passengerFullName").value("Jan Kowalski"))
                .andExpect(jsonPath("$.passengerEmail").value("jan.kowalski@example.com"))
                .andExpect(jsonPath("$.passengerPhoneNumber").value("+48 600 123 456"))
                .andExpect(jsonPath("$.departed").value(false));

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT reservation_number, seat_number, created_at, updated_at FROM reservations WHERE id = ?", id);
        assertThat(row.get("reservation_number")).isEqualTo(reservationNumber);
        assertThat(row.get("seat_number")).isEqualTo("12A");
        assertThat(row.get("created_at")).isNotNull();
        assertThat(row.get("updated_at")).isEqualTo(row.get("created_at"));

        ArgumentCaptor<ReservationConfirmationMail> mail = ArgumentCaptor.forClass(ReservationConfirmationMail.class);
        verify(notificationService).sendReservationConfirmation(mail.capture());
        assertThat(mail.getValue()).isEqualTo(new ReservationConfirmationMail("jan.kowalski@example.com",
                "Jan Kowalski", reservationNumber, "LO381", "Warsaw (WAW)", "London (LHR)", departure, "12A"));
    }

    @Test
    void doesNotSendConfirmationWhenTransactionRollsBack() {
        long flightId = insertFlight("LO381", now.plusDays(7));
        long passengerId = insertPassenger("jan.kowalski@example.com");
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(status -> {
            reservationService.create(new ReservationRequest(flightId, passengerId, "12A"));
            status.setRollbackOnly();
        });

        assertThat(JdbcTestUtils.countRowsInTable(jdbcTemplate, "reservations")).isZero();
        verifyNoInteractions(notificationService);
    }

    @Test
    void sendsConfirmationOnlyAfterOuterTransactionCommits() {
        long flightId = insertFlight("LO381", now.plusDays(7));
        long passengerId = insertPassenger("jan.kowalski@example.com");
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(status -> {
            reservationService.create(new ReservationRequest(flightId, passengerId, "12A"));
            verifyNoInteractions(notificationService);
        });

        verify(notificationService).sendReservationConfirmation(any(ReservationConfirmationMail.class));
    }

    @Test
    void rejectsInvalidReservationWithFieldErrors() throws Exception {
        ResultActions result = mockMvc.perform(jsonRequest(post(BASE_URL), """
                {"flightId": null, "seatNumber": " 21a "}
                """));

        expectProblem(result, 400, "validation-failed")
                .andExpect(jsonPath("$.fieldErrors.flightId").value("must not be null"))
                .andExpect(jsonPath("$.fieldErrors.passengerId").value("must not be null"))
                .andExpect(jsonPath("$.fieldErrors.seatNumber").value("must be a valid seat number from 1A to 20F"));
        assertThat(JdbcTestUtils.countRowsInTable(jdbcTemplate, "reservations")).isZero();
        verifyNoInteractions(notificationService);
    }

    @Test
    void rejectsUnreadableRequestBodies() throws Exception {
        expectProblem(mockMvc.perform(jsonRequest(post(BASE_URL), "{\"flightId\": ")), 400, "malformed-request")
                .andExpect(jsonPath("$.detail").value("Malformed JSON request body"));
        expectProblem(mockMvc.perform(jsonRequest(post(BASE_URL), """
                        {"flightId": "abc", "passengerId": 1, "seatNumber": "1A"}
                        """)),
                400, "malformed-request")
                .andExpect(jsonPath("$.detail").value("Invalid value for field 'flightId'"));
        verifyNoInteractions(notificationService);
    }

    @Test
    void returnsNotFoundForUnknownFlightOrPassenger() throws Exception {
        long flightId = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));
        long passengerId = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");

        expectProblem(mockMvc.perform(jsonRequest(post(BASE_URL), reservationJson(999_999L, passengerId, "1A"))),
                404, "resource-not-found")
                .andExpect(jsonPath("$.detail").value("Flight with id 999999 not found"));
        expectProblem(mockMvc.perform(jsonRequest(post(BASE_URL), reservationJson(flightId, 999_999L, "1A"))),
                404, "resource-not-found")
                .andExpect(jsonPath("$.detail").value("Passenger with id 999999 not found"));
        assertThat(JdbcTestUtils.countRowsInTable(jdbcTemplate, "reservations")).isZero();
        verifyNoInteractions(notificationService);
    }

    @Test
    void rejectsDoubleBookingOfSeat() throws Exception {
        long flightId = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));
        long jan = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");
        long anna = createPassenger("Anna", "Nowak", "anna.nowak@example.com");
        createReservation(flightId, jan, "12A");

        expectProblem(mockMvc.perform(jsonRequest(post(BASE_URL), reservationJson(flightId, anna, " 12a "))),
                409, "seat-already-reserved")
                .andExpect(jsonPath("$.title").value("Seat Already Reserved"))
                .andExpect(jsonPath("$.detail").value("Seat 12A is already reserved for flight LO381"));
        assertThat(JdbcTestUtils.countRowsInTable(jdbcTemplate, "reservations")).isOne();
        verify(notificationService).sendReservationConfirmation(any(ReservationConfirmationMail.class));
    }

    /**
     * Simulates a race in which a concurrent request takes the seat between the service-level check and the
     * insert: the {@code uq_reservations_flight_seat} constraint still rejects the duplicate with 409.
     */
    @Test
    void databaseConstraintRejectsDuplicateSeatWhenServiceCheckLosesRace() throws Exception {
        long flightId = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));
        long jan = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");
        long anna = createPassenger("Anna", "Nowak", "anna.nowak@example.com");
        createReservation(flightId, jan, "12A");
        doReturn(false).when(reservationRepository).existsByFlightIdAndSeatNumber(flightId, "12A");

        expectProblem(mockMvc.perform(jsonRequest(post(BASE_URL), reservationJson(flightId, anna, "12A"))),
                409, "seat-already-reserved")
                .andExpect(jsonPath("$.detail").value("The selected seat is already reserved for this flight"));
        assertThat(JdbcTestUtils.countRowsInTable(jdbcTemplate, "reservations")).isOne();
        verify(notificationService).sendReservationConfirmation(any(ReservationConfirmationMail.class));
    }

    @Test
    void allowsSameSeatOnDifferentFlightsAndSeveralSeatsForOnePassenger() throws Exception {
        long lo381 = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));
        long fr1902 = createFlight("FR1902", "Krakow (KRK)", "Barcelona (BCN)", now.plusDays(8));
        long passengerId = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");

        createReservation(lo381, passengerId, "12A");
        createReservation(lo381, passengerId, "12B");
        createReservation(fr1902, passengerId, "12A");

        assertThat(JdbcTestUtils.countRowsInTable(jdbcTemplate, "reservations")).isEqualTo(3);
    }

    @Test
    void rejectsReservationForDepartedFlight() throws Exception {
        long flightId = createFlight("LH1347", "Gdansk (GDN)", "Frankfurt (FRA)", now.minusDays(7));
        long passengerId = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");

        expectProblem(mockMvc.perform(jsonRequest(post(BASE_URL), reservationJson(flightId, passengerId, "1A"))),
                409, "flight-already-departed")
                .andExpect(jsonPath("$.detail").value("Flight LH1347 has already departed"));
        assertThat(JdbcTestUtils.countRowsInTable(jdbcTemplate, "reservations")).isZero();
        verifyNoInteractions(notificationService);
    }

    @Test
    void getsReservationByIdIncludingDepartedFlag() throws Exception {
        LocalDateTime departure = now.minusDays(3);
        long flightId = insertFlight("LH1347", departure);
        long passengerId = insertPassenger("jan.kowalski@example.com");
        long id = insertReservation(flightId, passengerId, "PGL-A1C5E3F7", "7F");

        mockMvc.perform(get(BASE_URL + "/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.reservationNumber").value("PGL-A1C5E3F7"))
                .andExpect(jsonPath("$.flightNumber").value("LH1347"))
                .andExpect(jsonPath("$.departureDateTime").value(iso(departure)))
                .andExpect(jsonPath("$.seatNumber").value("7F"))
                .andExpect(jsonPath("$.passengerFullName").value("Jan Kowalski"))
                .andExpect(jsonPath("$.departed").value(true));
    }

    @Test
    void returnsNotFoundForUnknownReservation() throws Exception {
        expectProblem(mockMvc.perform(get(BASE_URL + "/{id}", 999_999)), 404, "resource-not-found")
                .andExpect(jsonPath("$.detail").value("Reservation with id 999999 not found"));
    }

    @Test
    void returnsBadRequestForNonNumericId() throws Exception {
        expectProblem(mockMvc.perform(get(BASE_URL + "/abc")), 400, "type-mismatch");
    }

    /**
     * The blank-id editor is limited to the {@code flightId} / {@code passengerId} query parameters, so a blank
     * path segment is rejected by Spring MVC before reaching the service instead of being looked up as
     * {@code null}.
     */
    @Test
    void rejectsBlankPathIdWithoutQueryingRepository() throws Exception {
        for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[] {
                get(BASE_URL + "/{id}", " "), delete(BASE_URL + "/{id}", " ")}) {
            mockMvc.perform(request)
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.detail").value("Required path variable 'id' is not present."));
        }
        verify(reservationRepository, never()).findWithDetailsById(any());
    }

    @Test
    void listsReservationsSortedByDepartureFlightNumberAndId() throws Exception {
        createFilterFixtures();

        expectReservationNumbers(get(BASE_URL),
                "PGL-B0000003", "PGL-A0000001", "PGL-A0000002", "PGL-C0000004", "PGL-C0000005");
    }

    @Test
    void ignoresMissingOrBlankFilters() throws Exception {
        createFilterFixtures();

        expectReservationNumbers(get(BASE_URL)
                        .param("flightId", "")
                        .param("passengerId", " ")
                        .param("reservationNumber", "  "),
                "PGL-B0000003", "PGL-A0000001", "PGL-A0000002", "PGL-C0000004", "PGL-C0000005");
    }

    @Test
    void filtersReservationsByFlightPassengerAndReservationNumber() throws Exception {
        Fixtures fixtures = createFilterFixtures();

        expectReservationNumbers(get(BASE_URL).param("flightId", String.valueOf(fixtures.lo381())),
                "PGL-C0000004", "PGL-C0000005");
        expectReservationNumbers(get(BASE_URL).param("passengerId", String.valueOf(fixtures.anna())),
                "PGL-A0000002", "PGL-C0000005");
        expectReservationNumbers(get(BASE_URL).param("reservationNumber", " pgl-a "),
                "PGL-A0000001", "PGL-A0000002");
    }

    @Test
    void combinesAllFiltersWithAndSemantics() throws Exception {
        Fixtures fixtures = createFilterFixtures();

        expectReservationNumbers(get(BASE_URL)
                        .param("flightId", String.valueOf(fixtures.lo381()))
                        .param("passengerId", String.valueOf(fixtures.anna())),
                "PGL-C0000005");
        expectReservationNumbers(get(BASE_URL)
                        .param("flightId", String.valueOf(fixtures.lo381()))
                        .param("passengerId", String.valueOf(fixtures.anna()))
                        .param("reservationNumber", "c0000005"),
                "PGL-C0000005");
        expectReservationNumbers(get(BASE_URL)
                        .param("flightId", String.valueOf(fixtures.lo381()))
                        .param("passengerId", String.valueOf(fixtures.anna()))
                        .param("reservationNumber", "pgl-a"));
        expectReservationNumbers(get(BASE_URL)
                        .param("flightId", String.valueOf(fixtures.fr1902()))
                        .param("reservationNumber", "-a0"),
                "PGL-A0000001", "PGL-A0000002");
    }

    @Test
    void treatsLikeWildcardsInReservationNumberFilterLiterally() throws Exception {
        createFilterFixtures();

        expectReservationNumbers(get(BASE_URL).param("reservationNumber", "%"));
        expectReservationNumbers(get(BASE_URL).param("reservationNumber", "PGL_"));
        expectReservationNumbers(get(BASE_URL).param("reservationNumber", "\\"));
    }

    @Test
    void rejectsNonNumericIdFilters() throws Exception {
        expectProblem(mockMvc.perform(get(BASE_URL).param("flightId", "abc")), 400, "type-mismatch")
                .andExpect(jsonPath("$.detail").value("Parameter 'flightId' has invalid value 'abc'; expected type Long"));
        expectProblem(mockMvc.perform(get(BASE_URL).param("passengerId", "1x")), 400, "type-mismatch");
    }

    @Test
    void updatesSeatAndKeepsCreationTimestampAndReservationNumberWithoutSendingMail() throws Exception {
        long flightId = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));
        long passengerId = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");
        long id = createReservation(flightId, passengerId, "12A");
        String reservationNumber = jdbcTemplate.queryForObject(
                "SELECT reservation_number FROM reservations WHERE id = ?", String.class, id);
        Timestamp createdAt = timestampColumn(id, "created_at");
        Timestamp olderUpdatedAt = Timestamp.valueOf(LocalDateTime.now(clock).minusMinutes(5));
        jdbcTemplate.update("UPDATE reservations SET updated_at = ? WHERE id = ?", olderUpdatedAt, id);

        mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id), reservationJson(flightId, passengerId, " 14c ")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.reservationNumber").value(reservationNumber))
                .andExpect(jsonPath("$.seatNumber").value("14C"));

        assertThat(timestampColumn(id, "created_at")).isEqualTo(createdAt);
        assertThat(timestampColumn(id, "updated_at")).isAfter(olderUpdatedAt);
        verify(notificationService).sendReservationConfirmation(any(ReservationConfirmationMail.class));
    }

    @Test
    void updatesReservationKeepingItsOwnSeatWithoutFalseConflict() throws Exception {
        long flightId = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));
        long jan = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");
        long anna = createPassenger("Anna", "Nowak", "anna.nowak@example.com");
        long id = createReservation(flightId, jan, "12A");

        mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id), reservationJson(flightId, anna, "12a")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.seatNumber").value("12A"))
                .andExpect(jsonPath("$.passengerId").value(anna))
                .andExpect(jsonPath("$.passengerFullName").value("Anna Nowak"));
    }

    @Test
    void movesReservationToAnotherFlightAndPassengerAndUpdatesSeatMaps() throws Exception {
        long lo381 = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));
        LocalDateTime fr1902Departure = now.plusDays(8);
        long fr1902 = createFlight("FR1902", "Krakow (KRK)", "Barcelona (BCN)", fr1902Departure);
        long jan = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");
        long anna = createPassenger("Anna", "Nowak", "anna.nowak@example.com");
        long id = createReservation(lo381, jan, "12A");
        createReservation(fr1902, jan, "10A");

        mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id), reservationJson(fr1902, anna, "2A")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flightId").value(fr1902))
                .andExpect(jsonPath("$.flightNumber").value("FR1902"))
                .andExpect(jsonPath("$.origin").value("Krakow (KRK)"))
                .andExpect(jsonPath("$.departureDateTime").value(iso(fr1902Departure)))
                .andExpect(jsonPath("$.passengerId").value(anna))
                .andExpect(jsonPath("$.passengerEmail").value("anna.nowak@example.com"))
                .andExpect(jsonPath("$.seatNumber").value("2A"));

        mockMvc.perform(get("/api/v1/flights/{id}/seats", lo381))
                .andExpect(jsonPath("$.reservedSeats", hasSize(0)))
                .andExpect(jsonPath("$.availableSeatsCount").value(120));
        mockMvc.perform(get("/api/v1/flights/{id}/seats", fr1902))
                .andExpect(jsonPath("$.reservedSeats", contains("2A", "10A")))
                .andExpect(jsonPath("$.availableSeatsCount").value(118));
    }

    @Test
    void rejectsUpdateToSeatReservedByAnotherReservation() throws Exception {
        long flightId = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));
        long passengerId = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");
        long id = createReservation(flightId, passengerId, "12A");
        createReservation(flightId, passengerId, "14B");

        expectProblem(mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id),
                        reservationJson(flightId, passengerId, "14b"))),
                409, "seat-already-reserved")
                .andExpect(jsonPath("$.detail").value("Seat 14B is already reserved for flight LO381"));
        mockMvc.perform(get(BASE_URL + "/{id}", id))
                .andExpect(jsonPath("$.seatNumber").value("12A"));
    }

    @Test
    void rejectsUpdateAndCancellationOfReservationOnDepartedFlight() throws Exception {
        long departedFlightId = insertFlight("LH1347", now.minusDays(7));
        long upcomingFlightId = insertFlight("LO381", now.plusDays(7));
        long passengerId = insertPassenger("jan.kowalski@example.com");
        long id = insertReservation(departedFlightId, passengerId, "PGL-A1C5E3F7", "7F");

        expectProblem(mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id),
                        reservationJson(upcomingFlightId, passengerId, "7F"))),
                409, "flight-already-departed")
                .andExpect(jsonPath("$.detail").value("Flight LH1347 has already departed"));
        expectProblem(mockMvc.perform(delete(BASE_URL + "/{id}", id)), 409, "flight-already-departed")
                .andExpect(jsonPath("$.detail").value("Flight LH1347 has already departed"));

        mockMvc.perform(get(BASE_URL + "/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flightId").value(departedFlightId))
                .andExpect(jsonPath("$.departed").value(true));
    }

    @Test
    void rejectsMovingReservationToDepartedFlight() throws Exception {
        long upcomingFlightId = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));
        long departedFlightId = createFlight("LH1347", "Gdansk (GDN)", "Frankfurt (FRA)", now.minusDays(7));
        long passengerId = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");
        long id = createReservation(upcomingFlightId, passengerId, "12A");

        expectProblem(mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id),
                        reservationJson(departedFlightId, passengerId, "12A"))),
                409, "flight-already-departed")
                .andExpect(jsonPath("$.detail").value("Flight LH1347 has already departed"));
        mockMvc.perform(get(BASE_URL + "/{id}", id))
                .andExpect(jsonPath("$.flightId").value(upcomingFlightId));
    }

    @Test
    void rejectsInvalidUpdateAndUnknownResources() throws Exception {
        long flightId = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));
        long passengerId = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");
        long id = createReservation(flightId, passengerId, "12A");

        expectProblem(mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id),
                        reservationJson(flightId, passengerId, "1G"))),
                400, "validation-failed")
                .andExpect(jsonPath("$.fieldErrors.seatNumber").value("must be a valid seat number from 1A to 20F"));
        expectProblem(mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", 999_999),
                        reservationJson(flightId, passengerId, "1A"))),
                404, "resource-not-found")
                .andExpect(jsonPath("$.detail").value("Reservation with id 999999 not found"));
        expectProblem(mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id),
                        reservationJson(999_999L, passengerId, "1A"))),
                404, "resource-not-found")
                .andExpect(jsonPath("$.detail").value("Flight with id 999999 not found"));
        expectProblem(mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id),
                        reservationJson(flightId, 999_999L, "1A"))),
                404, "resource-not-found")
                .andExpect(jsonPath("$.detail").value("Passenger with id 999999 not found"));
    }

    @Test
    void cancelsReservationAndReleasesSeat() throws Exception {
        long flightId = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));
        long passengerId = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");
        long id = createReservation(flightId, passengerId, "12A");
        mockMvc.perform(get("/api/v1/flights/{id}/seats", flightId))
                .andExpect(jsonPath("$.reservedSeats", contains("12A")))
                .andExpect(jsonPath("$.availableSeatsCount").value(119));

        mockMvc.perform(delete(BASE_URL + "/{id}", id))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        expectProblem(mockMvc.perform(get(BASE_URL + "/{id}", id)), 404, "resource-not-found");
        mockMvc.perform(get("/api/v1/flights/{id}/seats", flightId))
                .andExpect(jsonPath("$.reservedSeats", hasSize(0)))
                .andExpect(jsonPath("$.availableSeatsCount").value(120));
        createReservation(flightId, passengerId, "12A");
    }

    @Test
    void returnsNotFoundWhenCancellingUnknownReservation() throws Exception {
        expectProblem(mockMvc.perform(delete(BASE_URL + "/{id}", 999_999)), 404, "resource-not-found");
    }

    @Test
    void blocksDeletionOfFlightAndPassengerWithReservations() throws Exception {
        long flightId = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));
        long passengerId = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");
        createReservation(flightId, passengerId, "12A");

        expectProblem(mockMvc.perform(delete("/api/v1/flights/{id}", flightId)), 409, "resource-in-use");
        expectProblem(mockMvc.perform(delete("/api/v1/passengers/{id}", passengerId)), 409, "resource-in-use");
        assertThat(JdbcTestUtils.countRowsInTable(jdbcTemplate, "flights")).isOne();
        assertThat(JdbcTestUtils.countRowsInTable(jdbcTemplate, "passengers")).isOne();
    }

    private record Fixtures(long lo381, long fr1902, long anna) {
    }

    /**
     * Five reservations whose expected default order differs from their insertion order:
     * LO27 (+2 days) before FR1902 and LO381 (both +5 days, tie broken by flight number), then by id.
     */
    private Fixtures createFilterFixtures() {
        LocalDateTime sameDeparture = now.plusDays(5);
        long lo381 = insertFlight("LO381", sameDeparture);
        long fr1902 = insertFlight("FR1902", sameDeparture);
        long lo27 = insertFlight("LO27", now.plusDays(2));
        long jan = insertPassenger("jan.kowalski@example.com");
        long anna = insertPassenger("anna.nowak@example.com");
        insertReservation(lo381, jan, "PGL-C0000004", "1A");
        insertReservation(fr1902, jan, "PGL-A0000001", "10A");
        insertReservation(lo381, anna, "PGL-C0000005", "2A");
        insertReservation(fr1902, anna, "PGL-A0000002", "2A");
        insertReservation(lo27, jan, "PGL-B0000003", "3C");
        return new Fixtures(lo381, fr1902, anna);
    }

    private void expectReservationNumbers(MockHttpServletRequestBuilder request, String... expectedNumbers)
            throws Exception {
        ResultActions result = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(expectedNumbers.length)));
        for (int i = 0; i < expectedNumbers.length; i++) {
            result.andExpect(jsonPath("$[%d].reservationNumber".formatted(i)).value(expectedNumbers[i]));
        }
    }

    private void cleanDatabase() {
        JdbcTestUtils.deleteFromTables(jdbcTemplate, "reservations", "passengers", "flights");
    }

    private long createFlight(String flightNumber, String origin, String destination, LocalDateTime departure)
            throws Exception {
        String json = """
                {"flightNumber": "%s", "origin": "%s", "destination": "%s", "departureDateTime": "%s",
                 "returnDepartureDateTime": null, "durationMinutes": 165, "tripType": "ONE_WAY"}
                """.formatted(flightNumber, origin, destination, iso(departure));
        return extractId(mockMvc.perform(jsonRequest(post("/api/v1/flights"), json)).andExpect(status().isCreated()));
    }

    private long createPassenger(String firstName, String lastName, String email) throws Exception {
        String json = """
                {"firstName": "%s", "lastName": "%s", "email": "%s", "phoneNumber": "+48 600 123 456"}
                """.formatted(firstName, lastName, email);
        return extractId(mockMvc.perform(jsonRequest(post("/api/v1/passengers"), json))
                .andExpect(status().isCreated()));
    }

    private long createReservation(long flightId, long passengerId, String seatNumber) throws Exception {
        return extractId(mockMvc.perform(jsonRequest(post(BASE_URL), reservationJson(flightId, passengerId,
                        seatNumber)))
                .andExpect(status().isCreated()));
    }

    private long insertFlight(String flightNumber, LocalDateTime departure) {
        LocalDateTime timestamp = LocalDateTime.now(clock);
        jdbcTemplate.update("""
                INSERT INTO flights (flight_number, origin, destination, departure_date_time, duration_minutes,
                                     trip_type, created_at, updated_at)
                VALUES (?, 'Warsaw (WAW)', 'London (LHR)', ?, 165, 'ONE_WAY', ?, ?)
                """, flightNumber, departure, timestamp, timestamp);
        return jdbcTemplate.queryForObject("SELECT id FROM flights WHERE flight_number = ?", Long.class,
                flightNumber);
    }

    private long insertPassenger(String email) {
        LocalDateTime timestamp = LocalDateTime.now(clock);
        jdbcTemplate.update("""
                INSERT INTO passengers (first_name, last_name, email, phone_number, created_at, updated_at)
                VALUES ('Jan', 'Kowalski', ?, '+48 600 123 456', ?, ?)
                """, email, timestamp, timestamp);
        return jdbcTemplate.queryForObject("SELECT id FROM passengers WHERE email = ?", Long.class, email);
    }

    private long insertReservation(long flightId, long passengerId, String reservationNumber, String seatNumber) {
        LocalDateTime timestamp = LocalDateTime.now(clock);
        jdbcTemplate.update("""
                INSERT INTO reservations (reservation_number, flight_id, passenger_id, seat_number,
                                          created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """, reservationNumber, flightId, passengerId, seatNumber, timestamp, timestamp);
        return jdbcTemplate.queryForObject("SELECT id FROM reservations WHERE reservation_number = ?", Long.class,
                reservationNumber);
    }

    private Timestamp timestampColumn(long id, String column) {
        return jdbcTemplate.queryForObject(
                "SELECT " + column + " FROM reservations WHERE id = ?", Timestamp.class, id);
    }

    private static String reservationJson(Long flightId, Long passengerId, String seatNumber) {
        return """
                {"flightId": %s, "passengerId": %s, "seatNumber": "%s"}
                """.formatted(flightId, passengerId, seatNumber);
    }

    private static String iso(LocalDateTime value) {
        return value.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }

    private static long extractId(ResultActions result) throws Exception {
        Number id = JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
        return id.longValue();
    }

    private static MockHttpServletRequestBuilder jsonRequest(MockHttpServletRequestBuilder builder, String json) {
        return builder.contentType(MediaType.APPLICATION_JSON).content(json);
    }

    private static ResultActions expectProblem(ResultActions result, int status, String errorCode)
            throws Exception {
        return result
                .andExpect(status().is(status))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value(PROBLEM_TYPE_PREFIX + errorCode))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.timestamp").exists());
    }
}
