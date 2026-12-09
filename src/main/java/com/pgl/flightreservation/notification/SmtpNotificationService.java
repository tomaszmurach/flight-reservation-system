package com.pgl.flightreservation.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Sends confirmations through SMTP (Mailpit in the {@code docker} profile). Active when
 * {@code app.mail.enabled=true}.
 */
@Service
@ConditionalOnProperty(name = "app.mail.enabled", havingValue = "true")
public class SmtpNotificationService implements NotificationService {

    private static final Logger log = LoggerFactory.getLogger(SmtpNotificationService.class);

    private final JavaMailSender mailSender;
    private final String from;

    public SmtpNotificationService(JavaMailSender mailSender, @Value("${app.mail.from}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    @Override
    public void sendReservationConfirmation(ReservationConfirmationMail mail) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(mail.recipientEmail());
        message.setSubject(mail.subject());
        message.setText(mail.body());
        try {
            mailSender.send(message);
            log.info("Sent reservation confirmation {} to {}", mail.reservationNumber(), mail.recipientEmail());
        } catch (MailException ex) {
            log.error("Failed to send reservation confirmation {} to {}", mail.reservationNumber(),
                    mail.recipientEmail(), ex);
        }
    }
}
