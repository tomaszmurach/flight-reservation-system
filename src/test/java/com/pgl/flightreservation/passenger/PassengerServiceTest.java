package com.pgl.flightreservation.passenger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import com.pgl.flightreservation.common.exception.DuplicateResourceException;
import com.pgl.flightreservation.common.exception.ResourceInUseException;
import com.pgl.flightreservation.common.exception.ResourceNotFoundException;
import com.pgl.flightreservation.passenger.dto.PassengerRequest;
import com.pgl.flightreservation.passenger.dto.PassengerResponse;
import com.pgl.flightreservation.reservation.ReservationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class PassengerServiceTest {

    private static final long PASSENGER_ID = 1L;

    @Mock
    private PassengerRepository passengerRepository;

    @Mock
    private ReservationRepository reservationRepository;

    @InjectMocks
    private PassengerService passengerService;

    @Test
    void findByIdReturnsPassenger() {
        when(passengerRepository.findById(PASSENGER_ID)).thenReturn(Optional.of(existingPassenger()));

        PassengerResponse response = passengerService.findById(PASSENGER_ID);

        assertThat(response).isEqualTo(new PassengerResponse(
                PASSENGER_ID, "Jan", "Kowalski", "jan.kowalski@example.com", "+48 600 123 456"));
    }

    @Test
    void findByIdThrowsWhenPassengerDoesNotExist() {
        when(passengerRepository.findById(PASSENGER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> passengerService.findById(PASSENGER_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Passenger with id 1 not found");
    }

    @Test
    @SuppressWarnings("unchecked")
    void findAllQueriesRepositoryWithDeterministicSort() {
        when(passengerRepository.findAll(any(Specification.class), eq(PassengerService.DEFAULT_SORT)))
                .thenReturn(List.of(existingPassenger()));

        List<PassengerResponse> passengers = passengerService.findAll("kow");

        assertThat(passengers).extracting(PassengerResponse::email).containsExactly("jan.kowalski@example.com");
        assertThat(PassengerService.DEFAULT_SORT).extracting(order -> order.getProperty() + ":" + order.getDirection())
                .containsExactly("lastName:ASC", "firstName:ASC", "id:ASC");
    }

    @Test
    void createSavesPassengerWithRequestData() {
        PassengerRequest request = new PassengerRequest(
                " Anna ", " Nowak ", " Anna.Nowak@Example.com ", " 600 700 800 ");
        when(passengerRepository.existsByEmail("anna.nowak@example.com")).thenReturn(false);
        when(passengerRepository.saveAndFlush(any(Passenger.class))).thenAnswer(invocation -> {
            Passenger saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 42L);
            return saved;
        });

        PassengerResponse response = passengerService.create(request);

        ArgumentCaptor<Passenger> captor = ArgumentCaptor.forClass(Passenger.class);
        verify(passengerRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue())
                .extracting(Passenger::getFirstName, Passenger::getLastName, Passenger::getEmail,
                        Passenger::getPhoneNumber)
                .containsExactly("Anna", "Nowak", "anna.nowak@example.com", "600 700 800");
        assertThat(response).isEqualTo(new PassengerResponse(
                42L, "Anna", "Nowak", "anna.nowak@example.com", "600 700 800"));
    }

    @Test
    void createRejectsDuplicateEmail() {
        when(passengerRepository.existsByEmail("jan.kowalski@example.com")).thenReturn(true);

        assertThatThrownBy(() -> passengerService.create(request("JAN.KOWALSKI@example.com")))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Passenger with email 'jan.kowalski@example.com' already exists");
        verify(passengerRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateChangesPassengerData() {
        Passenger passenger = existingPassenger();
        when(passengerRepository.findById(PASSENGER_ID)).thenReturn(Optional.of(passenger));
        when(passengerRepository.existsByEmailAndIdNot("jan.new@example.com", PASSENGER_ID)).thenReturn(false);
        when(passengerRepository.saveAndFlush(passenger)).thenReturn(passenger);

        PassengerResponse response = passengerService.update(PASSENGER_ID,
                new PassengerRequest("Janusz", "Kowalczyk", "jan.new@example.com", "+48 111 222 333"));

        assertThat(response).isEqualTo(new PassengerResponse(
                PASSENGER_ID, "Janusz", "Kowalczyk", "jan.new@example.com", "+48 111 222 333"));
        verify(passengerRepository).saveAndFlush(passenger);
    }

    @Test
    void updateAllowsKeepingOwnEmail() {
        Passenger passenger = existingPassenger();
        when(passengerRepository.findById(PASSENGER_ID)).thenReturn(Optional.of(passenger));
        when(passengerRepository.existsByEmailAndIdNot("jan.kowalski@example.com", PASSENGER_ID)).thenReturn(false);
        when(passengerRepository.saveAndFlush(passenger)).thenReturn(passenger);

        PassengerResponse response = passengerService.update(PASSENGER_ID, request("jan.kowalski@example.com"));

        assertThat(response.email()).isEqualTo("jan.kowalski@example.com");
        verify(passengerRepository, never()).existsByEmail(anyString());
    }

    @Test
    void updateRejectsEmailOfAnotherPassenger() {
        Passenger passenger = existingPassenger();
        when(passengerRepository.findById(PASSENGER_ID)).thenReturn(Optional.of(passenger));
        when(passengerRepository.existsByEmailAndIdNot("taken@example.com", PASSENGER_ID)).thenReturn(true);

        assertThatThrownBy(() -> passengerService.update(PASSENGER_ID, request("taken@example.com")))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Passenger with email 'taken@example.com' already exists");
        verify(passengerRepository, never()).saveAndFlush(any());
        assertThat(passenger.getEmail()).isEqualTo("jan.kowalski@example.com");
    }

    @Test
    void updateThrowsWhenPassengerDoesNotExist() {
        when(passengerRepository.findById(PASSENGER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> passengerService.update(PASSENGER_ID, request("jan.kowalski@example.com")))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(passengerRepository, never()).saveAndFlush(any());
    }

    @Test
    void deleteRemovesPassengerWithoutReservations() {
        Passenger passenger = existingPassenger();
        when(passengerRepository.findById(PASSENGER_ID)).thenReturn(Optional.of(passenger));
        when(reservationRepository.countByPassengerId(PASSENGER_ID)).thenReturn(0L);

        passengerService.delete(PASSENGER_ID);

        verify(passengerRepository).delete(passenger);
    }

    @Test
    void deleteRejectsPassengerWithReservations() {
        when(passengerRepository.findById(PASSENGER_ID)).thenReturn(Optional.of(existingPassenger()));
        when(reservationRepository.countByPassengerId(PASSENGER_ID)).thenReturn(2L);

        assertThatThrownBy(() -> passengerService.delete(PASSENGER_ID))
                .isInstanceOf(ResourceInUseException.class)
                .hasMessage("Passenger with id 1 cannot be deleted because it has 2 reservation(s)");
        verify(passengerRepository, never()).delete(any(Passenger.class));
    }

    @Test
    void deleteThrowsWhenPassengerDoesNotExist() {
        when(passengerRepository.findById(PASSENGER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> passengerService.delete(PASSENGER_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Passenger with id 1 not found");
        verify(passengerRepository, never()).delete(any(Passenger.class));
        verify(reservationRepository, never()).countByPassengerId(any());
    }

    private static Passenger existingPassenger() {
        Passenger passenger = new Passenger("Jan", "Kowalski", "jan.kowalski@example.com", "+48 600 123 456");
        ReflectionTestUtils.setField(passenger, "id", PASSENGER_ID);
        return passenger;
    }

    private static PassengerRequest request(String email) {
        return new PassengerRequest("Jan", "Kowalski", email, "+48 600 123 456");
    }
}
