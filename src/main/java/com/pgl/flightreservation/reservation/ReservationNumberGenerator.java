package com.pgl.flightreservation.reservation;

import java.security.SecureRandom;
import java.util.HexFormat;

import org.springframework.stereotype.Component;

/**
 * Generates reservation numbers in the format {@code PGL-XXXXXXXX} (8 upper-case hexadecimal characters).
 * Uniqueness is verified by {@link ReservationService} and guaranteed by the database constraint.
 */
@Component
public class ReservationNumberGenerator {

    static final String PREFIX = "PGL-";

    private static final HexFormat HEX = HexFormat.of().withUpperCase();

    private final SecureRandom random = new SecureRandom();

    public String generate() {
        byte[] bytes = new byte[4];
        random.nextBytes(bytes);
        return PREFIX + HEX.formatHex(bytes);
    }
}
