package com.pgl.flightreservation.notification;

/**
 * Delivers notifications to passengers. Implementations must not throw delivery failures to the caller:
 * the reservation has already been committed when a confirmation is sent.
 */
public interface NotificationService {

    void sendReservationConfirmation(ReservationConfirmationMail mail);
}
