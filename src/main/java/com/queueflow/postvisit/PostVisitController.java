package com.queueflow.postvisit;

import com.queueflow.patient.Patient;
import com.queueflow.patient.PatientRepository;
import com.queueflow.queueengine.QueueEntry;
import com.queueflow.queueengine.QueueEntryRepository;
import com.queueflow.whatsapp.WhatsAppClient;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Prescription/next-appointment delivery straight to the WhatsApp thread the patient
 * already booked through (PRD §6, Phase 3). There's no file upload or storage here -
 * documentUrl has to already be a publicly fetchable link (Meta's servers download it);
 * adding real upload/storage is future scope, not required to prove the feature out.
 *
 * This is a session-window send (sendText/sendDocument, not a template): it's reasonable
 * because a prescription typically goes out shortly after the visit, almost certainly
 * within 24h of the patient's last inbound message. If that assumption stops holding -
 * e.g. prescriptions get sent days later - this needs a Meta-approved template instead,
 * the same constraint as the T-30/T-20 reminders (see PRD §9).
 */
@RestController
@RequestMapping("/api/queue/entries")
@RequiredArgsConstructor
public class PostVisitController {

    private final QueueEntryRepository queueEntryRepository;
    private final PatientRepository patientRepository;
    private final WhatsAppClient whatsAppClient;

    public record PostVisitRequest(String documentUrl, String caption, String nextAppointmentNote) {}

    @PostMapping("/{queueEntryId}/post-visit")
    public ResponseEntity<Void> sendPostVisit(@PathVariable Long queueEntryId, @RequestBody PostVisitRequest request) {
        QueueEntry entry = queueEntryRepository.findById(queueEntryId)
                .orElseThrow(() -> new IllegalArgumentException("Queue entry not found: " + queueEntryId));
        Patient patient = patientRepository.findById(entry.getPatientId())
                .orElseThrow(() -> new IllegalStateException("Patient not found: " + entry.getPatientId()));

        if (request.documentUrl() != null && !request.documentUrl().isBlank()) {
            whatsAppClient.sendDocument(patient.getPhoneNumber(), request.documentUrl(),
                    request.caption() != null ? request.caption() : "Prescription", "prescription.pdf");
        }
        if (request.nextAppointmentNote() != null && !request.nextAppointmentNote().isBlank()) {
            whatsAppClient.sendText(patient.getPhoneNumber(), request.nextAppointmentNote());
        }
        return ResponseEntity.accepted().build();
    }
}
