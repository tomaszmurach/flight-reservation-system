package com.pgl.flightreservation;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import com.pgl.flightreservation.flight.CabinLayout;
import com.pgl.flightreservation.flight.FlightService;
import com.pgl.flightreservation.flight.dto.FlightSeatsResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * Verifies that the demo seed used by the {@code local} and {@code docker} profiles applies cleanly on top of
 * the schema. Uses a dedicated in-memory database so the shared test database stays empty.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:flightreservation-seed;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;"
                + "DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:db/migration,classpath:db/seed"
})
@ActiveProfiles("test")
class FlywaySeedIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private FlightService flightService;

    @Autowired
    private Clock clock;

    @Test
    void loadsDemoData() {
        assertThat(countRows("flights")).isEqualTo(6);
        assertThat(countRows("passengers")).isEqualTo(5);
        assertThat(countRows("reservations")).isEqualTo(125);
    }

    @Test
    void containsTwoDepartedFlightsWithExactlyOneReservationBetweenThem() {
        Timestamp now = Timestamp.valueOf(LocalDateTime.now(clock));
        List<String> departedFlights = jdbcTemplate.queryForList(
                "SELECT flight_number FROM flights WHERE departure_date_time < ? ORDER BY flight_number",
                String.class, now);
        Integer departedReservations = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM reservations r
                JOIN flights f ON f.id = r.flight_id
                WHERE f.departure_date_time < ?
                """, Integer.class, now);

        assertThat(departedFlights).containsExactly("AF1147", "LH1347");
        assertThat(departedReservations).isEqualTo(1);
        assertThat(reservationCount("LH1347")).isEqualTo(1);
        assertThat(reservationCount("AF1147")).isZero();
    }

    @Test
    void reservesEverySeatOfTheFullyBookedFlight() {
        Long flightId = jdbcTemplate.queryForObject(
                "SELECT id FROM flights WHERE flight_number = 'BA851'", Long.class);

        FlightSeatsResponse seats = flightService.getSeats(flightId);

        assertThat(seats.reservedSeats()).hasSize(CabinLayout.SEAT_COUNT).doesNotHaveDuplicates();
        assertThat(seats.reservedSeats()).first().isEqualTo("1A");
        assertThat(seats.reservedSeats()).last().isEqualTo("20F");
        assertThat(seats.availableSeatsCount()).isZero();
    }

    @Test
    void reservesThreeSeatsOnLo381() {
        assertThat(reservationCount("LO381")).isEqualTo(3);
    }

    @Test
    void usesValidUniqueReservationNumbers() {
        List<String> numbers = jdbcTemplate.queryForList("SELECT reservation_number FROM reservations", String.class);

        assertThat(numbers).hasSize(125).doesNotHaveDuplicates().allMatch(number -> number.matches("PGL-[0-9A-F]{8}"));
        assertThat(numbers).contains("PGL-F000001A", "PGL-F000020F");
    }

    @Test
    void storesPolishCharactersAndLeavesOnePassengerWithoutReservations() {
        Integer lukaszReservations = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM reservations r
                JOIN passengers p ON p.id = r.passenger_id
                WHERE p.email = 'lukasz.wisniewski@example.com'
                """, Integer.class);
        String lukaszName = jdbcTemplate.queryForObject(
                "SELECT first_name || ' ' || last_name FROM passengers WHERE email = 'lukasz.wisniewski@example.com'",
                String.class);

        assertThat(lukaszName).isEqualTo("Łukasz Wiśniewski");
        assertThat(lukaszReservations).isZero();
    }

    @Test
    void identitySequencesContinueAfterSeed() {
        String email = "eva.green@example.com";
        String flightNumber = "XX100";
        try {
            int passengers = jdbcTemplate.update("""
                    INSERT INTO passengers (first_name, last_name, email, phone_number, created_at, updated_at)
                    VALUES ('Eva', 'Green', ?, '+48 700 100 200', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    """, email);
            int flights = jdbcTemplate.update("""
                    INSERT INTO flights (flight_number, origin, destination, departure_date_time,
                                         duration_minutes, trip_type, created_at, updated_at)
                    VALUES (?, 'Oslo (OSL)', 'Riga (RIX)', TIMESTAMP '2027-11-01 10:00:00', 90, 'ONE_WAY',
                            CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    """, flightNumber);
            int reservations = jdbcTemplate.update("""
                    INSERT INTO reservations (reservation_number, flight_id, passenger_id, seat_number,
                                              created_at, updated_at)
                    VALUES ('PGL-00000001',
                            (SELECT id FROM flights WHERE flight_number = ?),
                            (SELECT id FROM passengers WHERE email = ?),
                            '1A', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    """, flightNumber, email);

            assertThat(List.of(passengers, flights, reservations)).containsOnly(1);
        } finally {
            jdbcTemplate.update("DELETE FROM reservations WHERE reservation_number = 'PGL-00000001'");
            jdbcTemplate.update("DELETE FROM flights WHERE flight_number = ?", flightNumber);
            jdbcTemplate.update("DELETE FROM passengers WHERE email = ?", email);
        }
    }

    private Integer countRows(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    private Integer reservationCount(String flightNumber) {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM reservations r
                JOIN flights f ON f.id = r.flight_id
                WHERE f.flight_number = ?
                """, Integer.class, flightNumber);
    }
}
