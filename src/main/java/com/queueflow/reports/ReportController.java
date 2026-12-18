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

    @GetMapping("/daily")
    public List<DailyReportService.DoctorDaySummary> daily(@RequestParam(required = false) LocalDate date) {
        return dailyReportService.summarize(date != null ? date : LocalDate.now());
    }
}
