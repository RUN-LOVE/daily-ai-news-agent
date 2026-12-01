package com.newsagent.briefing;

import java.time.Duration;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;

public final class DeliveryPlanner {

    private static final Duration CATCH_UP_WINDOW = Duration.ofMinutes(10);

    private DeliveryPlanner() {
    }

    public static boolean isDue(String deliverTime, LocalTime now) {
        if (deliverTime == null || deliverTime.isBlank() || now == null) {
            return false;
        }
        try {
            LocalTime scheduled = LocalTime.parse(deliverTime);
            long elapsedSeconds = now.toSecondOfDay() - scheduled.toSecondOfDay();
            if (elapsedSeconds < 0) {
                // 跨零点：例如 23:55 的推送时间，在次日 00:01 仍应命中补发窗口。
                elapsedSeconds += 24 * 60 * 60;
            }
            return elapsedSeconds >= 0 && elapsedSeconds < CATCH_UP_WINDOW.getSeconds();
        } catch (DateTimeParseException exception) {
            return false;
        }
    }
}
