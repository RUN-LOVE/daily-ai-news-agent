package com.newsagent.briefing;

import com.newsagent.config.MailDeliveryProperties;
import com.newsagent.profile.Profile;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.mail.MailProperties;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BriefingDeliveryServiceTest {

    private JavaMailSender mailSender;
    private MailProperties mailProperties;
    private MailDeliveryProperties deliveryProperties;
    private DeliveryRepository repository;
    private BriefingDeliveryService service;

    @BeforeEach
    void setUp() {
        mailSender = mock(JavaMailSender.class);
        mailProperties = new MailProperties();
        mailProperties.setUsername("sender@example.com");
        mailProperties.setPassword("app-password");
        deliveryProperties = new MailDeliveryProperties(true, "sender@example.com");
        repository = mock(DeliveryRepository.class);
        service = new BriefingDeliveryService(mailSender, mailProperties, deliveryProperties, repository);
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
    }

    @Test
    void skipsDeliveryForInboxChannel() {
        service.deliver(briefing(), profile("INBOX"), false);

        verify(repository).save("2026-11-30", "token-1", "en", "SKIPPED", "");
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void sendsEmailWhenConfigured() {
        service.deliver(briefing(), profile("EMAIL"), false);

        verify(mailSender).send(any(MimeMessage.class));
        verify(repository).save("2026-11-30", "token-1", "en", "SENT", "");
    }

    @Test
    void doesNotSendTwiceForSameRun() {
        when(repository.findByDate("2026-11-30"))
                .thenReturn(Optional.of(new DeliveryRepository.DeliveryState("token-1", "SENT")));

        service.deliver(briefing(), profile("EMAIL"), false);

        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void recordsDisabledConfiguration() {
        service = new BriefingDeliveryService(mailSender, mailProperties,
                new MailDeliveryProperties(false, "sender@example.com"), repository);

        service.deliver(briefing(), profile("EMAIL"), false);

        verify(repository).save("2026-11-30", "token-1", "en", "DISABLED", "PUSH_EMAIL_ENABLED=false");
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void testEmailRequiresSmtpCredentials() {
        mailProperties.setPassword("");

        assertThrows(IllegalStateException.class, () -> service.sendTest("to@example.com", "Tester"));
    }

    private static Briefing briefing() {
        return new Briefing("2026-11-30", "测试简报", "# AI Daily Briefing\n\nSample content.",
                "reports/2026-11-30-en.md", List.of(), 1, "COMPLETED", "token-1");
    }

    private static Profile profile(String channel) {
        return new Profile("Tester", "Developer", "tester@example.com", List.of("AI Agent"),
                List.of(), List.of(), List.of("test-feed"), "en", 5, "08:30", channel,
                Instant.now().toString());
    }
}
