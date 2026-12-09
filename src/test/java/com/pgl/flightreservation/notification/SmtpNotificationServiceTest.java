package com.pgl.flightreservation.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

@ExtendWith(MockitoExtension.class)
class SmtpNotificationServiceTest {

    private static final String FROM = "no-reply@pgl-flights.local";
    private static final ReservationConfirmationMail MAIL = new ReservationConfirmationMail(
            "jan.kowalski@example.com", "Jan Kowalski", "PGL-8F3A2C1B", "LO381", "Warsaw (WAW)", "London (LHR)",
            LocalDateTime.of(2027, 6, 20, 8, 30), "12A");

    @Mock
    private JavaMailSender mailSender;

    private SmtpNotificationService notificationService;

    @BeforeEach
    void setUp() {
        notificationService = new SmtpNotificationService(mailSender, FROM);
    }

    @Test
    void sendsConfirmationWithReservationFlightAndDepartureDetails() {
        notificationService.sendReservationConfirmation(MAIL);

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        SimpleMailMessage message = captor.getValue();
        assertThat(message.getFrom()).isEqualTo(FROM);
        assertThat(message.getTo()).containsExactly("jan.kowalski@example.com");
        assertThat(message.getSubject()).isEqualTo("Flight Reservation Confirmation - PGL-8F3A2C1B (LO381)");
        assertThat(message.getText())
                .contains("Dear Jan Kowalski,")
                .contains("Reservation number: PGL-8F3A2C1B")
                .contains("Flight number: LO381")
                .contains("Departure: 2027-06-20 08:30 (Europe/Warsaw)")
                .contains("Route: Warsaw (WAW) → London (LHR)")
                .contains("Seat: 12A");
    }

    @Test
    void swallowsMailExceptionSoThatCommittedReservationIsNotAffected() {
        doThrow(new MailSendException("SMTP server unavailable")).when(mailSender).send(any(SimpleMailMessage.class));

        assertThatNoException().isThrownBy(() -> notificationService.sendReservationConfirmation(MAIL));
        verify(mailSender).send(any(SimpleMailMessage.class));
    }

    @Test
    void usesSmtpImplementationOnlyWhenMailIsEnabled() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withBean(JavaMailSender.class, () -> mock(JavaMailSender.class))
                .withUserConfiguration(SmtpNotificationService.class, LoggingNotificationService.class)
                .withPropertyValues("app.mail.from=" + FROM);

        runner.withPropertyValues("app.mail.enabled=true").run(context -> assertThat(context)
                .hasSingleBean(NotificationService.class)
                .getBean(NotificationService.class).isInstanceOf(SmtpNotificationService.class));
        runner.withPropertyValues("app.mail.enabled=false").run(context -> assertThat(context)
                .hasSingleBean(NotificationService.class)
                .getBean(NotificationService.class).isInstanceOf(LoggingNotificationService.class));
        runner.run(context -> assertThat(context)
                .hasSingleBean(NotificationService.class)
                .getBean(NotificationService.class).isInstanceOf(LoggingNotificationService.class));
    }
}
