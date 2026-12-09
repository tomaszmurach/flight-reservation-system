package com.pgl.flightreservation.reservation;

import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

final class ReservationSpecifications {

    private static final char ESCAPE = '\\';

    private ReservationSpecifications() {
    }

    /**
     * Combines the optional filters with AND semantics. {@code flightId} and {@code passengerId} are matched
     * exactly; {@code reservationNumber} is matched as case-insensitive "contains" with LIKE wildcards escaped.
     * {@code null} ids and {@code null} or blank reservation numbers impose no restriction.
     */
    static Specification<Reservation> matchesFilters(Long flightId, Long passengerId, String reservationNumber) {
        Specification<Reservation> specification = Specification.unrestricted();
        if (flightId != null) {
            specification = specification.and((root, query, cb) -> cb.equal(root.get("flight").get("id"), flightId));
        }
        if (passengerId != null) {
            specification = specification.and(
                    (root, query, cb) -> cb.equal(root.get("passenger").get("id"), passengerId));
        }
        if (reservationNumber != null && !reservationNumber.isBlank()) {
            String pattern = "%" + escapeLikeWildcards(reservationNumber.strip().toLowerCase(Locale.ROOT)) + "%";
            specification = specification.and(
                    (root, query, cb) -> cb.like(cb.lower(root.get("reservationNumber")), pattern, ESCAPE));
        }
        return specification;
    }

    private static String escapeLikeWildcards(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
