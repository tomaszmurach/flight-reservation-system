package com.pgl.flightreservation;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDateTime;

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
    private Clock clock;

    @Test
    void loadsDemoData() {
        assertThat(countRows("flights")).isEqualTo(4);
        assertThat(countRows("passengers")).isEqualTo(3);
        assertThat(countRows("reservations")).isEqualTo(3);
    }

    @Test
    void containsExactlyOneReservationOnDepartedFlight() {
        Integer departedReservations = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM reservations r
                JOIN flights f ON f.id = r.flight_id
                WHERE f.departure_date_time < ?
                """, Integer.class, Timestamp.valueOf(LocalDateTime.now(clock)));

        assertThat(departedReservations).isEqualTo(1);
    }

    @Test
    void identitySequenceContinuesAfterSeed() {
        String email = "eva.green@example.com";
        try {
            int inserted = jdbcTemplate.update("""
                    INSERT INTO passengers (first_name, last_name, email, phone_number, created_at, updated_at)
                    VALUES ('Eva', 'Green', ?, '+48 700 100 200', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    """, email);

            assertThat(inserted).isEqualTo(1);
        } finally {
            jdbcTemplate.update("DELETE FROM passengers WHERE email = ?", email);
        }
    }

    private Integer countRows(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
