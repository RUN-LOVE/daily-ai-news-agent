package com.newsagent.briefing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BriefingEmailFormatterTest {

    @Test
    void removesMarkdownMarkersButKeepsReadableLinks() {
        String markdown = """
                # AI 每日简报 · 2026-12-03

                > 面向：小王

                ---

                ## 1. 新模型发布
                - **来源**：量子位
                - **链接**：[查看原文](https://example.com/news?id=1)
                **摘要**：这是 *重要* 新闻。
                """;

        assertEquals("""
                AI 每日简报 · 2026-12-03

                面向：小王

                1. 新模型发布
                来源：量子位
                链接：查看原文：https://example.com/news?id=1
                摘要：这是 重要 新闻。""",
                BriefingEmailFormatter.toPlainText(markdown));
    }
}
