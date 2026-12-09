package com.pgl.flightreservation.reservation;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationRepository extends JpaRepository<Reservation, Long>,
        JpaSpecificationExecutor<Reservation> {

    /**
     * Loads the flight and passenger together with the reservations, so that mapping to DTOs needs neither
     * additional queries per reservation nor an open persistence context.
     */
    @Override
    @EntityGraph(attributePaths = {"flight", "passenger"})
    List<Reservation> findAll(Specification<Reservation> specification, Sort sort);

    @EntityGraph(attributePaths = {"flight", "passenger"})
    Optional<Reservation> findWithDetailsById(Long id);

    boolean existsByFlightIdAndSeatNumber(Long flightId, String seatNumber);

    boolean existsByFlightIdAndSeatNumberAndIdNot(Long flightId, String seatNumber, Long id);

    boolean existsByReservationNumber(String reservationNumber);

    long countByFlightId(Long flightId);

    long countByPassengerId(Long passengerId);

    @Query("SELECT r.seatNumber FROM Reservation r WHERE r.flight.id = :flightId")
    List<String> findSeatNumbersByFlightId(@Param("flightId") Long flightId);

    @Query("SELECT r.flight.id AS flightId, r.seatNumber AS seatNumber FROM Reservation r "
            + "WHERE r.flight.id IN :flightIds")
    List<ReservedSeatView> findReservedSeatsByFlightIds(@Param("flightIds") Collection<Long> flightIds);
}
