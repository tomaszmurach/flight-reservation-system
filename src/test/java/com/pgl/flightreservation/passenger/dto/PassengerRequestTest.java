package com.pgl.flightreservation.passenger.dto;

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

class PassengerRequestTest {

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
    void trimsAllFieldsAndLowerCasesEmail() {
        PassengerRequest request = new PassengerRequest(
                "  Jan ", "\tKowalski\n", "  Jan.KOWALSKI@Example.COM ", "  +48 600 123 456  ");

        assertThat(request.firstName()).isEqualTo("Jan");
        assertThat(request.lastName()).isEqualTo("Kowalski");
        assertThat(request.email()).isEqualTo("jan.kowalski@example.com");
        assertThat(request.phoneNumber()).isEqualTo("+48 600 123 456");
    }

    @Test
    void lowerCasesEmailIndependentlyOfDefaultLocale() {
        Locale previous = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        try {
            assertThat(new PassengerRequest("Jan", "Kowalski", "IRIS@EXAMPLE.COM", "600123456").email())
                    .isEqualTo("iris@example.com");
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void toleratesNullFields() {
        PassengerRequest request = new PassengerRequest(null, null, null, null);

        assertThat(request.firstName()).isNull();
        assertThat(request.lastName()).isNull();
        assertThat(request.email()).isNull();
        assertThat(request.phoneNumber()).isNull();
        assertThat(violatedFields(request)).containsOnlyKeys("firstName", "lastName", "email", "phoneNumber");
    }

    @Test
    void acceptsValidRequest() {
        assertThat(validator.validate(validRequest())).isEmpty();
    }

    @Test
    void acceptsPhoneNumberSurroundedByWhitespaceBecauseItIsTrimmedBeforeValidation() {
        PassengerRequest request = new PassengerRequest("Jan", "Kowalski", "jan@example.com", "   600123456   ");

        assertThat(request.phoneNumber()).isEqualTo("600123456");
        assertThat(validator.validate(request)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "+48 600 123 456",
            "(22) 555-01-00",
            "1234567",
            "+123456789012345",
            "+48-600-123-456"
    })
    void acceptsValidPhoneNumbers(String phoneNumber) {
        assertThat(violatedFields(withPhoneNumber(phoneNumber))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "123456",
            "1234567890123456",
            "+48 600 ABC 456",
            "600.123.456",
            "48+600123456",
            "1 2 3 4 5 6 7 8 9 0 1"
    })
    void rejectsInvalidPhoneNumbers(String phoneNumber) {
        assertThat(violatedFields(withPhoneNumber(phoneNumber))).containsOnlyKeys("phoneNumber");
    }

    @Test
    void rejectsNamesShorterThanTwoCharacters() {
        PassengerRequest request = new PassengerRequest("J", "K", "jan@example.com", "600123456");

        assertThat(violatedFields(request))
                .containsExactlyInAnyOrderEntriesOf(Map.of(
                        "firstName", Set.of("size must be between 2 and 100"),
                        "lastName", Set.of("size must be between 2 and 100")));
    }

    @Test
    void acceptsNamesOfBoundaryLength() {
        PassengerRequest request = new PassengerRequest("Jo", "K".repeat(100), "jan@example.com", "600123456");

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void rejectsNamesLongerThanOneHundredCharacters() {
        PassengerRequest request = new PassengerRequest(
                "J".repeat(101), "K".repeat(101), "jan@example.com", "600123456");

        assertThat(violatedFields(request)).containsOnlyKeys("firstName", "lastName");
    }

    @Test
    void rejectsBlankNamesAfterTrimming() {
        PassengerRequest request = new PassengerRequest("   ", "Kowalski", "jan@example.com", "600123456");

        assertThat(request.firstName()).isEmpty();
        assertThat(violatedFields(request).get("firstName"))
                .containsExactlyInAnyOrder("must not be blank", "size must be between 2 and 100");
    }

    @Test
    void rejectsMalformedEmail() {
        PassengerRequest request = new PassengerRequest("Jan", "Kowalski", "not-an-email", "600123456");

        assertThat(violatedFields(request))
                .containsExactlyEntriesOf(Map.of("email", Set.of("must be a well-formed email address")));
    }

    @Test
    void rejectsEmailLongerThan255Characters() {
        String email = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(63) + ".pl";
        PassengerRequest request = new PassengerRequest("Jan", "Kowalski", email, "600123456");

        assertThat(email).hasSizeGreaterThan(255);
        assertThat(violatedFields(request)).containsKey("email");
    }

    private static PassengerRequest validRequest() {
        return new PassengerRequest("Jan", "Kowalski", "jan.kowalski@example.com", "+48 600 123 456");
    }

    private static PassengerRequest withPhoneNumber(String phoneNumber) {
        return new PassengerRequest("Jan", "Kowalski", "jan.kowalski@example.com", phoneNumber);
    }

    private static Map<String, Set<String>> violatedFields(PassengerRequest request) {
        Set<ConstraintViolation<PassengerRequest>> violations = validator.validate(request);
        return violations.stream().collect(Collectors.groupingBy(
                violation -> violation.getPropertyPath().toString(),
                Collectors.mapping(ConstraintViolation::getMessage, Collectors.toSet())));
    }
}
