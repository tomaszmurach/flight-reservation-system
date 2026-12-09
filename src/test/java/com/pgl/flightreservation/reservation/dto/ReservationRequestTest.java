package com.pgl.flightreservation.reservation.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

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

class ReservationRequestTest {

    private static final String SEAT_MESSAGE = "must be a valid seat number from 1A to 20F";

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
    void trimsAndUpperCasesSeatNumber() {
        ReservationRequest request = new ReservationRequest(1L, 2L, " \t12a\n ");

        assertThat(request.seatNumber()).isEqualTo("12A");
        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void upperCasesSeatNumberIndependentlyOfDefaultLocale() {
        Locale previous = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        try {
            assertThat(new ReservationRequest(1L, 2L, "1a").seatNumber()).isEqualTo("1A");
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void toleratesNullFields() {
        ReservationRequest request = new ReservationRequest(null, null, null);

        assertThat(request.seatNumber()).isNull();
        assertThat(violatedFields(request)).containsExactlyInAnyOrderEntriesOf(Map.of(
                "flightId", Set.of("must not be null"),
                "passengerId", Set.of("must not be null"),
                "seatNumber", Set.of("must not be blank")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1A", "9F", "10a", " 19c ", "20F"})
    void acceptsSeatsOfTheCabinLayout(String seatNumber) {
        assertThat(violatedFields(new ReservationRequest(1L, 2L, seatNumber))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0A", "21A", "1G", "01A", "A12", "12 A", "12AB"})
    void rejectsSeatsOutsideTheCabinLayoutWithReadableMessage(String seatNumber) {
        assertThat(violatedFields(new ReservationRequest(1L, 2L, seatNumber)))
                .containsExactlyEntriesOf(Map.of("seatNumber", Set.of(SEAT_MESSAGE)));
    }

    @Test
    void rejectsBlankSeatNumberAfterTrimming() {
        ReservationRequest request = new ReservationRequest(1L, 2L, "   ");

        assertThat(request.seatNumber()).isEmpty();
        assertThat(violatedFields(request).get("seatNumber"))
                .containsExactlyInAnyOrder("must not be blank", SEAT_MESSAGE);
    }

    private static Map<String, Set<String>> violatedFields(ReservationRequest request) {
        Set<ConstraintViolation<ReservationRequest>> violations = validator.validate(request);
        return violations.stream().collect(Collectors.groupingBy(
                violation -> violation.getPropertyPath().toString(),
                Collectors.mapping(ConstraintViolation::getMessage, Collectors.toSet())));
    }
}
