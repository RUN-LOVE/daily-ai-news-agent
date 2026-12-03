package com.newsagent.briefing;

/** 将简报 Markdown 转成适合邮件阅读的纯文本，同时保留原文链接。 */
final class BriefingEmailFormatter {

    private BriefingEmailFormatter() {
    }

    static String toPlainText(String markdown) {
        if (markdown == null || markdown.isBlank()) {
            return "";
        }

        StringBuilder result = new StringBuilder();
        String normalized = markdown.replace("\r\n", "\n").replace('\r', '\n');
        for (String rawLine : normalized.split("\n", -1)) {
            String line = rawLine.strip();
            if (line.matches("^(?:```|~~~).*")) {
                continue;
            }
            if (line.matches("^(?:[-*_]\\s*){3,}$")) {
                continue;
            }

            line = line.replaceFirst("^#{1,6}\\s+", "")
                    .replaceFirst("^>\\s?", "")
                    .replaceFirst("^[-*+]\\s+", "");
            line = line.replaceAll("!\\[([^]]*)]\\((https?://[^)]+)\\)", "$1 ($2)")
                    .replaceAll("\\[([^]]+)]\\((https?://[^)]+)\\)", "$1：$2")
                    .replaceAll("<(https?://[^>]+)>", "$1")
                    .replace("**", "")
                    .replace("__", "")
                    .replace("~~", "")
                    .replace("`", "")
                    .replaceAll("(?<!\\w)\\*([^*\\n]+)\\*(?!\\w)", "$1")
                    .replaceAll("(?<!\\w)_([^_\\n]+)_(?!\\w)", "$1")
                    .replaceAll("<[^>]+>", "")
                    .strip();
            result.append(line).append('\n');
        }
        return result.toString().strip().replaceAll("\\n{3,}", "\n\n");
    }
}
