package com.pgl.flightreservation.notification;

/**
 * Published when a reservation has been created; handled after the transaction commits.
 */
public record ReservationCreatedEvent(ReservationConfirmationMail mail) {
}
