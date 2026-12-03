package com.newsagent.briefing;

import com.newsagent.config.MailDeliveryProperties;
import com.newsagent.profile.Profile;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.mail.MailProperties;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class BriefingDeliveryService {

    private static final Logger log = LoggerFactory.getLogger(BriefingDeliveryService.class);

    private final JavaMailSender mailSender;
    private final MailProperties mailProperties;
    private final MailDeliveryProperties properties;
    private final DeliveryRepository repository;

    public BriefingDeliveryService(JavaMailSender mailSender,
                                   MailProperties mailProperties,
                                   MailDeliveryProperties properties,
                                   DeliveryRepository repository) {
        this.mailSender = mailSender;
        this.mailProperties = mailProperties;
        this.properties = properties;
        this.repository = repository;
    }

    public void markDeleted(String date, String language) {
        repository.save(date, "", language, "DELETED", "");
    }

    public boolean isDeleted(String date) {
        return repository.isDeleted(date);
    }

    /**
     * 手动重发已有简报到当前偏好中的邮箱，不重新生成内容、不调用 LLM。
     * force=true 会绕过「同一次生成已发过」的去重，适用于用户更换收件邮箱后再收一次。
     *
     * @return 投递状态：SENT / FAILED / DISABLED / SKIPPED
     */
    public String resend(Briefing briefing, Profile profile) {
        log.info("手动重发简报: date={}, to={}", briefing.date(), profile.email());
        return deliver(briefing, profile, true);
    }

    public void validateManualEmail(Profile profile) {
        if (isBlank(profile.email())) {
            throw new IllegalArgumentException("请先在偏好中填写并保存邮箱");
        }
        requireSmtpConfig();
    }

    public String sendManually(Briefing briefing, Profile profile, boolean force) {
        validateManualEmail(profile);
        return deliver(briefing, profile, force, false);
    }

    /**
     * @return 本次投递的最终状态，便于调用方（如重发接口）如实反馈结果
     */
    public String deliver(Briefing briefing, Profile profile, boolean force) {
        return deliver(briefing, profile, force, true);
    }

    private String deliver(Briefing briefing, Profile profile, boolean force, boolean respectPushChannel) {
        String date = briefing.date();
        String token = briefing.createdAt();
        String language = "en".equalsIgnoreCase(profile.language()) ? "en" : "zh";

        if (respectPushChannel && !"EMAIL".equalsIgnoreCase(profile.pushChannel())) {
            repository.save(date, token, language, "SKIPPED", "");
            return "SKIPPED";
        }
        if (!properties.enabled()) {
            repository.save(date, token, language, "DISABLED", "PUSH_EMAIL_ENABLED=false");
            return "DISABLED";
        }
        if (isBlank(profile.email())) {
            repository.save(date, token, language, "FAILED", "用户邮箱为空");
            return "FAILED";
        }
        try {
            requireSmtpConfig();
        } catch (IllegalStateException exception) {
            repository.save(date, token, language, "FAILED", exception.getMessage());
            log.warn("邮件推送配置不完整: {}", exception.getMessage());
            return "FAILED";
        }

        Optional<DeliveryRepository.DeliveryState> existing = repository.findByDate(date);
        if (!force && existing.isPresent()
                && token.equals(existing.get().runToken())
                && "SENT".equals(existing.get().status())) {
            log.info("当天简报已发送过，跳过重复投递: date={}", date);
            return "SKIPPED";
        }

        String from = senderAddress();
        String subject = "AI 每日简报 · " + date + " · " + profile.displayName();
        try {
            send(from, profile.email(), subject, BriefingEmailFormatter.toPlainText(briefing.content()));
            repository.save(date, token, language, "SENT", "");
            log.info("简报邮件已发送: date={}, to={}", date, profile.email());
            return "SENT";
        } catch (Exception exception) {
            String error = String.valueOf(exception.getMessage());
            repository.save(date, token, language, "FAILED",
                    error.length() > 500 ? error.substring(0, 500) : error);
            log.warn("简报邮件发送失败: date={}, error={}", date, error);
            return "FAILED";
        }
    }

    public void sendTest(String to, String displayName) {
        requireSmtpConfig();
        if (isBlank(to)) {
            throw new IllegalArgumentException("测试邮箱不能为空");
        }
        String body = "你好，" + displayName + "。\n\n这是一封来自本地 AI 新闻助手的测试邮件。"
                + "收到它说明 SMTP 配置可用，每日简报可以正常推送。\n";
        try {
            send(senderAddress(), to, "AI 新闻助手 · 邮件推送测试", body);
            log.info("测试邮件已发送: to={}", to);
        } catch (MessagingException exception) {
            throw new IllegalStateException("测试邮件发送失败: " + exception.getMessage(), exception);
        }
    }

    private void requireSmtpConfig() {
        if (!properties.enabled()) {
            throw new IllegalStateException("邮件推送未启用，请设置 PUSH_EMAIL_ENABLED=true");
        }
        if (isBlank(mailProperties.getUsername()) || isBlank(mailProperties.getPassword())) {
            throw new IllegalStateException("SMTP 账号或授权码未配置，请填写 MAIL_USERNAME 和 MAIL_PASSWORD");
        }
        if (isBlank(senderAddress())) {
            throw new IllegalStateException("发件邮箱未配置，请填写 MAIL_FROM 或 MAIL_USERNAME");
        }
    }

    private String senderAddress() {
        return isBlank(properties.from()) ? mailProperties.getUsername() : properties.from();
    }

    private void send(String from, String to, String subject, String text) throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
        helper.setFrom(from);
        helper.setTo(to);
        helper.setSubject(subject);
        helper.setText(text, false);
        mailSender.send(message);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
