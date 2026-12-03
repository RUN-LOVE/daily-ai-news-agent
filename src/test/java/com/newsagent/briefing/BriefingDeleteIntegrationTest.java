package com.newsagent.briefing;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.db-path=target/test-data/briefing-delete.db",
        "app.workspace=target/test-workspace-delete",
        "app.scheduler-enabled=false"
})
@AutoConfigureMockMvc
class BriefingDeleteIntegrationTest {

    private static final String DATE = LocalDate.now().toString();
    private static final Path WORKSPACE = Path.of("target/test-workspace-delete").toAbsolutePath().normalize();
    private static final Path REPORT = WORKSPACE.resolve("reports").resolve(DATE + "-zh.md");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private BriefingService briefingService;

    @BeforeEach
    void setUp() throws IOException {
        jdbcTemplate.update("DELETE FROM briefing");
        jdbcTemplate.update("DELETE FROM briefing_delivery");
        jdbcTemplate.update("DELETE FROM profile");

        Files.createDirectories(WORKSPACE.resolve("sources"));
        Files.writeString(WORKSPACE.resolve("sources/feeds.json"), """
                [{"id":"test-feed","name":"测试源","url":"https://example.com/rss",
                  "type":"rss","language":"zh","focus":"AI"}]
                """);
        Files.createDirectories(REPORT.getParent());
        Files.writeString(REPORT, "# AI 每日简报 · " + DATE);

        jdbcTemplate.update("""
                INSERT INTO briefing (briefing_date, title, content, file_path, steps_json,
                                      llm_calls, stop_reason, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, DATE, "测试简报", "# 内容", "reports/" + DATE + "-zh.md", "[]", 1,
                "COMPLETED", "2026-12-01T00:00:00Z");
        jdbcTemplate.update("""
                INSERT INTO briefing_delivery (briefing_date, run_token, language, status,
                                               error, attempted_at, sent_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, DATE, "token-1", "zh", "SENT", "", "2026-12-01T00:00:00Z",
                "2026-12-01T00:00:00Z");
    }

    @Test
    void deletesBriefingReportAndDeliveryState() throws Exception {
        mockMvc.perform(delete("/api/briefings/" + DATE))
                .andExpect(status().isNoContent());

        Integer remaining = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM briefing", Integer.class);
        assertEquals(0, remaining.intValue());
        assertEquals("DELETED", jdbcTemplate.queryForObject(
                "SELECT status FROM briefing_delivery WHERE briefing_date = ?", String.class, DATE));
        assertFalse(Files.exists(REPORT));
        assertTrue(briefingService.existsToday(), "删除后当天不应被定时器自动重建");

        mockMvc.perform(get("/api/briefings/" + DATE))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/briefings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void returnsNotFoundForUnknownDate() throws Exception {
        mockMvc.perform(delete("/api/briefings/2020-01-01"))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsInvalidDate() throws Exception {
        mockMvc.perform(delete("/api/briefings/not-a-date"))
                .andExpect(status().isBadRequest());
    }
}
