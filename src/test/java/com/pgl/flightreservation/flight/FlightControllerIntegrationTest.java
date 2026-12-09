package com.pgl.flightreservation.flight;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.jdbc.JdbcTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FlightControllerIntegrationTest {

    private static final String BASE_URL = "/api/v1/flights";
    private static final String PROBLEM_TYPE_PREFIX = "urn:pgl:error:";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private Clock clock;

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
    void documentsStatusesAndTripTypeEnumInOpenApi() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/flights'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/flights'].post.responses['200']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/flights/{id}'].delete.responses['204']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/flights/{id}'].delete.responses['200']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/flights'].get.parameters[?(@.name == 'tripType')].schema.enum[*]",
                        containsInAnyOrder("ONE_WAY", "ROUND_TRIP")));
    }

    @Test
    void createsOneWayFlightWithNormalizedData() throws Exception {
        LocalDateTime departure = now.plusDays(7);

        ResultActions result = mockMvc.perform(jsonRequest(post(BASE_URL).param("source", "test"),
                flightJson("  lo381 ", "  Warsaw (WAW) ", " London (LHR)  ", departure, null, 165, "ONE_WAY")));

        long id = extractId(result.andExpect(status().isCreated()));
        result
                .andExpect(header().string(HttpHeaders.LOCATION, endsWith(BASE_URL + "/" + id)))
                .andExpect(jsonPath("$.flightNumber").value("LO381"))
                .andExpect(jsonPath("$.origin").value("Warsaw (WAW)"))
                .andExpect(jsonPath("$.destination").value("London (LHR)"))
                .andExpect(jsonPath("$.departureDateTime").value(iso(departure)))
                .andExpect(jsonPath("$.returnDepartureDateTime").value(nullValue()))
                .andExpect(jsonPath("$.durationMinutes").value(165))
                .andExpect(jsonPath("$.tripType").value("ONE_WAY"))
                .andExpect(jsonPath("$.departed").value(false))
                .andExpect(jsonPath("$.reservedSeats", hasSize(0)));

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT flight_number, created_at, updated_at FROM flights WHERE id = ?", id);
        assertThat(row.get("flight_number")).isEqualTo("LO381");
        assertThat(row.get("created_at")).isNotNull();
        assertThat(row.get("updated_at")).isEqualTo(row.get("created_at"));
    }

    @Test
    void createsRoundTripFlight() throws Exception {
        LocalDateTime departure = now.plusDays(7);
        LocalDateTime returnDeparture = departure.plusDays(14);

        mockMvc.perform(jsonRequest(post(BASE_URL),
                        flightJson("LO27", "Warsaw (WAW)", "New York (JFK)", departure, returnDeparture, 570,
                                "ROUND_TRIP")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tripType").value("ROUND_TRIP"))
                .andExpect(jsonPath("$.returnDepartureDateTime").value(iso(returnDeparture)));
    }

    @Test
    void createsFlightInThePastMarkedAsDeparted() throws Exception {
        long id = createFlight("LH1347", "Gdansk (GDN)", "Frankfurt (FRA)", now.minusDays(7));

        mockMvc.perform(get(BASE_URL + "/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.departed").value(true));
    }

    @Test
    void rejectsInvalidFlightWithFieldErrors() throws Exception {
        ResultActions result = mockMvc.perform(jsonRequest(post(BASE_URL), """
                {"flightNumber": "LO-381", "origin": " ", "destination": "London (LHR)",
                 "departureDateTime": null, "durationMinutes": 14, "tripType": null}
                """));

        expectProblem(result, 400, "validation-failed")
                .andExpect(jsonPath("$.fieldErrors.flightNumber").value("must consist of 2 to 10 letters or digits"))
                .andExpect(jsonPath("$.fieldErrors.origin").value("must not be blank"))
                .andExpect(jsonPath("$.fieldErrors.departureDateTime").value("must not be null"))
                .andExpect(jsonPath("$.fieldErrors.durationMinutes").value("must be greater than or equal to 15"))
                .andExpect(jsonPath("$.fieldErrors.tripType").value("must not be null"))
                .andExpect(jsonPath("$.fieldErrors.destination").doesNotExist());
        assertThat(JdbcTestUtils.countRowsInTable(jdbcTemplate, "flights")).isZero();
    }

    @Test
    void rejectsFlightBreakingBusinessRules() throws Exception {
        LocalDateTime departure = now.plusDays(7);

        expectBusinessValidationFailure(
                flightJson("LO381", "Warsaw (WAW)", " warsaw (waw) ", departure, null, 165, "ONE_WAY"),
                "origin and destination must be different");
        expectBusinessValidationFailure(
                flightJson("LO381", "Warsaw (WAW)", "London (LHR)", departure, departure.plusDays(3), 165,
                        "ONE_WAY"),
                "returnDepartureDateTime must be null for ONE_WAY flights");
        expectBusinessValidationFailure(
                flightJson("LO27", "Warsaw (WAW)", "New York (JFK)", departure, null, 570, "ROUND_TRIP"),
                "returnDepartureDateTime is required for ROUND_TRIP flights");
        expectBusinessValidationFailure(
                flightJson("LO27", "Warsaw (WAW)", "New York (JFK)", departure, departure.plusMinutes(570), 570,
                        "ROUND_TRIP"),
                "returnDepartureDateTime must be after the outbound arrival (departureDateTime + durationMinutes)");
        assertThat(JdbcTestUtils.countRowsInTable(jdbcTemplate, "flights")).isZero();
    }

    @Test
    void rejectsUnreadableRequestBodies() throws Exception {
        expectProblem(mockMvc.perform(jsonRequest(post(BASE_URL), "{\"flightNumber\": ")), 400, "malformed-request")
                .andExpect(jsonPath("$.detail").value("Malformed JSON request body"));
        expectProblem(mockMvc.perform(jsonRequest(post(BASE_URL),
                        flightJson("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7), null, 165, "ONE-WAY"))),
                400, "malformed-request")
                .andExpect(jsonPath("$.detail").value("Invalid value for field 'tripType'"));
        expectProblem(mockMvc.perform(jsonRequest(post(BASE_URL), """
                        {"flightNumber": "LO381", "origin": "Warsaw (WAW)", "destination": "London (LHR)",
                         "departureDateTime": "20.06.2027 08:30", "durationMinutes": 165, "tripType": "ONE_WAY"}
                        """)),
                400, "malformed-request")
                .andExpect(jsonPath("$.detail").value("Invalid value for field 'departureDateTime'"));
    }

    @Test
    void rejectsDuplicateFlightNumberIgnoringCase() throws Exception {
        createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));

        ResultActions result = mockMvc.perform(jsonRequest(post(BASE_URL),
                flightJson(" lo381 ", "Krakow (KRK)", "Paris (CDG)", now.plusDays(8), null, 140, "ONE_WAY")));

        expectProblem(result, 409, "duplicate-resource")
                .andExpect(jsonPath("$.detail").value("Flight with flightNumber 'LO381' already exists"));
        assertThat(JdbcTestUtils.countRowsInTable(jdbcTemplate, "flights")).isEqualTo(1);
    }

    @Test
    void getsFlightById() throws Exception {
        LocalDateTime departure = now.plusDays(7);
        long id = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", departure);

        mockMvc.perform(get(BASE_URL + "/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.flightNumber").value("LO381"))
                .andExpect(jsonPath("$.departureDateTime").value(iso(departure)))
                .andExpect(jsonPath("$.departed").value(false))
                .andExpect(jsonPath("$.reservedSeats", hasSize(0)));
    }

    @Test
    void returnsNotFoundForUnknownFlight() throws Exception {
        expectProblem(mockMvc.perform(get(BASE_URL + "/{id}", 999_999)), 404, "resource-not-found")
                .andExpect(jsonPath("$.detail").value("Flight with id 999999 not found"));
    }

    @Test
    void returnsBadRequestForNonNumericId() throws Exception {
        expectProblem(mockMvc.perform(get(BASE_URL + "/abc")), 400, "type-mismatch");
    }

    @Test
    void listsAllFlightsSortedByDepartureWhenFiltersAreMissingOrBlank() throws Exception {
        createFilterFixtures();

        expectFlightNumbers(get(BASE_URL), "LO27", "FR1902", "LO381", "LH1347");
        expectFlightNumbers(get(BASE_URL).param("origin", "").param("destination", " ").param("tripType", " "),
                "LO27", "FR1902", "LO381", "LH1347");
    }

    @Test
    void breaksDepartureTiesByFlightNumber() throws Exception {
        LocalDateTime sameDeparture = now.plusDays(4);
        createFlight("ZZ900", "Warsaw (WAW)", "London (LHR)", sameDeparture);
        createFlight("MM500", "Krakow (KRK)", "Paris (CDG)", sameDeparture);
        createFlight("AA100", "Gdansk (GDN)", "Oslo (OSL)", sameDeparture);
        createFlight("BB200", "Poznan (POZ)", "Rome (FCO)", now.plusDays(3));

        expectFlightNumbers(get(BASE_URL), "BB200", "AA100", "MM500", "ZZ900");
    }

    @Test
    void filtersFlightsByOriginAndDestinationCaseInsensitively() throws Exception {
        createFilterFixtures();

        expectFlightNumbers(get(BASE_URL).param("origin", " WARSAW "), "LO27", "LO381");
        expectFlightNumbers(get(BASE_URL).param("destination", "lon"), "FR1902", "LO381");
        expectFlightNumbers(get(BASE_URL).param("origin", "(waw)"), "LO27", "LO381");
    }

    @Test
    void filtersFlightsByTripTypeCaseInsensitively() throws Exception {
        createFilterFixtures();

        expectFlightNumbers(get(BASE_URL).param("tripType", "ROUND_TRIP"), "LO27", "LH1347");
        expectFlightNumbers(get(BASE_URL).param("tripType", " one_way "), "FR1902", "LO381");
    }

    @Test
    void combinesAllFiltersWithAndSemantics() throws Exception {
        createFilterFixtures();

        expectFlightNumbers(get(BASE_URL)
                        .param("origin", "warsaw")
                        .param("destination", "london")
                        .param("tripType", "ONE_WAY"),
                "LO381");
        expectFlightNumbers(get(BASE_URL)
                        .param("origin", "warsaw")
                        .param("destination", "london")
                        .param("tripType", "ROUND_TRIP"));
    }

    @Test
    void treatsLikeWildcardsInFiltersLiterally() throws Exception {
        createFlight("XX100", "Test_City 100% (TST)", "Warsaw (WAW)", now.plusDays(1));
        createFlight("XX200", "Gdansk (GDN)", "Warsaw (WAW)", now.plusDays(2));

        expectFlightNumbers(get(BASE_URL).param("origin", "_"), "XX100");
        expectFlightNumbers(get(BASE_URL).param("origin", "%"), "XX100");
        expectFlightNumbers(get(BASE_URL).param("origin", "\\"));
    }

    @Test
    void rejectsUnknownTripTypeFilter() throws Exception {
        expectProblem(mockMvc.perform(get(BASE_URL).param("tripType", "MULTI_CITY")), 400,
                "business-validation-failed")
                .andExpect(jsonPath("$.detail")
                        .value("Unsupported tripType 'MULTI_CITY'; allowed values: ONE_WAY, ROUND_TRIP"));
    }

    @Test
    void returnsSeatMapWithAllSeatsAvailable() throws Exception {
        long id = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));

        mockMvc.perform(get(BASE_URL + "/{id}/seats", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows", hasSize(20)))
                .andExpect(jsonPath("$.rows[0]").value(1))
                .andExpect(jsonPath("$.rows[19]").value(20))
                .andExpect(jsonPath("$.columns", contains("A", "B", "C", "D", "E", "F")))
                .andExpect(jsonPath("$.reservedSeats", hasSize(0)))
                .andExpect(jsonPath("$.availableSeatsCount").value(120));
    }

    @Test
    void returnsReservedSeatsInNaturalOrderInListDetailsAndSeatMap() throws Exception {
        long lo381 = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));
        long fr1902 = createFlight("FR1902", "Krakow (KRK)", "Barcelona (BCN)", now.plusDays(5));
        createFlight("LO27", "Warsaw (WAW)", "Oslo (OSL)", now.plusDays(9));
        long passengerId = insertPassenger("jan.kowalski@example.com");
        insertReservation(lo381, passengerId, "PGL-00000001", "10A");
        insertReservation(lo381, passengerId, "PGL-00000002", "2A");
        insertReservation(lo381, passengerId, "PGL-00000003", "12B");
        insertReservation(lo381, passengerId, "PGL-00000004", "2F");
        insertReservation(fr1902, passengerId, "PGL-00000005", "20F");

        mockMvc.perform(get(BASE_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].flightNumber").value("FR1902"))
                .andExpect(jsonPath("$[0].reservedSeats", contains("20F")))
                .andExpect(jsonPath("$[1].flightNumber").value("LO381"))
                .andExpect(jsonPath("$[1].reservedSeats", contains("2A", "2F", "10A", "12B")))
                .andExpect(jsonPath("$[2].flightNumber").value("LO27"))
                .andExpect(jsonPath("$[2].reservedSeats", hasSize(0)));
        mockMvc.perform(get(BASE_URL + "/{id}", lo381))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservedSeats", contains("2A", "2F", "10A", "12B")));
        mockMvc.perform(get(BASE_URL + "/{id}/seats", lo381))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservedSeats", contains("2A", "2F", "10A", "12B")))
                .andExpect(jsonPath("$.availableSeatsCount").value(116));
    }

    @Test
    void returnsReservedSeatsAfterUpdatingFlight() throws Exception {
        long id = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));
        long passengerId = insertPassenger("jan.kowalski@example.com");
        insertReservation(id, passengerId, "PGL-00000001", "11C");
        insertReservation(id, passengerId, "PGL-00000002", "9C");

        mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id),
                        flightJson("LO381", "Warsaw (WAW)", "Oslo (OSL)", now.plusDays(8), null, 120, "ONE_WAY")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservedSeats", contains("9C", "11C")));
    }

    @Test
    void returnsNotFoundForSeatMapOfUnknownFlight() throws Exception {
        expectProblem(mockMvc.perform(get(BASE_URL + "/{id}/seats", 999_999)), 404, "resource-not-found");
    }

    @Test
    void updatesFlightAndKeepsCreationTimestamp() throws Exception {
        long id = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));
        Timestamp createdAt = timestampColumn(id, "created_at");
        Timestamp olderUpdatedAt = Timestamp.valueOf(LocalDateTime.now(clock).minusMinutes(5));
        jdbcTemplate.update("UPDATE flights SET updated_at = ? WHERE id = ?", olderUpdatedAt, id);
        LocalDateTime departure = now.plusDays(10);
        LocalDateTime returnDeparture = departure.plusDays(5);

        mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id),
                        flightJson(" lo382 ", " Warsaw (WAW) ", " Paris (CDG) ", departure, returnDeparture, 140,
                                "ROUND_TRIP")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.flightNumber").value("LO382"))
                .andExpect(jsonPath("$.origin").value("Warsaw (WAW)"))
                .andExpect(jsonPath("$.destination").value("Paris (CDG)"))
                .andExpect(jsonPath("$.departureDateTime").value(iso(departure)))
                .andExpect(jsonPath("$.returnDepartureDateTime").value(iso(returnDeparture)))
                .andExpect(jsonPath("$.durationMinutes").value(140))
                .andExpect(jsonPath("$.tripType").value("ROUND_TRIP"))
                .andExpect(jsonPath("$.departed").value(false));

        assertThat(timestampColumn(id, "created_at")).isEqualTo(createdAt);
        assertThat(timestampColumn(id, "updated_at")).isAfter(olderUpdatedAt);
        mockMvc.perform(get(BASE_URL + "/{id}", id))
                .andExpect(jsonPath("$.flightNumber").value("LO382"));
    }

    @Test
    void updatesFlightKeepingOwnFlightNumber() throws Exception {
        long id = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));

        mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id),
                        flightJson("lo381", "Warsaw (WAW)", "Oslo (OSL)", now.plusDays(7), null, 120, "ONE_WAY")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flightNumber").value("LO381"))
                .andExpect(jsonPath("$.destination").value("Oslo (OSL)"));
    }

    @Test
    void rejectsUpdateToFlightNumberOfAnotherFlight() throws Exception {
        createFlight("FR1902", "Krakow (KRK)", "Barcelona (BCN)", now.plusDays(5));
        long id = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));

        ResultActions result = mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id),
                flightJson("fr1902", "Warsaw (WAW)", "London (LHR)", now.plusDays(7), null, 165, "ONE_WAY")));

        expectProblem(result, 409, "duplicate-resource")
                .andExpect(jsonPath("$.detail").value("Flight with flightNumber 'FR1902' already exists"));
    }

    @Test
    void allowsMovingUpcomingFlightIntoThePastAndThenRejectsFurtherUpdates() throws Exception {
        long id = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));
        LocalDateTime pastDeparture = now.minusDays(2);

        mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id),
                        flightJson("LO381", "Warsaw (WAW)", "London (LHR)", pastDeparture, null, 165, "ONE_WAY")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.departureDateTime").value(iso(pastDeparture)))
                .andExpect(jsonPath("$.departed").value(true));

        expectProblem(mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id),
                        flightJson("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7), null, 165, "ONE_WAY"))),
                409, "flight-already-departed")
                .andExpect(jsonPath("$.detail").value("Flight LO381 has already departed"));
    }

    @Test
    void rejectsUpdateOfDepartedFlight() throws Exception {
        LocalDateTime pastDeparture = now.minusDays(7);
        long id = createFlight("LH1347", "Gdansk (GDN)", "Frankfurt (FRA)", pastDeparture);

        ResultActions result = mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id),
                flightJson("LH1347", "Gdansk (GDN)", "Frankfurt (FRA)", now.plusDays(7), null, 115, "ONE_WAY")));

        expectProblem(result, 409, "flight-already-departed")
                .andExpect(jsonPath("$.detail").value("Flight LH1347 has already departed"));
        mockMvc.perform(get(BASE_URL + "/{id}", id))
                .andExpect(jsonPath("$.departureDateTime").value(iso(pastDeparture)));
    }

    @Test
    void rejectsInvalidUpdate() throws Exception {
        long id = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));

        expectProblem(mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id),
                        flightJson("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7), null, 1441, "ONE_WAY"))),
                400, "validation-failed")
                .andExpect(jsonPath("$.fieldErrors.durationMinutes").value("must be less than or equal to 1440"));
        expectProblem(mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id),
                        flightJson("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7), null, 165,
                                "ROUND_TRIP"))),
                400, "business-validation-failed");
    }

    @Test
    void returnsNotFoundWhenUpdatingUnknownFlight() throws Exception {
        expectProblem(mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", 999_999),
                        flightJson("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7), null, 165, "ONE_WAY"))),
                404, "resource-not-found");
    }

    @Test
    void deletesFlight() throws Exception {
        long id = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));

        mockMvc.perform(delete(BASE_URL + "/{id}", id))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        expectProblem(mockMvc.perform(get(BASE_URL + "/{id}", id)), 404, "resource-not-found");
    }

    @Test
    void returnsNotFoundWhenDeletingUnknownFlight() throws Exception {
        expectProblem(mockMvc.perform(delete(BASE_URL + "/{id}", 999_999)), 404, "resource-not-found");
    }

    @Test
    void refusesToDeleteFlightWithReservations() throws Exception {
        long id = createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));
        long passengerId = insertPassenger("jan.kowalski@example.com");
        insertReservation(id, passengerId, "PGL-00000001", "12A");
        insertReservation(id, passengerId, "PGL-00000002", "12B");

        expectProblem(mockMvc.perform(delete(BASE_URL + "/{id}", id)), 409, "resource-in-use")
                .andExpect(jsonPath("$.title").value("Resource In Use"))
                .andExpect(jsonPath("$.detail").value(
                        "Flight with id %d cannot be deleted because it has 2 reservation(s)".formatted(id)));
        assertThat(JdbcTestUtils.countRowsInTable(jdbcTemplate, "flights")).isEqualTo(1);
    }

    private void cleanDatabase() {
        JdbcTestUtils.deleteFromTables(jdbcTemplate, "reservations", "passengers", "flights");
    }

    private void createFilterFixtures() throws Exception {
        createFlight("LO381", "Warsaw (WAW)", "London (LHR)", now.plusDays(7));
        createFlight("FR1902", "Krakow (KRK)", "London (STN)", now.plusDays(5));
        createFlightJson(flightJson("LH1347", "London (LHR)", "Warsaw (WAW)", now.plusDays(10),
                now.plusDays(17), 150, "ROUND_TRIP"));
        createFlightJson(flightJson("LO27", "Warsaw (WAW)", "New York (JFK)", now.plusDays(3),
                now.plusDays(17), 570, "ROUND_TRIP"));
    }

    private void expectFlightNumbers(MockHttpServletRequestBuilder request, String... expectedFlightNumbers)
            throws Exception {
        ResultActions result = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(expectedFlightNumbers.length)));
        for (int i = 0; i < expectedFlightNumbers.length; i++) {
            result.andExpect(jsonPath("$[%d].flightNumber".formatted(i)).value(expectedFlightNumbers[i]));
        }
    }

    private void expectBusinessValidationFailure(String json, String expectedDetail) throws Exception {
        expectProblem(mockMvc.perform(jsonRequest(post(BASE_URL), json)), 400, "business-validation-failed")
                .andExpect(jsonPath("$.title").value("Business Validation Failed"))
                .andExpect(jsonPath("$.detail").value(expectedDetail))
                .andExpect(jsonPath("$.fieldErrors").doesNotExist());
    }

    private long createFlight(String flightNumber, String origin, String destination, LocalDateTime departure)
            throws Exception {
        return createFlightJson(flightJson(flightNumber, origin, destination, departure, null, 165, "ONE_WAY"));
    }

    private long createFlightJson(String json) throws Exception {
        return extractId(mockMvc.perform(jsonRequest(post(BASE_URL), json)).andExpect(status().isCreated()));
    }

    private long insertPassenger(String email) {
        LocalDateTime timestamp = LocalDateTime.now(clock);
        jdbcTemplate.update("""
                INSERT INTO passengers (first_name, last_name, email, phone_number, created_at, updated_at)
                VALUES ('Jan', 'Kowalski', ?, '+48 600 123 456', ?, ?)
                """, email, timestamp, timestamp);
        return jdbcTemplate.queryForObject("SELECT id FROM passengers WHERE email = ?", Long.class, email);
    }

    private void insertReservation(long flightId, long passengerId, String reservationNumber, String seatNumber) {
        LocalDateTime timestamp = LocalDateTime.now(clock);
        jdbcTemplate.update("""
                INSERT INTO reservations (reservation_number, flight_id, passenger_id, seat_number,
                                          created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """, reservationNumber, flightId, passengerId, seatNumber, timestamp, timestamp);
    }

    private Timestamp timestampColumn(long id, String column) {
        return jdbcTemplate.queryForObject(
                "SELECT " + column + " FROM flights WHERE id = ?", Timestamp.class, id);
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

    private static String flightJson(String flightNumber, String origin, String destination,
            LocalDateTime departure, LocalDateTime returnDeparture, int durationMinutes, String tripType) {
        return """
                {"flightNumber": "%s", "origin": "%s", "destination": "%s", "departureDateTime": %s,
                 "returnDepartureDateTime": %s, "durationMinutes": %d, "tripType": "%s"}
                """.formatted(flightNumber, origin, destination, quotedOrNull(departure),
                quotedOrNull(returnDeparture), durationMinutes, tripType);
    }

    private static String quotedOrNull(LocalDateTime value) {
        return value != null ? "\"" + iso(value) + "\"" : "null";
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
