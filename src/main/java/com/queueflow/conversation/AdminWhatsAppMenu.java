package com.queueflow.conversation;

import com.queueflow.config.ClinicClock;
import com.queueflow.doctor.Doctor;
import com.queueflow.doctor.DoctorRepository;
import com.queueflow.reports.DoctorDashboardService;
import com.queueflow.reports.DoctorDashboardService.Dashboard;
import com.queueflow.reports.DoctorDashboardService.Row;
import com.queueflow.whatsapp.WhatsAppClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * WhatsApp admin dashboard: same data as the web dashboard, but across ALL doctors of the
 * clinic - overview, per-doctor drill-down, and clinic-wide missed / cancelled lists with
 * numbers for callbacks. Reached via DoctorWhatsAppMenu when the sender's doctor row is
 * flagged admin.
 */
@Component
@RequiredArgsConstructor
public class AdminWhatsAppMenu {

    private static final int MAX_LISTED = 30;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("h:mm a");

    private final DoctorRepository doctorRepository;
    private final DoctorDashboardService dashboardService;
    private final WhatsAppClient whatsAppClient;
    private final ClinicClock clock;

    public void handle(String phone, String input, Doctor admin) {
        List<Doctor> doctors = doctorRepository.findByActiveTrue().stream()
                .sorted(java.util.Comparator.comparing(Doctor::getId)).toList();

        if (input.startsWith("adm:doc:")) {
            long id = Long.parseLong(input.substring("adm:doc:".length()));
            doctors.stream().filter(d -> d.getId() == id).findFirst()
                    .ifPresentOrElse(d -> whatsAppClient.sendText(phone, doctorText(dashboardService.build(d, clock.today()))),
                            () -> sendMenu(phone, admin));
            return;
        }
        switch (input) {
            case "adm:overview" -> whatsAppClient.sendText(phone, overviewText(dashboards(doctors)));
            case "adm:missed" -> whatsAppClient.sendText(phone, clinicList("Missed (no-show / skipped)", dashboards(doctors), "MISSED"));
            case "adm:cancelled" -> whatsAppClient.sendText(phone, clinicList("Cancelled", dashboards(doctors), "CANCELLED"));
            case "adm:doctors" -> sendDoctorPicker(phone, doctors);
            default -> sendMenu(phone, admin);
        }
    }

    private void sendMenu(String phone, Doctor admin) {
        whatsAppClient.sendInteractiveList(phone, "Admin dashboard - choose a report for today:", "Reports",
                List.of(new WhatsAppClient.ListRow("adm:overview", "All doctors overview", "Totals per doctor"),
                        new WhatsAppClient.ListRow("adm:missed", "Missed - all doctors", "No-shows to call back"),
                        new WhatsAppClient.ListRow("adm:cancelled", "Cancelled - all doctors", "Cancelled to call back"),
                        new WhatsAppClient.ListRow("adm:doctors", "A single doctor", "Pick a doctor"),
                        new WhatsAppClient.ListRow("st:list", "Mark attendance", "Past slots - attended / missed"),
                        new WhatsAppClient.ListRow(DoctorSlotMenu.MENU_ID, "🗓️ My slots", "Extend, close tomorrow, take a day off")));
    }

    private void sendDoctorPicker(String phone, List<Doctor> doctors) {
        // WhatsApp lists max out at 10 rows; the sender truncates, so say so if there are more.
        List<WhatsAppClient.ListRow> rows = doctors.stream()
                .map(d -> new WhatsAppClient.ListRow("adm:doc:" + d.getId(), trim(d.getName(), 24), trim(d.getDepartment(), 72)))
                .toList();
        whatsAppClient.sendInteractiveList(phone, "Which doctor?", "Doctors", rows);
    }

    private List<Dashboard> dashboards(List<Doctor> doctors) {
        List<Dashboard> out = new ArrayList<>();
        doctors.forEach(d -> out.add(dashboardService.build(d, clock.today())));
        return out;
    }

    private String overviewText(List<Dashboard> all) {
        int total = 0, attended = 0, waiting = 0, missed = 0, cancelled = 0;
        StringBuilder sb = new StringBuilder("Clinic report for " + clock.today() + "\n\n");
        for (Dashboard d : all) {
            var s = d.summary();
            total += s.total(); attended += s.attended(); waiting += s.waiting();
            missed += s.missed(); cancelled += s.cancelled();
            sb.append(d.doctorName()).append(": ").append(s.total()).append(" booked, ")
                    .append(s.attended()).append(" attended, ").append(s.missed()).append(" missed, ")
                    .append(s.cancelled()).append(" cancelled\n");
        }
        return sb.append("\nTOTAL: ").append(total).append(" booked | ").append(attended).append(" attended | ")
                .append(waiting).append(" waiting | ").append(missed).append(" missed | ")
                .append(cancelled).append(" cancelled\n\nReply \"menu\" for more.").toString();
    }

    private String doctorText(Dashboard d) {
        var s = d.summary();
        StringBuilder sb = new StringBuilder(d.doctorName() + " - " + d.date() + "\n"
                + s.total() + " booked | " + s.attended() + " attended | " + s.waiting() + " waiting | "
                + s.missed() + " missed | " + s.cancelled() + " cancelled\n");
        appendRows(sb, "Missed", d.patients(), "MISSED", null);
        appendRows(sb, "Cancelled", d.patients(), "CANCELLED", null);
        return sb.append("\nReply \"menu\" for more.").toString();
    }

    private String clinicList(String title, List<Dashboard> all, String category) {
        StringBuilder sb = new StringBuilder(title).append(" - ").append(clock.today()).append("\n");
        boolean any = false;
        for (Dashboard d : all) {
            if (d.patients().stream().anyMatch(r -> r.category().equals(category))) {
                any = true;
                appendRows(sb, d.doctorName(), d.patients(), category, null);
            }
        }
        if (!any) {
            sb.append("None today.\n");
        }
        sb.append("\nReply \"menu\" for more.");
        // WhatsApp text messages cap at 4096 characters.
        return sb.length() > 3900 ? sb.substring(0, 3850) + "\n...(truncated - use a single doctor's report)" : sb.toString();
    }

    private void appendRows(StringBuilder sb, String heading, List<Row> all, String category, Integer limit) {
        List<Row> rows = all.stream().filter(r -> r.category().equals(category)).toList();
        if (rows.isEmpty()) {
            return;
        }
        sb.append("\n").append(heading).append(" (").append(rows.size()).append("):\n");
        rows.stream().limit(MAX_LISTED).forEach(r -> sb.append("#").append(r.queueNumber()).append(" ")
                .append(r.patientName()).append(" - ")
                .append(r.phoneNumber() == null ? "no number" : "+" + r.phoneNumber().replaceAll("[^0-9]", ""))
                .append(r.slotStart() == null ? "" : " (" + r.slotStart().format(TIME_FMT) + ")").append("\n"));
        if (rows.size() > MAX_LISTED) {
            sb.append("...and ").append(rows.size() - MAX_LISTED).append(" more\n");
        }
    }

    private static String trim(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
