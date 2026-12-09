package com.pgl.flightreservation.reservation;

import java.net.URI;
import java.util.List;

import com.pgl.flightreservation.reservation.dto.ReservationRequest;
import com.pgl.flightreservation.reservation.dto.ReservationResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.propertyeditors.CustomNumberEditor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/reservations")
@Tag(name = "Reservations", description = "Seat reservations with e-mail confirmations")
public class ReservationController {

    private final ReservationService reservationService;

    public ReservationController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    /**
     * Blank {@code flightId} / {@code passengerId} query parameters (e.g. {@code ?flightId=%20}) are treated as
     * absent, while non-numeric values still fail with {@code 400 type-mismatch}. Limited to these two
     * parameters, so that path variables such as {@code id} never resolve to {@code null}.
     */
    @InitBinder({"flightId", "passengerId"})
    void allowBlankIdFilters(WebDataBinder binder) {
        binder.registerCustomEditor(Long.class, new CustomNumberEditor(Long.class, true));
    }

    @GetMapping
    @Operation(summary = "List reservations sorted by departure, optionally filtered by flight, passenger and "
            + "reservation number")
    public List<ReservationResponse> findAll(
            @Parameter(description = "Flight id; blank values are ignored")
            @RequestParam(required = false) Long flightId,
            @Parameter(description = "Passenger id; blank values are ignored")
            @RequestParam(required = false) Long passengerId,
            @Parameter(description = "Case-insensitive fragment of the reservation number; blank values are ignored")
            @RequestParam(required = false) String reservationNumber) {
        return reservationService.findAll(flightId, passengerId, reservationNumber);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get reservation details")
    public ReservationResponse findById(@PathVariable Long id) {
        return reservationService.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a reservation and send a confirmation e-mail to the passenger")
    public ResponseEntity<ReservationResponse> create(@Valid @RequestBody ReservationRequest request) {
        ReservationResponse created = reservationService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Change the flight, passenger or seat of a reservation whose flight has not departed")
    public ReservationResponse update(@PathVariable Long id, @Valid @RequestBody ReservationRequest request) {
        return reservationService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Cancel a reservation whose flight has not departed")
    public void delete(@PathVariable Long id) {
        reservationService.delete(id);
    }
}
