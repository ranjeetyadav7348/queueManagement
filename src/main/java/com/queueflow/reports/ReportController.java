package com.queueflow.reports;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private final DailyReportService dailyReportService;
    private final AnalyticsService analyticsService;

    @GetMapping("/daily")
    public List<DailyReportService.DoctorDaySummary> daily(@RequestParam(required = false) LocalDate date) {
        return dailyReportService.summarize(date != null ? date : LocalDate.now());
    }

    /** Defaults to the trailing 30 days - "today" alone doesn't say anything about a trend. */
    @GetMapping("/analytics")
    public AnalyticsService.AnalyticsSummary analytics(
            @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
        LocalDate effectiveTo = to != null ? to : LocalDate.now();
        LocalDate effectiveFrom = from != null ? from : effectiveTo.minusDays(30);
        return analyticsService.summarize(effectiveFrom, effectiveTo);
    }
}
