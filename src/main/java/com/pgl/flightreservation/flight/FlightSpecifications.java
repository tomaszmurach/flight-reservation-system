package com.pgl.flightreservation.flight;

import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

final class FlightSpecifications {

    private static final char ESCAPE = '\\';

    private FlightSpecifications() {
    }

    /**
     * Combines the optional filters with AND semantics. {@code origin} and {@code destination} are matched as
     * case-insensitive "contains" with LIKE wildcards escaped; {@code null} or blank values (and a {@code null}
     * trip type) impose no restriction.
     */
    static Specification<Flight> matchesFilters(String origin, String destination, TripType tripType) {
        Specification<Flight> specification = Specification.unrestricted();
        if (isPresent(origin)) {
            specification = specification.and(containsIgnoringCase("origin", origin));
        }
        if (isPresent(destination)) {
            specification = specification.and(containsIgnoringCase("destination", destination));
        }
        if (tripType != null) {
            specification = specification.and((root, query, cb) -> cb.equal(root.get("tripType"), tripType));
        }
        return specification;
    }

    private static boolean isPresent(String value) {
        return value != null && !value.isBlank();
    }

    private static Specification<Flight> containsIgnoringCase(String attribute, String value) {
        String pattern = "%" + escapeLikeWildcards(value.strip().toLowerCase(Locale.ROOT)) + "%";
        return (root, query, cb) -> cb.like(cb.lower(root.get(attribute)), pattern, ESCAPE);
    }

    private static String escapeLikeWildcards(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
