package com.newsagent.briefing;

/**
 * 用字符比例粗略判断简报正文是否符合用户选择的语言。
 * 这里不追求语言学级别的准确度，只用来发现“明显写错语言”的情况，
 * 避免在英文简报里混入大段中文（或反过来）。
 */
public final class BriefingLanguageValidator {

    private static final int MIN_CHECK_LENGTH = 40;

    private BriefingLanguageValidator() {
    }

    public static boolean matches(String content, String language) {
        if (content == null || content.length() < MIN_CHECK_LENGTH) {
            // 很短的兜底回答没有足够信息判断，交给调用方按原样使用。
            return true;
        }
        int cjk = countCjk(content);
        int letters = countLetters(content);
        if (letters == 0) {
            return true;
        }
        if ("en".equalsIgnoreCase(language)) {
            // 允许少量中文专有名词/来源名，但不能出现成段中文。
            return cjk <= Math.max(8, letters * 0.03);
        }
        return cjk >= Math.max(10, letters * 0.05);
    }

    private static int countCjk(String value) {
        int count = 0;
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch >= '\u4e00' && ch <= '\u9fff') {
                count++;
            }
        }
        return count;
    }

    private static int countLetters(String value) {
        int count = 0;
        for (int i = 0; i < value.length(); i++) {
            if (Character.isLetter(value.charAt(i))) {
                count++;
            }
        }
        return count;
    }
}
