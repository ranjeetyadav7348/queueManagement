package com.queueflow.conversation;

import com.queueflow.config.ClinicClock;
import com.queueflow.doctor.Doctor;
import com.queueflow.scheduling.DoctorSlotService;
import com.queueflow.scheduling.DoctorSlotService.CloseResult;
import com.queueflow.scheduling.DoctorSlotService.DaySummary;
import com.queueflow.whatsapp.WhatsAppClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * WhatsApp "My slots" menu for a doctor: see the next few days, extend today, close the rest of
 * today / tomorrow / any day in the next two weeks, and reopen. Everything is list/button taps -
 * no free-text parsing, so there is no conversation state to keep. Ids starting "dr:slots" or
 * "dr:sl:" belong here. Runs inside the tenant context set by the router.
 */
@Component
@RequiredArgsConstructor
public class DoctorSlotMenu {

    public static final String MENU_ID = "dr:slots";
    private static final String PREFIX = "dr:sl:";
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH);
    private static final int PICKER_DAYS = 7;

    private final DoctorSlotService slotService;
    private final WhatsAppClient whatsAppClient;
    private final ClinicClock clock;

    public static boolean isSlotInput(String input) {
        return input != null && (input.equals(MENU_ID) || input.startsWith(PREFIX));
    }

    public void handle(String phone, String input, Doctor doctor) {
        LocalDate today = clock.today();
        if (!input.startsWith(PREFIX)) {
            sendMenu(phone, doctor);
            return;
        }
        String action = input.substring(PREFIX.length());
        switch (action) {
            case "view" -> sendSchedule(phone, doctor, today);
            case "ext" -> sendExtendPicker(phone);
            case "ext:30", "ext:60", "ext:120" -> extend(phone, doctor, Integer.parseInt(action.substring(4)));
            case "close:today" -> startClose(phone, doctor, today);
            case "close:tomorrow" -> startClose(phone, doctor, today.plusDays(1));
            case "open:tomorrow" -> reopen(phone, doctor, today.plusDays(1));
            case "days" -> sendDayPicker(phone, doctor, today);
            case "keep" -> text(phone, "👍 No problem - nothing was changed. Your schedule stays as it is.\n\nReply *menu* for more.");
            default -> {
                if (action.startsWith("day:")) {
                    toggleDay(phone, doctor, parseDate(action.substring(4), today));
                } else if (action.startsWith("cfm:")) {
                    LocalDate date = parseDate(action.substring(4), today);
                    if (date == null) sendMenu(phone, doctor); else close(phone, doctor, date);
                } else {
                    sendMenu(phone, doctor);
                }
            }
        }
    }

    // ---- screens ----------------------------------------------------------

    private void sendMenu(String phone, Doctor doctor) {
        whatsAppClient.sendInteractiveList(phone,
                "🗓️ *My slots* - " + doctor.getName() + "\n\nShape your schedule right from WhatsApp. What would you like to do?",
                "Choose",
                List.of(new WhatsAppClient.ListRow("dr:sl:view", "📅 My schedule", "Next 3 days at a glance"),
                        new WhatsAppClient.ListRow("dr:sl:ext", "➕ Extend today", "Add 30 min, 1 hour or 2 hours"),
                        new WhatsAppClient.ListRow("dr:sl:close:tomorrow", "🚫 Close tomorrow", "Take tomorrow off"),
                        new WhatsAppClient.ListRow("dr:sl:open:tomorrow", "✅ Reopen tomorrow", "Open tomorrow's slots again"),
                        new WhatsAppClient.ListRow("dr:sl:close:today", "⏹️ Close rest of today", "Stop new bookings for today"),
                        new WhatsAppClient.ListRow("dr:sl:days", "🗓️ Pick another day", "Close or reopen any day this fortnight")));
    }

    private void sendSchedule(String phone, Doctor doctor, LocalDate today) {
        StringBuilder sb = new StringBuilder("📅 *Your schedule*\n");
        for (DaySummary d : slotService.summarize(doctor.getId(), today, 3)) {
            sb.append("\n*").append(dayName(d.date(), today)).append("*\n").append(describe(d)).append("\n");
        }
        sb.append("\nReply *slots* to change it.");
        text(phone, sb.toString());
    }

    private void sendExtendPicker(String phone) {
        whatsAppClient.sendInteractiveList(phone,
                "➕ How much longer will you be available *today*? New slots are added after your last slot.",
                "Extend by",
                List.of(new WhatsAppClient.ListRow("dr:sl:ext:30", "30 minutes", "A few more patients"),
                        new WhatsAppClient.ListRow("dr:sl:ext:60", "1 hour", "Stay a bit longer"),
                        new WhatsAppClient.ListRow("dr:sl:ext:120", "2 hours", "A long extension")));
    }

    private void sendDayPicker(String phone, Doctor doctor, LocalDate today) {
        List<WhatsAppClient.ListRow> rows = new ArrayList<>();
        for (DaySummary d : slotService.summarize(doctor.getId(), today, PICKER_DAYS)) {
            String title = d.date().format(DAY_FMT) + (d.closed() ? " 🚫" : "");
            String desc = !d.hasSlots() ? "No slots - day off"
                    : d.closed() ? "Closed - tap to reopen"
                    : d.firstStart().format(TIME_FMT) + " - " + d.lastEnd().format(TIME_FMT) + " - tap to close";
            rows.add(new WhatsAppClient.ListRow("dr:sl:day:" + d.date(), title, desc));
        }
        whatsAppClient.sendInteractiveList(phone, "🗓️ Tap a day to close it (or reopen it if it's already closed).", "Pick a day", rows);
    }

    // ---- actions ----------------------------------------------------------

    private void extend(String phone, Doctor doctor, int minutes) {
        var result = slotService.extendToday(doctor.getId(), doctor.getTenantId(), minutes);
        if (result.slotsAdded() == 0) {
            text(phone, "😕 I couldn't add any slots - it's too close to midnight, or those times already exist.\n\nReply *slots* for more.");
            return;
        }
        text(phone, "✅ *Done!* Added " + result.slotsAdded() + " new slot" + (result.slotsAdded() == 1 ? "" : "s")
                + " - you're now available until *" + result.newEnd().format(TIME_FMT) + "* today.\n\n"
                + "Patients can book them straight away. Reply *slots* for more.");
    }

    private void startClose(String phone, Doctor doctor, LocalDate date) {
        DaySummary day = slotService.summarize(doctor.getId(), date, 1).get(0);
        if (!day.hasSlots()) {
            text(phone, "ℹ️ There are no slots on *" + dayName(date, clock.today()) + "* - it's already a day off.\n\nReply *slots* for more.");
            return;
        }
        if (day.closed()) {
            text(phone, "ℹ️ *" + dayName(date, clock.today()) + "* is already closed.\n\nReply *slots* for more.");
            return;
        }
        int affected = slotService.bookedPatientsAffected(doctor.getId(), date);
        if (affected == 0) {
            close(phone, doctor, date);
            return;
        }
        whatsAppClient.sendInteractiveButtons(phone,
                "⚠️ *" + affected + " patient" + (affected == 1 ? " is" : "s are") + " already booked* for "
                        + dayName(date, clock.today()) + ".\n\nIf you close it they'll be cancelled and told right away. Close anyway?",
                List.of(new WhatsAppClient.Button("dr:sl:cfm:" + date, "Yes, close & notify"),
                        new WhatsAppClient.Button("dr:sl:keep", "Keep it open")));
    }

    private void close(String phone, Doctor doctor, LocalDate date) {
        CloseResult r = slotService.closeDay(doctor.getId(), doctor.getName(), date);
        String day = dayName(date, clock.today());
        if (r.slotsClosed() == 0) {
            text(phone, "ℹ️ Nothing left to close on *" + day + "* - the slots have already started or are closed.\n\nReply *slots* for more.");
            return;
        }
        text(phone, "🚫 *" + day + " is now closed.*\n" + r.slotsClosed() + " slot" + (r.slotsClosed() == 1 ? "" : "s") + " closed"
                + (r.patientsCancelled() > 0 ? ", and " + r.patientsCancelled() + " booked patient"
                + (r.patientsCancelled() == 1 ? " was" : "s were") + " cancelled and informed 🙏" : ".")
                + "\n\nChanged your mind? Reply *slots* and reopen it. Enjoy the time off! 🌴");
    }

    private void reopen(String phone, Doctor doctor, LocalDate date) {
        int n = slotService.reopenDay(doctor.getId(), date);
        String day = dayName(date, clock.today());
        text(phone, n == 0
                ? "ℹ️ Nothing to reopen on *" + day + "* - it isn't closed.\n\nReply *slots* for more."
                : "✅ *" + day + " is open again!* " + n + " slot" + (n == 1 ? "" : "s") + " can be booked by patients.\n\nReply *slots* for more.");
    }

    private void toggleDay(String phone, Doctor doctor, LocalDate date) {
        if (date == null) {
            sendMenu(phone, doctor);
            return;
        }
        DaySummary day = slotService.summarize(doctor.getId(), date, 1).get(0);
        if (day.closed()) {
            reopen(phone, doctor, date);
        } else {
            startClose(phone, doctor, date);
        }
    }

    // ---- helpers ----------------------------------------------------------

    private String describe(DaySummary d) {
        if (!d.hasSlots()) return "😴 No slots - day off";
        String hours = d.firstStart().format(TIME_FMT) + " - " + d.lastEnd().format(TIME_FMT);
        if (d.closed()) return "🚫 Closed (" + hours + ")" + (d.bookedPatients() > 0 ? " - " + d.bookedPatients() + " still booked" : "");
        return "🕒 " + hours + "\n📋 " + d.openSlots() + " open slots - 👥 " + d.bookedPatients() + " booked";
    }

    private LocalDate parseDate(String raw, LocalDate today) {
        try {
            LocalDate date = LocalDate.parse(raw);
            return DoctorSlotService.withinWindow(date, today) ? date : null;
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String dayName(LocalDate date, LocalDate today) {
        String formatted = date.format(DAY_FMT);
        if (date.equals(today)) return "Today (" + formatted + ")";
        if (date.equals(today.plusDays(1))) return "Tomorrow (" + formatted + ")";
        return formatted;
    }

    private void text(String phone, String body) {
        whatsAppClient.sendText(phone, body);
    }
}
