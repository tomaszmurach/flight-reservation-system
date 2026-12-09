package com.pgl.flightreservation.flight;

import java.net.URI;
import java.util.List;

import com.pgl.flightreservation.flight.dto.FlightRequest;
import com.pgl.flightreservation.flight.dto.FlightResponse;
import com.pgl.flightreservation.flight.dto.FlightSeatsResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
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
@RequestMapping("/api/v1/flights")
@Tag(name = "Flights", description = "Flight management and cabin seat maps")
public class FlightController {

    private final FlightService flightService;

    public FlightController(FlightService flightService) {
        this.flightService = flightService;
    }

    /**
     * {@code tripType} is bound as a String (not as {@link TripType}) so that blank values such as
     * {@code ?tripType=%20} are ignored instead of failing enum conversion; it is still documented as the enum.
     */
    @GetMapping
    @Operation(summary = "List flights sorted by departure, optionally filtered by origin, destination and trip type")
    public List<FlightResponse> findAll(
            @Parameter(description = "Case-insensitive fragment of the origin; blank values are ignored")
            @RequestParam(required = false) String origin,
            @Parameter(description = "Case-insensitive fragment of the destination; blank values are ignored")
            @RequestParam(required = false) String destination,
            @Parameter(description = "Trip type (case-insensitive); blank values are ignored",
                    schema = @Schema(implementation = TripType.class))
            @RequestParam(required = false) String tripType) {
        return flightService.findAll(origin, destination, tripType);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get flight details with the sorted list of reserved seats")
    public FlightResponse findById(@PathVariable Long id) {
        return flightService.findById(id);
    }

    @GetMapping("/{id}/seats")
    @Operation(summary = "Get the cabin seat map of a flight")
    public FlightSeatsResponse getSeats(@PathVariable Long id) {
        return flightService.getSeats(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a flight")
    public ResponseEntity<FlightResponse> create(@Valid @RequestBody FlightRequest request) {
        FlightResponse created = flightService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a flight that has not departed yet")
    public FlightResponse update(@PathVariable Long id, @Valid @RequestBody FlightRequest request) {
        return flightService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a flight")
    public void delete(@PathVariable Long id) {
        flightService.delete(id);
    }
}
