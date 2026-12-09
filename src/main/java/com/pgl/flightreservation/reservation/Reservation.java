package com.pgl.flightreservation.reservation;

import com.pgl.flightreservation.common.persistence.AuditableEntity;
import com.pgl.flightreservation.flight.Flight;
import com.pgl.flightreservation.passenger.Passenger;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "reservations")
public class Reservation extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reservation_number", nullable = false, updatable = false, length = 32)
    private String reservationNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "flight_id", nullable = false)
    private Flight flight;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "passenger_id", nullable = false)
    private Passenger passenger;

    @Column(name = "seat_number", nullable = false, length = 4)
    private String seatNumber;

    protected Reservation() {
    }

    public Reservation(String reservationNumber, Flight flight, Passenger passenger, String seatNumber) {
        this.reservationNumber = reservationNumber;
        this.flight = flight;
        this.passenger = passenger;
        this.seatNumber = seatNumber;
    }

    /**
     * Moves the reservation to another flight, passenger and/or seat; the reservation number never changes.
     */
    public void reassign(Flight flight, Passenger passenger, String seatNumber) {
        this.flight = flight;
        this.passenger = passenger;
        this.seatNumber = seatNumber;
    }

    public Long getId() {
        return id;
    }

    public String getReservationNumber() {
        return reservationNumber;
    }

    public Flight getFlight() {
        return flight;
    }

    public Passenger getPassenger() {
        return passenger;
    }

    public String getSeatNumber() {
        return seatNumber;
    }
}
