package cn.fanqie.pomodoro.web;

import cn.fanqie.pomodoro.dto.ApiDtos.StatsReportResponse;
import cn.fanqie.pomodoro.dto.ApiDtos.StatsResponse;
import cn.fanqie.pomodoro.dto.ApiDtos.StatsTrendResponse;
import cn.fanqie.pomodoro.service.StatsService;
import java.nio.charset.StandardCharsets;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/stats")
public class StatsController {
    private final StatsService stats;

    public StatsController(StatsService stats) {
        this.stats = stats;
    }

    @GetMapping("/today")
    public StatsResponse today() {
        return stats.today();
    }

    @GetMapping("/range")
    public StatsTrendResponse range(@RequestParam(defaultValue = "7") int days) {
        return stats.trend(days);
    }

    @GetMapping("/report")
    public StatsReportResponse report(@RequestParam(defaultValue = "WEEK") String range) {
        return stats.report(range);
    }

    @GetMapping("/report.csv")
    public ResponseEntity<byte[]> reportCsv(@RequestParam(defaultValue = "WEEK") String range) {
        StatsReportResponse report = stats.report(range);
        String csv = "\uFEFF" + stats.reportCsv(report);
        byte[] body = csv.getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("fanqie-report-" + report.range().toLowerCase() + ".csv")
                        .build()
                        .toString())
                .body(body);
    }
}
