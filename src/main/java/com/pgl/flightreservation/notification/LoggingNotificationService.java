package com.pgl.flightreservation.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Writes confirmations to the application log instead of sending them, so the application works without an
 * SMTP server. Active when {@code app.mail.enabled} is {@code false} or not set.
 */
@Service
@ConditionalOnProperty(name = "app.mail.enabled", havingValue = "false", matchIfMissing = true)
public class LoggingNotificationService implements NotificationService {

    private static final Logger log = LoggerFactory.getLogger(LoggingNotificationService.class);

    @Override
    public void sendReservationConfirmation(ReservationConfirmationMail mail) {
        log.info("Reservation confirmation (mail delivery disabled)\nTo: {}\nSubject: {}\n{}",
                mail.recipientEmail(), mail.subject(), mail.body());
    }
}
