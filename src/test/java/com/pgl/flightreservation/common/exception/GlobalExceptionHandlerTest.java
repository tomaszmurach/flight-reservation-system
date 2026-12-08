package com.pgl.flightreservation.common.exception;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTest {

    private static final Instant NOW = Instant.parse("2027-06-08T10:15:30Z");

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(NOW, ZoneId.of("Europe/Warsaw"));
        mockMvc = MockMvcBuilders.standaloneSetup(new StubController())
                .setControllerAdvice(new GlobalExceptionHandler(fixedClock))
                .build();
    }

    @ParameterizedTest(name = "{0} -> {1} {2}")
    @CsvSource(delimiter = '|', quoteCharacter = '"', textBlock = """
            /stub/not-found           | 404 | resource-not-found         | Resource Not Found         | Flight with id 5 not found
            /stub/duplicate           | 409 | duplicate-resource         | Duplicate Resource         | Flight with flightNumber 'LO381' already exists
            /stub/seat-reserved       | 409 | seat-already-reserved      | Seat Already Reserved      | Seat 12A is already reserved for flight LO381
            /stub/departed            | 409 | flight-already-departed    | Flight Already Departed    | Flight LO381 has already departed
            /stub/in-use              | 409 | resource-in-use            | Resource In Use            | Passenger with id 7 cannot be deleted because it has 2 reservation(s)
            /stub/business-validation | 400 | business-validation-failed | Business Validation Failed | Origin and destination must be different
            """)
    void mapsDomainExceptionsToProblemDetail(String path, int status, String errorCode, String title, String detail)
            throws Exception {
        expectProblem(mockMvc.perform(get(path)), status, errorCode)
                .andExpect(jsonPath("$.title").value(title))
                .andExpect(jsonPath("$.detail").value(detail));
    }

    @Test
    void returnsFieldErrorsForInvalidRequestBody() throws Exception {
        ResultActions result = mockMvc.perform(post("/stub/requests")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": " ", "quantity": 0, "type": "ONE"}
                        """));

        expectProblem(result, 400, "validation-failed")
                .andExpect(jsonPath("$.fieldErrors.name").value("must not be blank"))
                .andExpect(jsonPath("$.fieldErrors.quantity").value("must be greater than or equal to 1"))
                .andExpect(jsonPath("$.fieldErrors.type").doesNotExist());
    }

    @Test
    void returnsBadRequestForMalformedJson() throws Exception {
        ResultActions result = mockMvc.perform(post("/stub/requests")
                .contentType(MediaType.APPLICATION_JSON)
                .content("not-json"));

        expectProblem(result, 400, "malformed-request")
                .andExpect(jsonPath("$.detail").value("Malformed JSON request body"));
    }

    @Test
    void returnsBadRequestForUnknownEnumValue() throws Exception {
        ResultActions result = mockMvc.perform(post("/stub/requests")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "Jan", "quantity": 1, "type": "THREE"}
                        """));

        expectProblem(result, 400, "malformed-request")
                .andExpect(jsonPath("$.detail").value("Invalid value for field 'type'"));
    }

    @Test
    void returnsBadRequestForPathVariableTypeMismatch() throws Exception {
        expectProblem(mockMvc.perform(get("/stub/items/abc")), 400, "type-mismatch")
                .andExpect(jsonPath("$.detail")
                        .value("Parameter 'id' has invalid value 'abc'; expected type Long"));
    }

    @Test
    void mapsSeatConstraintViolationToSeatConflict() throws Exception {
        expectProblem(mockMvc.perform(get("/stub/data-integrity/seat")), 409, "seat-already-reserved")
                .andExpect(jsonPath("$.detail").value("The selected seat is already reserved for this flight"));
    }

    @Test
    void mapsOtherDataIntegrityViolationToGenericConflictWithoutSqlDetails() throws Exception {
        expectProblem(mockMvc.perform(get("/stub/data-integrity/other")), 409, "data-integrity-violation")
                .andExpect(jsonPath("$.detail").value(not(containsString("UQ_PASSENGERS_EMAIL"))));
    }

    @Test
    void hidesDetailsOfUnexpectedErrors() throws Exception {
        expectProblem(mockMvc.perform(get("/stub/unexpected")), 500, "internal-error")
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred"));
    }

    @Test
    void addsTimestampToProblemsRaisedBySpringMvc() throws Exception {
        mockMvc.perform(post("/stub/not-found"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.timestamp").value(NOW.toString()));
    }

    private static ResultActions expectProblem(ResultActions result, int status, String errorCode) throws Exception {
        return result
                .andExpect(status().is(status))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value(GlobalExceptionHandler.TYPE_PREFIX + errorCode))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.timestamp").value(NOW.toString()));
    }

    enum StubType { ONE, TWO }

    record StubRequest(@NotBlank String name, @NotNull @Min(1) Integer quantity, @NotNull StubType type) {
    }

    /**
     * Registered only through the standalone MockMvc setup. As a class nested in a test class it is skipped by
     * Spring Boot's {@code TestTypeExcludeFilter}, so {@code @SpringBootTest} contexts never pick it up.
     */
    @RestController
    @RequestMapping("/stub")
    static class StubController {

        @GetMapping("/not-found")
        void notFound() {
            throw new ResourceNotFoundException("Flight", 5L);
        }

        @GetMapping("/duplicate")
        void duplicate() {
            throw new DuplicateResourceException("Flight", "flightNumber", "LO381");
        }

        @GetMapping("/seat-reserved")
        void seatReserved() {
            throw new SeatAlreadyReservedException("12A", "LO381");
        }

        @GetMapping("/departed")
        void departed() {
            throw new FlightAlreadyDepartedException("LO381");
        }

        @GetMapping("/in-use")
        void inUse() {
            throw new ResourceInUseException("Passenger", 7L, 2);
        }

        @GetMapping("/business-validation")
        void businessValidation() {
            throw new BusinessValidationException("Origin and destination must be different");
        }

        @GetMapping("/data-integrity/seat")
        void seatConstraint() {
            throw new DataIntegrityViolationException("could not execute statement",
                    new IllegalStateException("Unique index or primary key violation: "
                            + "\"PUBLIC.UQ_RESERVATIONS_FLIGHT_SEAT_INDEX_A ON PUBLIC.RESERVATIONS\""));
        }

        @GetMapping("/data-integrity/other")
        void otherConstraint() {
            throw new DataIntegrityViolationException("could not execute statement",
                    new IllegalStateException("Unique index or primary key violation: \"PUBLIC.UQ_PASSENGERS_EMAIL\""));
        }

        @GetMapping("/unexpected")
        void unexpected() {
            throw new IllegalStateException("secret internal details");
        }

        @GetMapping("/items/{id}")
        String item(@PathVariable Long id) {
            return "item " + id;
        }

        @PostMapping("/requests")
        String create(@Valid @RequestBody StubRequest request) {
            return request.name();
        }
    }
}
