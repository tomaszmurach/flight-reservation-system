package com.pgl.flightreservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Locale;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.FixedLocaleResolver;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FlightReservationSystemApplicationTests {

    @Autowired
    private Clock clock;

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private LocaleResolver localeResolver;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void contextLoadsWithWarsawClock() {
        assertThat(clock.getZone()).isEqualTo(ZoneId.of("Europe/Warsaw"));
    }

    @Test
    void appliesOnlySchemaMigrationWithoutDemoSeed() {
        assertThat(Arrays.stream(flyway.info().applied()).map(MigrationInfo::getScript))
                .containsExactly("V1__init_schema.sql");

        for (String table : new String[] {"flights", "passengers", "reservations"}) {
            assertThatNoException()
                    .as("table %s exists", table)
                    .isThrownBy(() -> jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Long.class));
        }
    }

    @Test
    void resolvesEnglishLocaleRegardlessOfAcceptLanguage() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Accept-Language", "pl-PL");
        request.addPreferredLocale(Locale.forLanguageTag("pl-PL"));

        assertThat(localeResolver).isInstanceOf(FixedLocaleResolver.class);
        assertThat(localeResolver.resolveLocale(request)).isEqualTo(Locale.ENGLISH);
    }

    @Test
    void exposesOpenApiDocumentation() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Flight Reservation System API"))
                .andExpect(content().string(not(containsString("/stub"))));
    }

    @Test
    void exposesHealthEndpoint() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
