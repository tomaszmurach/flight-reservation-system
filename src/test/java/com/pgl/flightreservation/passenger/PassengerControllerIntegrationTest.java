package com.pgl.flightreservation.passenger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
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
class PassengerControllerIntegrationTest {

    private static final String BASE_URL = "/api/v1/passengers";
    private static final String PROBLEM_TYPE_PREFIX = "urn:pgl:error:";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private Clock clock;

    @BeforeEach
    void cleanDatabaseBeforeTest() {
        cleanDatabase();
    }

    @AfterEach
    void cleanDatabaseAfterTest() {
        cleanDatabase();
    }

    @Test
    void locationHeaderOmitsQueryParametersOfCreateRequest() throws Exception {
        ResultActions result = mockMvc.perform(jsonRequest(post(BASE_URL).param("source", "test"),
                passengerJson("Jan", "Kowalski", "jan.kowalski@example.com", "600123456")));

        long id = extractId(result.andExpect(status().isCreated()));
        result.andExpect(header().string(HttpHeaders.LOCATION, endsWith(BASE_URL + "/" + id)));
    }

    @Test
    void documentsCreatedAndNoContentStatusesInOpenApi() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/passengers'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/passengers'].post.responses['200']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/passengers/{id}'].delete.responses['204']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/passengers/{id}'].delete.responses['200']").doesNotExist());
    }

    @Test
    void createsPassengerWithNormalizedData() throws Exception {
        ResultActions result = mockMvc.perform(jsonRequest(post(BASE_URL),
                passengerJson("  Jan ", " Kowalski  ", "  Jan.KOWALSKI@Example.COM ", "  +48 600 123 456 ")));

        long id = extractId(result.andExpect(status().isCreated()));
        result
                .andExpect(header().string(HttpHeaders.LOCATION, endsWith(BASE_URL + "/" + id)))
                .andExpect(jsonPath("$.firstName").value("Jan"))
                .andExpect(jsonPath("$.lastName").value("Kowalski"))
                .andExpect(jsonPath("$.email").value("jan.kowalski@example.com"))
                .andExpect(jsonPath("$.phoneNumber").value("+48 600 123 456"));

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT email, created_at, updated_at FROM passengers WHERE id = ?", id);
        assertThat(row.get("email")).isEqualTo("jan.kowalski@example.com");
        assertThat(row.get("created_at")).isNotNull();
        assertThat(row.get("updated_at")).isEqualTo(row.get("created_at"));
    }

    @Test
    void rejectsInvalidPassengerWithFieldErrors() throws Exception {
        ResultActions result = mockMvc.perform(jsonRequest(post(BASE_URL), """
                {"firstName": null, "lastName": "K", "email": "not-an-email", "phoneNumber": "12345"}
                """));

        expectProblem(result, 400, "validation-failed")
                .andExpect(jsonPath("$.fieldErrors.firstName").value("must not be blank"))
                .andExpect(jsonPath("$.fieldErrors.lastName").value("size must be between 2 and 100"))
                .andExpect(jsonPath("$.fieldErrors.email").value("must be a well-formed email address"))
                .andExpect(jsonPath("$.fieldErrors.phoneNumber").exists());
        assertThat(JdbcTestUtils.countRowsInTable(jdbcTemplate, "passengers")).isZero();
    }

    @Test
    void joinsMultipleViolationsOfBlankFieldInFieldErrors() throws Exception {
        ResultActions result = mockMvc.perform(jsonRequest(post(BASE_URL),
                passengerJson("   ", "Kowalski", "jan@example.com", "600123456")));

        expectProblem(result, 400, "validation-failed")
                .andExpect(jsonPath("$.fieldErrors.firstName")
                        .value("must not be blank; size must be between 2 and 100"));
    }

    @Test
    void returnsEnglishValidationMessagesRegardlessOfAcceptLanguage() throws Exception {
        ResultActions result = mockMvc.perform(jsonRequest(post(BASE_URL), """
                {"firstName": null, "lastName": "K", "email": "not-an-email", "phoneNumber": "600123456"}
                """).header(HttpHeaders.ACCEPT_LANGUAGE, "pl-PL"));

        expectProblem(result, 400, "validation-failed")
                .andExpect(jsonPath("$.fieldErrors.firstName").value("must not be blank"))
                .andExpect(jsonPath("$.fieldErrors.lastName").value("size must be between 2 and 100"))
                .andExpect(jsonPath("$.fieldErrors.email").value("must be a well-formed email address"));
    }

    @Test
    void rejectsMalformedJson() throws Exception {
        expectProblem(mockMvc.perform(jsonRequest(post(BASE_URL), "{\"firstName\": ")), 400, "malformed-request");
    }

    @Test
    void rejectsDuplicateEmailIgnoringCase() throws Exception {
        createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");

        ResultActions result = mockMvc.perform(jsonRequest(post(BASE_URL),
                passengerJson("Janek", "Kowalski", "  JAN.Kowalski@EXAMPLE.com ", "600123456")));

        expectProblem(result, 409, "duplicate-resource")
                .andExpect(jsonPath("$.detail")
                        .value("Passenger with email 'jan.kowalski@example.com' already exists"));
        assertThat(JdbcTestUtils.countRowsInTable(jdbcTemplate, "passengers")).isOne();
    }

    @Test
    void getsPassengerById() throws Exception {
        long id = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");

        mockMvc.perform(get(BASE_URL + "/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.firstName").value("Jan"))
                .andExpect(jsonPath("$.lastName").value("Kowalski"))
                .andExpect(jsonPath("$.email").value("jan.kowalski@example.com"))
                .andExpect(jsonPath("$.phoneNumber").value("+48 600 123 456"))
                .andExpect(jsonPath("$.createdAt").doesNotExist());
    }

    @Test
    void returnsNotFoundForUnknownPassenger() throws Exception {
        expectProblem(mockMvc.perform(get(BASE_URL + "/{id}", 999_999)), 404, "resource-not-found")
                .andExpect(jsonPath("$.detail").value("Passenger with id 999999 not found"));
    }

    @Test
    void returnsBadRequestForNonNumericId() throws Exception {
        expectProblem(mockMvc.perform(get(BASE_URL + "/abc")), 400, "type-mismatch");
    }

    @Test
    void listsAllPassengersSortedByNameWhenSearchIsMissingOrBlank() throws Exception {
        createSearchFixtures();

        for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[] {
                get(BASE_URL),
                get(BASE_URL).param("search", ""),
                get(BASE_URL).param("search", " ")}) {
            mockMvc.perform(request)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(3)))
                    .andExpect(jsonPath("$[0].lastName").value("Kowalski"))
                    .andExpect(jsonPath("$[1].lastName").value("Nowak"))
                    .andExpect(jsonPath("$[2].lastName").value("Zielinski"));
        }
    }

    @Test
    void filtersPassengersBySearchTermCaseInsensitively() throws Exception {
        createSearchFixtures();

        expectSearchResult("KOW", "jan.kowalski@example.com");
        expectSearchResult("anna", "anna.nowak@example.com");
        expectSearchResult("  nowak  ", "anna.nowak@example.com");
        expectSearchResult("EXAMPLE.ORG", "pz_travel@example.org");
        expectSearchResult("no-such-passenger");
    }

    @Test
    void treatsLikeWildcardsInSearchTermLiterally() throws Exception {
        createSearchFixtures();

        expectSearchResult("%");
        expectSearchResult("_", "pz_travel@example.org");
        expectSearchResult("\\");
    }

    @Test
    void updatesPassengerAndKeepsCreationTimestamp() throws Exception {
        long id = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");
        Timestamp createdAt = timestampColumn(id, "created_at");
        Timestamp olderUpdatedAt = Timestamp.valueOf(LocalDateTime.now(clock).minusMinutes(5));
        jdbcTemplate.update("UPDATE passengers SET updated_at = ? WHERE id = ?", olderUpdatedAt, id);

        mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id),
                        passengerJson(" Janusz ", "Kowalczyk", " Janusz.K@Example.com ", " 600 700 800 ")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.firstName").value("Janusz"))
                .andExpect(jsonPath("$.lastName").value("Kowalczyk"))
                .andExpect(jsonPath("$.email").value("janusz.k@example.com"))
                .andExpect(jsonPath("$.phoneNumber").value("600 700 800"));

        assertThat(timestampColumn(id, "created_at")).isEqualTo(createdAt);
        assertThat(timestampColumn(id, "updated_at")).isAfter(olderUpdatedAt);
        mockMvc.perform(get(BASE_URL + "/{id}", id))
                .andExpect(jsonPath("$.email").value("janusz.k@example.com"));
    }

    @Test
    void updatesPassengerKeepingOwnEmail() throws Exception {
        long id = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");

        mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id),
                        passengerJson("Jan", "Kowalski-Nowak", "JAN.KOWALSKI@example.com", "600123456")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastName").value("Kowalski-Nowak"))
                .andExpect(jsonPath("$.email").value("jan.kowalski@example.com"));
    }

    @Test
    void rejectsUpdateToEmailOfAnotherPassenger() throws Exception {
        createPassenger("Anna", "Nowak", "anna.nowak@example.com");
        long id = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");

        ResultActions result = mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id),
                passengerJson("Jan", "Kowalski", "Anna.Nowak@example.com", "600123456")));

        expectProblem(result, 409, "duplicate-resource");
        mockMvc.perform(get(BASE_URL + "/{id}", id))
                .andExpect(jsonPath("$.email").value("jan.kowalski@example.com"));
    }

    @Test
    void rejectsInvalidUpdate() throws Exception {
        long id = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");

        ResultActions result = mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", id),
                passengerJson("Jan", "Kowalski", "not-an-email", "600123456")));

        expectProblem(result, 400, "validation-failed")
                .andExpect(jsonPath("$.fieldErrors.email").value("must be a well-formed email address"));
    }

    @Test
    void returnsNotFoundWhenUpdatingUnknownPassenger() throws Exception {
        ResultActions result = mockMvc.perform(jsonRequest(put(BASE_URL + "/{id}", 999_999),
                passengerJson("Jan", "Kowalski", "jan.kowalski@example.com", "600123456")));

        expectProblem(result, 404, "resource-not-found");
    }

    @Test
    void deletesPassenger() throws Exception {
        long id = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");

        mockMvc.perform(delete(BASE_URL + "/{id}", id))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        expectProblem(mockMvc.perform(get(BASE_URL + "/{id}", id)), 404, "resource-not-found");
    }

    @Test
    void returnsNotFoundWhenDeletingUnknownPassenger() throws Exception {
        expectProblem(mockMvc.perform(delete(BASE_URL + "/{id}", 999_999)), 404, "resource-not-found");
    }

    @Test
    void refusesToDeletePassengerWithReservations() throws Exception {
        long passengerId = createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");
        insertReservation(passengerId);

        expectProblem(mockMvc.perform(delete(BASE_URL + "/{id}", passengerId)), 409, "resource-in-use")
                .andExpect(jsonPath("$.title").value("Resource In Use"))
                .andExpect(jsonPath("$.detail").value(
                        "Passenger with id %d cannot be deleted because it has 1 reservation(s)".formatted(passengerId)));
        assertThat(JdbcTestUtils.countRowsInTable(jdbcTemplate, "passengers")).isOne();
    }

    private void cleanDatabase() {
        JdbcTestUtils.deleteFromTables(jdbcTemplate, "reservations", "passengers", "flights");
    }

    private void createSearchFixtures() throws Exception {
        createPassenger("Piotr", "Zielinski", "pz_travel@example.org");
        createPassenger("Anna", "Nowak", "anna.nowak@example.com");
        createPassenger("Jan", "Kowalski", "jan.kowalski@example.com");
    }

    private void expectSearchResult(String search, String... expectedEmails) throws Exception {
        ResultActions result = mockMvc.perform(get(BASE_URL).param("search", search))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(expectedEmails.length)));
        for (int i = 0; i < expectedEmails.length; i++) {
            result.andExpect(jsonPath("$[%d].email".formatted(i)).value(expectedEmails[i]));
        }
    }

    private long createPassenger(String firstName, String lastName, String email) throws Exception {
        return extractId(mockMvc.perform(jsonRequest(post(BASE_URL),
                        passengerJson(firstName, lastName, email, "+48 600 123 456")))
                .andExpect(status().isCreated()));
    }

    private void insertReservation(long passengerId) {
        LocalDateTime now = LocalDateTime.now(clock);
        jdbcTemplate.update("""
                INSERT INTO flights (flight_number, origin, destination, departure_date_time, duration_minutes,
                                     trip_type, created_at, updated_at)
                VALUES ('LO381', 'Warsaw (WAW)', 'London (LHR)', ?, 165, 'ONE_WAY', ?, ?)
                """, now.plusDays(7), now, now);
        Long flightId = jdbcTemplate.queryForObject(
                "SELECT id FROM flights WHERE flight_number = 'LO381'", Long.class);
        jdbcTemplate.update("""
                INSERT INTO reservations (reservation_number, flight_id, passenger_id, seat_number,
                                          created_at, updated_at)
                VALUES ('PGL-0000TEST', ?, ?, '12A', ?, ?)
                """, flightId, passengerId, now, now);
    }

    private Timestamp timestampColumn(long id, String column) {
        return jdbcTemplate.queryForObject(
                "SELECT " + column + " FROM passengers WHERE id = ?", Timestamp.class, id);
    }

    private static long extractId(ResultActions result) throws Exception {
        Number id = JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
        return id.longValue();
    }

    private static MockHttpServletRequestBuilder jsonRequest(MockHttpServletRequestBuilder builder, String json) {
        return builder.contentType(MediaType.APPLICATION_JSON).content(json);
    }

    private static String passengerJson(String firstName, String lastName, String email, String phoneNumber) {
        return """
                {"firstName": "%s", "lastName": "%s", "email": "%s", "phoneNumber": "%s"}
                """.formatted(firstName, lastName, email, phoneNumber);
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
