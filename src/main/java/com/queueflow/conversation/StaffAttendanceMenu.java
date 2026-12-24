package com.queueflow.conversation;

import com.queueflow.notification.AttendanceService;
import com.queueflow.notification.AttendanceService.Pending;
import com.queueflow.whatsapp.WhatsAppClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;

/**
 * Doctor/admin WhatsApp flow to record attendance for slots that have ended:
 * st:list -> pick a patient (st:pick:id) -> Attended / Missed (st:mark:y|n:id).
 * A doctor can only touch their own patients; an admin passes every doctor's id.
 */
@Component
@RequiredArgsConstructor
public class StaffAttendanceMenu {

    private static final int MAX_ROWS = 10; // WhatsApp list limit
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("h:mm a");

    private final AttendanceService attendanceService;
    private final WhatsAppClient whatsAppClient;

    public static boolean isAttendanceInput(String input) {
        return input.startsWith("st:");
    }

    public void handle(String phone, String input, Set<Long> allowedDoctorIds) {
        if (input.startsWith("st:pick:")) {
            Long id = parseId(input.substring("st:pick:".length()));
            Pending p = find(id, allowedDoctorIds);
            if (p == null) { whatsAppClient.sendText(phone, "That patient is no longer pending. Reply \"menu\"."); return; }
            whatsAppClient.sendInteractiveButtons(phone,
                    "#" + p.queueNumber() + " " + p.patientName() + " (" + p.slotStart().format(TIME_FMT)
                            + ") - did the patient attend?",
                    List.of(new WhatsAppClient.Button("st:mark:y:" + id, "Attended"),
                            new WhatsAppClient.Button("st:mark:n:" + id, "Missed")));
        } else if (input.startsWith("st:mark:")) {
            String[] parts = input.split(":");
            Long id = parts.length == 4 ? parseId(parts[3]) : null;
            Pending p = find(id, allowedDoctorIds);
            if (p == null || !attendanceService.record(id, "y".equals(parts[2]))) {
                whatsAppClient.sendText(phone, "Already updated or not found. Reply \"menu\".");
                return;
            }
            whatsAppClient.sendText(phone, "Recorded: #" + p.queueNumber() + " " + p.patientName() + " as "
                    + ("y".equals(parts[2]) ? "ATTENDED" : "MISSED") + ".\n\nReply \"attendance\" to mark more, or \"menu\".");
        } else {
            sendList(phone, allowedDoctorIds);
        }
    }

    private void sendList(String phone, Set<Long> allowedDoctorIds) {
        List<Pending> pending = attendanceService.pendingPastSlots(allowedDoctorIds);
        if (pending.isEmpty()) {
            whatsAppClient.sendText(phone, "No past-slot appointments are waiting to be marked. Reply \"menu\" for more.");
            return;
        }
        List<WhatsAppClient.ListRow> rows = pending.stream().limit(MAX_ROWS)
                .map(p -> new WhatsAppClient.ListRow("st:pick:" + p.entryId(),
                        trim("#" + p.queueNumber() + " " + p.patientName(), 24),
                        trim(p.slotStart().format(TIME_FMT) + " - Dr. " + p.doctorName(), 72)))
                .toList();
        String extra = pending.size() > MAX_ROWS ? " (showing first " + MAX_ROWS + " of " + pending.size() + ")" : "";
        whatsAppClient.sendInteractiveList(phone, "Past appointments to mark" + extra + ":", "Patients", rows);
    }

    private Pending find(Long id, Set<Long> allowedDoctorIds) {
        if (id == null) return null;
        return attendanceService.pendingPastSlots(allowedDoctorIds).stream()
                .filter(p -> p.entryId().equals(id)).findFirst().orElse(null);
    }

    private static Long parseId(String s) {
        try { return Long.valueOf(s); } catch (NumberFormatException e) { return null; }
    }

    private static String trim(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
