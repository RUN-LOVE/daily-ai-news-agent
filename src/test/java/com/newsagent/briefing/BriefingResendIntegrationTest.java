package com.newsagent.briefing;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.Properties;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.db-path=target/test-data/briefing-resend.db",
        "app.workspace=target/test-workspace-resend",
        "app.scheduler-enabled=false",
        "app.mail.enabled=true",
        "app.mail.from=sender@example.com",
        "spring.mail.username=sender@example.com",
        "spring.mail.password=test-password"
})
@AutoConfigureMockMvc
class BriefingResendIntegrationTest {

    private static final String DATE = LocalDate.now().toString();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private JavaMailSender mailSender;

    @BeforeEach
    void setUp() {
        when(mailSender.createMimeMessage())
                .thenAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));

        jdbcTemplate.update("DELETE FROM briefing");
        jdbcTemplate.update("DELETE FROM briefing_delivery");
        jdbcTemplate.update("DELETE FROM profile");

        jdbcTemplate.update("""
                INSERT INTO briefing (briefing_date, title, content, file_path, steps_json,
                                      llm_calls, stop_reason, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, DATE, "测试简报", "# 今日简报正文", "reports/" + DATE + "-zh.md", "[]", 1,
                "COMPLETED", "2026-12-01T00:00:00Z");
        jdbcTemplate.update("""
                INSERT INTO briefing_delivery (briefing_date, run_token, language, status,
                                               error, attempted_at, sent_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, DATE, "token-1", "zh", "SENT", "", "2026-12-01T00:00:00Z",
                "2026-12-01T00:00:00Z");
        insertProfile("new@example.com", "EMAIL");
    }

    @Test
    void resendsExistingBriefingEvenThoughItWasAlreadySent() throws Exception {
        mockMvc.perform(post("/api/briefings/" + DATE + "/resend"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SENT"))
                .andExpect(jsonPath("$.message", containsString("new@example.com")));

        verify(mailSender).send(any(MimeMessage.class));
        assertEquals("SENT", jdbcTemplate.queryForObject(
                "SELECT status FROM briefing_delivery WHERE briefing_date = ?", String.class, DATE));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM briefing WHERE briefing_date = ?", Integer.class, DATE).intValue(),
                "重发不应重新生成或覆盖简报");
    }

    @Test
    void sendsDisplayedBriefingEvenWhenAutomaticChannelIsInbox() throws Exception {
        jdbcTemplate.update("UPDATE profile SET push_channel = 'INBOX' WHERE id = 1");

        mockMvc.perform(post("/api/briefings/email").param("date", DATE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SENT"))
                .andExpect(jsonPath("$.briefing.content").value("# 今日简报正文"));

        verify(mailSender).send(any(MimeMessage.class));
    }

    @Test
    void returnsNotFoundForUnknownDate() throws Exception {
        mockMvc.perform(post("/api/briefings/2020-01-01/resend"))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsInvalidDate() throws Exception {
        mockMvc.perform(post("/api/briefings/not-a-date/resend"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsWhenPushChannelIsNotEmail() throws Exception {
        jdbcTemplate.update("UPDATE profile SET push_channel = 'INBOX' WHERE id = 1");

        mockMvc.perform(post("/api/briefings/" + DATE + "/resend"))
                .andExpect(status().isBadRequest());
    }

    private void insertProfile(String email, String channel) {
        jdbcTemplate.update("""
                INSERT INTO profile (id, display_name, role, email, topics_json, keywords_json,
                                     exclude_keywords_json, sources_json, language, max_items,
                                     deliver_time, push_channel, updated_at)
                VALUES (1, ?, ?, ?, '[]', '[]', '[]', '[]', 'zh', 8, '08:30', ?, ?)
                """, "Tester", "", email, channel, "2026-12-01T00:00:00Z");
    }
}
