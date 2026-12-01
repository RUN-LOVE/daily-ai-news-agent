package com.newsagent.briefing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BriefingLanguageValidatorTest {

    @Test
    void acceptsMatchingLanguages() {
        String english = "# AI Daily Briefing\n\nThe model released a new agent workflow with stronger reasoning "
                + "and better tool calling across many benchmarks this week.";
        String chinese = "# AI 每日简报\n\n本周模型发布了新的智能体工作流，在多个基准测试中展现出更强的推理能力与工具调用表现。";

        assertTrue(BriefingLanguageValidator.matches(english, "en"));
        assertTrue(BriefingLanguageValidator.matches(chinese, "zh"));
    }

    @Test
    void rejectsWrongLanguage() {
        String chinese = "# AI 每日简报\n\n本周模型发布了新的智能体工作流，在多个基准测试中展现出更强的推理能力与工具调用表现。";
        String english = "# AI Daily Briefing\n\nThe model released a new agent workflow with stronger reasoning "
                + "and better tool calling across many benchmarks this week.";

        assertFalse(BriefingLanguageValidator.matches(chinese, "en"));
        assertFalse(BriefingLanguageValidator.matches(english, "zh"));
    }

    @Test
    void toleratesShortFallbackAnswers() {
        assertTrue(BriefingLanguageValidator.matches("已生成 1 条简报", "en"));
    }
}
