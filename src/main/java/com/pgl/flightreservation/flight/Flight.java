package com.pgl.flightreservation.flight;

import java.time.LocalDateTime;

import com.pgl.flightreservation.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "flights")
public class Flight extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "flight_number", nullable = false, length = 16)
    private String flightNumber;

    @Column(name = "origin", nullable = false, length = 100)
    private String origin;

    @Column(name = "destination", nullable = false, length = 100)
    private String destination;

    @Column(name = "departure_date_time", nullable = false)
    private LocalDateTime departureDateTime;

    @Column(name = "return_departure_date_time")
    private LocalDateTime returnDepartureDateTime;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Enumerated(EnumType.STRING)
    @Column(name = "trip_type", nullable = false, length = 20)
    private TripType tripType;

    protected Flight() {
    }

    public Flight(String flightNumber, String origin, String destination, LocalDateTime departureDateTime,
            LocalDateTime returnDepartureDateTime, int durationMinutes, TripType tripType) {
        this.flightNumber = flightNumber;
        this.origin = origin;
        this.destination = destination;
        this.departureDateTime = departureDateTime;
        this.returnDepartureDateTime = returnDepartureDateTime;
        this.durationMinutes = durationMinutes;
        this.tripType = tripType;
    }

    public void update(String flightNumber, String origin, String destination, LocalDateTime departureDateTime,
            LocalDateTime returnDepartureDateTime, int durationMinutes, TripType tripType) {
        this.flightNumber = flightNumber;
        this.origin = origin;
        this.destination = destination;
        this.departureDateTime = departureDateTime;
        this.returnDepartureDateTime = returnDepartureDateTime;
        this.durationMinutes = durationMinutes;
        this.tripType = tripType;
    }

    /**
     * A flight has departed once its departure time is strictly before {@code now}; a flight departing exactly
     * at {@code now} is still considered upcoming.
     */
    public boolean isDepartedAt(LocalDateTime now) {
        return departureDateTime.isBefore(now);
    }

    public Long getId() {
        return id;
    }

    public String getFlightNumber() {
        return flightNumber;
    }

    public String getOrigin() {
        return origin;
    }

    public String getDestination() {
        return destination;
    }

    public LocalDateTime getDepartureDateTime() {
        return departureDateTime;
    }

    public LocalDateTime getReturnDepartureDateTime() {
        return returnDepartureDateTime;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public TripType getTripType() {
        return tripType;
    }
}
