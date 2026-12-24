package com.queueflow.conversation;

import com.queueflow.config.ClinicClock;
import com.queueflow.doctor.Doctor;
import com.queueflow.doctor.DoctorRepository;
import com.queueflow.reports.DoctorDashboardService;
import com.queueflow.reports.DoctorDashboardService.Row;
import com.queueflow.whatsapp.InboundMessage;
import com.queueflow.whatsapp.WhatsAppClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

/**
 * If the sender's number belongs to a doctor, they get a report menu instead of the patient
 * booking flow: today's summary plus missed / cancelled / attended / waiting lists with
 * names and numbers for callbacks. Runs inside the tenant context set by the router.
 */
@Component
@RequiredArgsConstructor
public class DoctorWhatsAppMenu {

    private static final int MAX_LISTED = 25;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("h:mm a");

    private final DoctorRepository doctorRepository;
    private final DoctorDashboardService dashboardService;
    private final WhatsAppClient whatsAppClient;
    private final ClinicClock clock;
    private final AdminWhatsAppMenu adminMenu;
    private final StaffAttendanceMenu attendanceMenu;
    private final DoctorSlotMenu slotMenu;

    /** @return true if the message came from a doctor and was handled here. */
    public boolean handle(InboundMessage message) {
        Optional<Doctor> doctor = findDoctor(message.fromPhoneNumber());
        if (doctor.isEmpty()) {
            return false;
        }
        String phone = message.fromPhoneNumber();
        String input = message.effectiveInput();
        if (StaffAttendanceMenu.isAttendanceInput(input) || input.equalsIgnoreCase("attendance")) {
            java.util.Set<Long> allowed = doctor.get().isAdmin()
                    ? doctorRepository.findByActiveTrue().stream().map(Doctor::getId).collect(java.util.stream.Collectors.toSet())
                    : java.util.Set.of(doctor.get().getId());
            attendanceMenu.handle(phone, input, allowed);
            return true;
        }
        if (DoctorSlotMenu.isSlotInput(input) || input.equalsIgnoreCase("slots")) {
            slotMenu.handle(phone, input, doctor.get()); // available to admins too - it manages the sender's own schedule
            return true;
        }
        if (doctor.get().isAdmin()) {
            adminMenu.handle(phone, input, doctor.get());
            return true;
        }
        var dashboard = dashboardService.build(doctor.get(), clock.today());

        switch (input) {
            case "dr:report" -> whatsAppClient.sendText(phone, summaryText(dashboard));
            case "dr:missed" -> whatsAppClient.sendText(phone, listText("Missed (no-show / skipped)", dashboard.patients(), "MISSED"));
            case "dr:cancelled" -> whatsAppClient.sendText(phone, listText("Cancelled", dashboard.patients(), "CANCELLED"));
            case "dr:attended" -> whatsAppClient.sendText(phone, listText("Attended", dashboard.patients(), "ATTENDED"));
            case "dr:waiting" -> whatsAppClient.sendText(phone, listText("Waiting / upcoming", dashboard.patients(), "WAITING"));
            default -> {
                // Anything else (including "hi" / "menu") shows the menu.
                whatsAppClient.sendInteractiveList(phone,
                        "👋 Hello " + doctor.get().getName() + " - what would you like to do?", "Choose",
                        List.of(new WhatsAppClient.ListRow(DoctorSlotMenu.MENU_ID, "🗓️ My slots", "Extend, close tomorrow, take a day off"),
                                new WhatsAppClient.ListRow("dr:report", "Today's report", "Totals at a glance"),
                                new WhatsAppClient.ListRow("dr:missed", "Missed patients", "No-shows - call back"),
                                new WhatsAppClient.ListRow("dr:cancelled", "Cancelled patients", "Cancelled - call back"),
                                new WhatsAppClient.ListRow("dr:attended", "Attended patients", "Seen / in consult"),
                                new WhatsAppClient.ListRow("dr:waiting", "Waiting patients", "Booked, not yet seen"),
                                new WhatsAppClient.ListRow("st:list", "Mark attendance", "Past slots - attended / missed")));
            }
        }
        return true;
    }

    private Optional<Doctor> findDoctor(String fromPhone) {
        String from = digits(fromPhone);
        if (from.length() < 8) {
            return Optional.empty();
        }
        // Compare on the last 10 digits so "+91 98765 43210" matches "919876543210" either way round.
        String fromTail = tail(from);
        return doctorRepository.findByActiveTrue().stream()
                .filter(d -> d.getPhoneNumber() != null && tail(digits(d.getPhoneNumber())).equals(fromTail))
                .findFirst();
    }

    private static String digits(String s) {
        return s == null ? "" : s.replaceAll("[^0-9]", "");
    }

    private static String tail(String digits) {
        return digits.length() > 10 ? digits.substring(digits.length() - 10) : digits;
    }

    private String summaryText(DoctorDashboardService.Dashboard d) {
        var s = d.summary();
        return "Report for " + d.date() + " - " + d.doctorName() + "\n"
                + "Total booked: " + s.total() + "\n"
                + "Attended: " + s.attended() + "\n"
                + "Waiting: " + s.waiting() + "\n"
                + "Missed: " + s.missed() + "\n"
                + "Cancelled: " + s.cancelled() + "\n\nReply \"menu\" for more.";
    }

    private String listText(String title, List<Row> all, String category) {
        List<Row> rows = all.stream().filter(r -> r.category().equals(category)).toList();
        if (rows.isEmpty()) {
            return title + ": none today.\n\nReply \"menu\" for more.";
        }
        StringBuilder sb = new StringBuilder(title).append(" (").append(rows.size()).append("):\n");
        rows.stream().limit(MAX_LISTED).forEach(r -> sb.append("#").append(r.queueNumber()).append(" ")
                .append(r.patientName()).append(" - ").append(r.phoneNumber() == null ? "no number" : "+" + digits(r.phoneNumber()))
                .append(r.slotStart() == null ? "" : " (" + r.slotStart().format(TIME_FMT) + ")").append("\n"));
        if (rows.size() > MAX_LISTED) {
            sb.append("...and ").append(rows.size() - MAX_LISTED).append(" more - see the web dashboard.\n");
        }
        return sb.append("\nReply \"menu\" for more.").toString();
    }
}
