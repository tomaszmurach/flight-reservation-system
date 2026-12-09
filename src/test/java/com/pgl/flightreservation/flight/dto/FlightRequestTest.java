package com.pgl.flightreservation.flight.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.pgl.flightreservation.flight.TripType;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.hibernate.validator.HibernateValidator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class FlightRequestTest {

    private static final LocalDateTime DEPARTURE = LocalDateTime.of(2027, 6, 20, 8, 30);

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.byProvider(HibernateValidator.class)
                .configure()
                .defaultLocale(Locale.ENGLISH)
                .buildValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @Test
    void trimsTextFieldsAndUpperCasesFlightNumber() {
        FlightRequest request = new FlightRequest(
                "  lo381 ", "\tWarsaw (WAW) ", " London (LHR)\n", DEPARTURE, null, 165, TripType.ONE_WAY);

        assertThat(request.flightNumber()).isEqualTo("LO381");
        assertThat(request.origin()).isEqualTo("Warsaw (WAW)");
        assertThat(request.destination()).isEqualTo("London (LHR)");
        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void upperCasesFlightNumberIndependentlyOfDefaultLocale() {
        Locale previous = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        try {
            assertThat(validRequest("wi123").flightNumber()).isEqualTo("WI123");
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void toleratesNullFieldsAndReportsThemAsViolations() {
        FlightRequest request = new FlightRequest(null, null, null, null, null, null, null);

        assertThat(violationsByField(request)).containsOnlyKeys(
                "flightNumber", "origin", "destination", "departureDateTime", "durationMinutes", "tripType");
    }

    @Test
    void acceptsRoundTripRequestFieldsWithoutCrossFieldChecks() {
        FlightRequest request = new FlightRequest("LO27", "Warsaw (WAW)", "New York (JFK)", DEPARTURE,
                DEPARTURE.plusDays(14), 570, TripType.ROUND_TRIP);

        assertThat(validator.validate(request)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"L", "LO3810000000", "LO-381", "LO 381", "ŁO381"})
    void rejectsInvalidFlightNumber(String flightNumber) {
        assertThat(violationsByField(validRequest(flightNumber)))
                .containsEntry("flightNumber", "must consist of 2 to 10 letters or digits");
    }

    @ParameterizedTest
    @ValueSource(strings = {"LO", "1234567890", "fr1902"})
    void acceptsValidFlightNumber(String flightNumber) {
        assertThat(validator.validate(validRequest(flightNumber))).isEmpty();
    }

    @Test
    void rejectsBlankFlightNumber() {
        assertThat(violationsByField(validRequest("   ")).get("flightNumber")).contains("must not be blank");
    }

    @Test
    void rejectsTooLongOriginAndDestination() {
        String tooLong = "A".repeat(101);
        FlightRequest request = new FlightRequest(
                "LO381", tooLong, tooLong + "B", DEPARTURE, null, 165, TripType.ONE_WAY);

        assertThat(violationsByField(request))
                .containsEntry("origin", "size must be between 0 and 100")
                .containsEntry("destination", "size must be between 0 and 100");
    }

    @ParameterizedTest
    @ValueSource(ints = {14, 1441, 0, -5})
    void rejectsDurationOutsideAllowedRange(int durationMinutes) {
        FlightRequest request = new FlightRequest(
                "LO381", "Warsaw (WAW)", "London (LHR)", DEPARTURE, null, durationMinutes, TripType.ONE_WAY);

        assertThat(violationsByField(request)).containsKey("durationMinutes");
    }

    @ParameterizedTest
    @ValueSource(ints = {15, 1440})
    void acceptsDurationAtRangeBoundaries(int durationMinutes) {
        FlightRequest request = new FlightRequest(
                "LO381", "Warsaw (WAW)", "London (LHR)", DEPARTURE, null, durationMinutes, TripType.ONE_WAY);

        assertThat(validator.validate(request)).isEmpty();
    }

    private static FlightRequest validRequest(String flightNumber) {
        return new FlightRequest(flightNumber, "Warsaw (WAW)", "London (LHR)", DEPARTURE, null, 165,
                TripType.ONE_WAY);
    }

    private static Map<String, String> violationsByField(FlightRequest request) {
        Set<ConstraintViolation<FlightRequest>> violations = validator.validate(request);
        return violations.stream().collect(Collectors.toMap(
                violation -> violation.getPropertyPath().toString(),
                ConstraintViolation::getMessage,
                (first, second) -> first.compareTo(second) <= 0 ? first + "; " + second : second + "; " + first));
    }
}
