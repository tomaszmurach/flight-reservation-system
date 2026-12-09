package com.pgl.flightreservation.passenger;

import java.util.List;

import com.pgl.flightreservation.common.exception.DuplicateResourceException;
import com.pgl.flightreservation.common.exception.ResourceNotFoundException;
import com.pgl.flightreservation.passenger.dto.PassengerRequest;
import com.pgl.flightreservation.passenger.dto.PassengerResponse;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class PassengerService {

    static final String RESOURCE = "Passenger";
    static final Sort DEFAULT_SORT = Sort.by("lastName", "firstName", "id");

    private final PassengerRepository passengerRepository;

    public PassengerService(PassengerRepository passengerRepository) {
        this.passengerRepository = passengerRepository;
    }

    public List<PassengerResponse> findAll(String search) {
        return passengerRepository.findAll(PassengerSpecifications.matchesSearch(search), DEFAULT_SORT).stream()
                .map(PassengerResponse::from)
                .toList();
    }

    public PassengerResponse findById(Long id) {
        return PassengerResponse.from(getPassenger(id));
    }

    @Transactional
    public PassengerResponse create(PassengerRequest request) {
        if (passengerRepository.existsByEmail(request.email())) {
            throw new DuplicateResourceException(RESOURCE, "email", request.email());
        }
        Passenger passenger = new Passenger(
                request.firstName(), request.lastName(), request.email(), request.phoneNumber());
        return PassengerResponse.from(passengerRepository.saveAndFlush(passenger));
    }

    @Transactional
    public PassengerResponse update(Long id, PassengerRequest request) {
        Passenger passenger = getPassenger(id);
        if (passengerRepository.existsByEmailAndIdNot(request.email(), id)) {
            throw new DuplicateResourceException(RESOURCE, "email", request.email());
        }
        passenger.update(request.firstName(), request.lastName(), request.email(), request.phoneNumber());
        return PassengerResponse.from(passengerRepository.saveAndFlush(passenger));
    }

    @Transactional
    public void delete(Long id) {
        passengerRepository.delete(getPassenger(id));
    }

    private Passenger getPassenger(Long id) {
        return passengerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(RESOURCE, id));
    }
}
