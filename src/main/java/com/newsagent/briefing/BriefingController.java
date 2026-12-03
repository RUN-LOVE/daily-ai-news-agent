package com.newsagent.briefing;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import com.newsagent.profile.Profile;
import com.newsagent.profile.ProfileService;

import java.time.LocalDate;
import java.util.Map;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;

@RestController
public class BriefingController {

    private final BriefingService briefingService;
    private final ProfileService profileService;
    private final BriefingDeliveryService deliveryService;

    public BriefingController(BriefingService briefingService,
                              ProfileService profileService,
                              BriefingDeliveryService deliveryService) {
        this.briefingService = briefingService;
        this.profileService = profileService;
        this.deliveryService = deliveryService;
    }

    @PostMapping("/api/agent/run")
    public Briefing runNow() {
        return briefingService.generateToday(true);
    }

    @PostMapping("/api/email/test")
    public Map<String, String> sendTestEmail() {
        Profile profile = profileService.get();
        if (profile.email() == null || profile.email().isBlank()) {
            throw new IllegalArgumentException("偏好中未填写邮箱");
        }
        deliveryService.sendTest(profile.email(), profile.displayName());
        return Map.of("message", "测试邮件已发送");
    }

    @GetMapping("/api/briefings")
    public List<BriefingSummary> list() {
        return briefingService.listRecent();
    }

    /** 发送当前简报；未指定日期且今天尚无简报时，先生成再发送。 */
    @PostMapping("/api/briefings/email")
    public Map<String, Object> sendBriefingEmail(@RequestParam(required = false) String date) {
        Profile profile = profileService.get();
        deliveryService.validateManualEmail(profile);

        boolean sendToday = date == null || date.isBlank();
        String targetDate = sendToday ? LocalDate.now().toString() : date;
        validateDate(targetDate);
        Optional<Briefing> existing = briefingService.findByDate(targetDate);
        if (!sendToday && existing.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "简报不存在");
        }

        Briefing briefing = existing.orElseGet(() -> briefingService.generateToday(false));
        // 新生成的简报可能已由 EMAIL 自动推送；此时不再重复发送。
        String status = deliveryService.sendManually(briefing, profile, existing.isPresent());
        if (!"SENT".equals(status) && !"SKIPPED".equals(status)) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "邮件发送失败: " + status);
        }
        return Map.of("briefing", briefing, "status", "SENT",
                "message", "简报已发送到 " + profile.email());
    }

    @GetMapping("/api/briefings/{date}")
    public Briefing detail(@PathVariable String date) {
        validateDate(date);
        return briefingService.findByDate(date)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "简报不存在"));
    }

    /**
     * 把某天已生成的简报原样重发到当前偏好中的邮箱。
     * 不重新生成内容、不消耗模型额度；用户换收件邮箱后可用它再收一次。
     */
    @PostMapping("/api/briefings/{date}/resend")
    public Map<String, String> resend(@PathVariable String date) {
        validateDate(date);
        Profile profile = profileService.get();
        if (!"EMAIL".equalsIgnoreCase(profile.pushChannel())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "当前推送渠道不是 EMAIL，请先在偏好中切换");
        }
        Briefing briefing = briefingService.findByDate(date)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "简报不存在"));

        String status = deliveryService.resend(briefing, profile);
        if (!"SENT".equals(status)) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "重发未完成: " + status);
        }
        return Map.of("message", "简报已重新发送到 " + profile.email(),
                "date", date, "status", status);
    }

    @DeleteMapping("/api/briefings/{date}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String date) {
        validateDate(date);
        if (!briefingService.delete(date)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "简报不存在");
        }
    }

    private static void validateDate(String date) {
        try {
            LocalDate.parse(date);
        } catch (DateTimeParseException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "日期格式应为 YYYY-MM-DD");
        }
    }
}
