package com.newsagent.briefing;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import com.newsagent.profile.Profile;
import com.newsagent.profile.ProfileService;

import java.time.LocalDate;
import java.util.Map;
import java.time.format.DateTimeParseException;
import java.util.List;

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

    @GetMapping("/api/briefings/{date}")
    public Briefing detail(@PathVariable String date) {
        try {
            LocalDate.parse(date);
        } catch (DateTimeParseException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "日期格式应为 YYYY-MM-DD");
        }
        return briefingService.findByDate(date)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "简报不存在"));
    }
}
