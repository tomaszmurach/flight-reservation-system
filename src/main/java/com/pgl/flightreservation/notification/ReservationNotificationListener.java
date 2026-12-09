package com.pgl.flightreservation.notification;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends the reservation confirmation only after the reservation transaction has been committed, so no mail is
 * sent for a rolled-back reservation and no database connection is held during SMTP communication.
 */
@Component
public class ReservationNotificationListener {

    private final NotificationService notificationService;

    public ReservationNotificationListener(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onReservationCreated(ReservationCreatedEvent event) {
        notificationService.sendReservationConfirmation(event.mail());
    }
}
