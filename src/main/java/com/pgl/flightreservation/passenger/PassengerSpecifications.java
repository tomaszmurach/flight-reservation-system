package com.pgl.flightreservation.passenger;

import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

final class PassengerSpecifications {

    private static final char ESCAPE = '\\';

    private PassengerSpecifications() {
    }

    /**
     * Case-insensitive "contains" match on first name, last name or email. A {@code null} or blank search term
     * imposes no restriction. LIKE wildcards in the term are escaped, so they are matched literally.
     */
    static Specification<Passenger> matchesSearch(String search) {
        if (search == null || search.isBlank()) {
            return Specification.unrestricted();
        }
        String pattern = "%" + escapeLikeWildcards(search.strip().toLowerCase(Locale.ROOT)) + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("firstName")), pattern, ESCAPE),
                cb.like(cb.lower(root.get("lastName")), pattern, ESCAPE),
                cb.like(cb.lower(root.get("email")), pattern, ESCAPE));
    }

    private static String escapeLikeWildcards(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
