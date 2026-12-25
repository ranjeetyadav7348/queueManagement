package com.queueflow.conversation;

import com.queueflow.doctor.Doctor;
import com.queueflow.doctor.DoctorService;
import com.queueflow.patient.Patient;
import com.queueflow.patient.PatientService;
import com.queueflow.queueengine.QueueEntry;
import com.queueflow.queueengine.QueueService;
import com.queueflow.scheduling.Slot;
import com.queueflow.scheduling.SlotRepository;
import com.queueflow.whatsapp.InboundMessage;
import com.queueflow.whatsapp.WhatsAppClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

/**
 * Drives the §3 booking flow from the PRD as a per-phone-number state machine. Every
 * inbound message moves the session exactly one step forward (or re-prompts on invalid
 * input) - the session is never dropped on a bad reply.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ConversationEngine {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("h:mm a");

    private final ConversationSessionStore sessionStore;
    private final WhatsAppClient whatsAppClient;
    private final PatientService patientService;
    private final DoctorService doctorService;
    private final SlotRepository slotRepository;
    private final QueueService queueService;
    private final com.queueflow.tenant.TenantService tenantService;
    private final com.queueflow.config.ClinicClock clock;
    private final DoctorWhatsAppMenu doctorMenu;
    private final com.queueflow.notification.AttendanceService attendanceService;
    private final com.queueflow.notification.SlotReminderService slotReminderService;

    public void handleInbound(InboundMessage message) {
        String phone = message.fromPhoneNumber();
        if (message.effectiveInput().startsWith("pt:att:")) {
            handleAttendanceAnswer(phone, message.effectiveInput()); // "did you attend?" answer
            return;
        }
        if (doctorMenu.handle(message)) {
            return; // sender is a doctor: report menu, not the patient booking flow
        }
        ConversationSession session = sessionStore.find(phone).orElse(null);

        // The patient is telling us why they missed a visit - take that before anything else.
        if (session != null && session.getState() == ConversationState.NO_SHOW_REASON) {
            handleNoShowReason(session, message.effectiveInput());
            return;
        }
        // A past appointment nobody has confirmed yet: ask "did you visit?" before any new booking.
        if (askPendingAttendance(phone, session)) {
            return;
        }

        if (session == null) {
            session = new ConversationSession(phone);
            sendLanguagePrompt(phone);
            sessionStore.save(session);
            return;
        }

        String input = message.effectiveInput();

        switch (session.getState()) {
            case LANGUAGE_SELECT -> handleLanguageSelect(session, input);
            case RETURNING_PATIENT_CONFIRM -> handleReturningPatientConfirm(session, input);
            case COLLECT_NAME -> handleCollectName(session, input);
            case COLLECT_AGE -> handleCollectAge(session, input);
            case COLLECT_SEX -> handleCollectSex(session, input);
            case CONFIRM_CONTACT -> handleConfirmContact(session, input);
            case COLLECT_CONTACT_NUMBER -> handleCollectContactNumber(session, input);
            case CHOOSE_DOCTOR -> handleChooseDoctor(session, input);
            case CHOOSE_SLOT -> handleChooseSlot(session, input);
            case CONFIRMED -> handlePostConfirmation(session, input);
            case AWAIT_ATTENDANCE -> { // nothing pending any more (resolved elsewhere): start fresh
                sessionStore.clear(phone);
                handleInbound(message);
            }
            case NO_SHOW_REASON -> handleNoShowReason(session, input);
        }
    }

    // ---- "did you visit?" before anything else ------------------------------

    private static final java.util.Map<String, String> NO_SHOW_REASONS = java.util.Map.of(
            "reason:better", "Felt better",
            "reason:busy", "Too busy / work",
            "reason:wait", "Long wait / crowded",
            "reason:emergency", "Emergency / personal",
            "reason:transport", "Transport problem");

    /** @return true if the patient has a finished-but-unconfirmed appointment and we asked about it. */
    private boolean askPendingAttendance(String phone, ConversationSession existing) {
        Optional<Patient> patient = patientService.findByPhone(phone);
        if (patient.isEmpty()) {
            return false;
        }
        var pending = attendanceService.pendingForPatient(patient.get().getId());
        if (pending.isEmpty()) {
            return false;
        }
        ConversationSession session = existing != null ? existing : new ConversationSession(phone);
        session.setPatientId(patient.get().getId());
        session.setLanguage(languageOf(patient.get()));
        session.setPendingEntryId(pending.get(0).entryId());
        session.setState(ConversationState.AWAIT_ATTENDANCE);
        sessionStore.save(session);
        attendanceService.askAttendance(patient.get(), pending.get(0), true);
        return true;
    }

    /** Patient tapped Yes/No on a "did you visit?" question (from the scheduler or because they just messaged us). */
    private void handleAttendanceAnswer(String phone, String input) {
        ConversationSession session = sessionStore.find(phone).orElse(null);
        boolean askedBecauseTheyMessaged = session != null && session.getState() == ConversationState.AWAIT_ATTENDANCE;
        var answer = attendanceService.handlePatientReply(phone, input);
        if (answer.isEmpty()) {
            // Stale or already-answered button: don't leave them stuck, just carry on as if they'd said hi.
            sessionStore.clear(phone);
            handleInbound(new InboundMessage(phone, "hi", null));
            return;
        }
        Patient patient = answer.get().patient();
        String language = languageOf(patient);
        if (!answer.get().attended()) {
            ConversationSession reasonSession = session != null ? session : new ConversationSession(phone);
            reasonSession.setPatientId(patient.getId());
            reasonSession.setLanguage(language);
            reasonSession.setPendingEntryId(answer.get().entryId());
            reasonSession.setState(ConversationState.NO_SHOW_REASON);
            sessionStore.save(reasonSession);
            sendReasonList(phone, language);
            return;
        }
        whatsAppClient.sendText(phone, Messages.get("attend_yes_ack", language));
        if (askPendingAttendance(phone, session)) {
            return; // they have another past appointment to confirm first
        }
        if (askedBecauseTheyMessaged) {
            // They came to book: carry straight on, as a returning patient.
            sessionStore.clear(phone);
            ConversationSession fresh = new ConversationSession(phone);
            handleLanguageSelect(fresh, "lang:" + language);
        }
    }

    private void sendReasonList(String phone, String language) {
        whatsAppClient.sendInteractiveList(phone, Messages.get("attend_no_ack", language),
                Messages.get("reason_list_button", language),
                List.of(new WhatsAppClient.ListRow("reason:better", Messages.get("reason_better", language), null),
                        new WhatsAppClient.ListRow("reason:busy", Messages.get("reason_busy", language), null),
                        new WhatsAppClient.ListRow("reason:wait", Messages.get("reason_wait", language), null),
                        new WhatsAppClient.ListRow("reason:emergency", Messages.get("reason_emergency", language), null),
                        new WhatsAppClient.ListRow("reason:transport", Messages.get("reason_transport", language), null),
                        new WhatsAppClient.ListRow("reason:other", Messages.get("reason_other", language), null)));
    }

    private void handleNoShowReason(ConversationSession session, String input) {
        String phone = session.getPhoneNumber();
        if ("reason:other".equals(input)) {
            whatsAppClient.sendText(phone, Messages.get("reason_type_prompt", session.getLanguage()));
            return;
        }
        String reason = NO_SHOW_REASONS.getOrDefault(input, input == null ? "" : input.trim());
        if (reason.isBlank()) {
            sendReasonList(phone, session.getLanguage());
            return;
        }
        if (session.getPendingEntryId() != null) {
            attendanceService.saveNoShowReason(session.getPendingEntryId(), reason);
        }
        whatsAppClient.sendText(phone, Messages.get("attend_reason_thanks", session.getLanguage()));
        sessionStore.clear(phone);
        askPendingAttendance(phone, null); // another missed appointment waiting? ask about it next
    }

    private static String languageOf(Patient patient) {
        return patient.getPreferredLanguage() == null ? "en" : patient.getPreferredLanguage();
    }

    // ---- state handlers -------------------------------------------------

    private void handleLanguageSelect(ConversationSession session, String input) {
        String language = switch (input) {
            case "lang:hi" -> "hi";
            case "lang:ta" -> "ta";
            default -> "en";
        };
        session.setLanguage(language);

        Optional<Patient> existing = patientService.findByPhone(session.getPhoneNumber());
        if (existing.isPresent()) {
            Patient patient = existing.get();
            session.setPatientId(patient.getId());
            session.setDraftName(patient.getName());
            session.setDraftAge((int) patient.getAge());
            session.setDraftSex(patient.getSex());
            session.setState(ConversationState.RETURNING_PATIENT_CONFIRM);
            whatsAppClient.sendInteractiveButtons(session.getPhoneNumber(),
                    Messages.format("welcome_back", language, patient.getName()),
                    List.of(new WhatsAppClient.Button("returning:yes", yesLabel(language)),
                            new WhatsAppClient.Button("returning:no", noLabel(language))));
        } else {
            session.setState(ConversationState.COLLECT_NAME);
            whatsAppClient.sendText(session.getPhoneNumber(), Messages.get("ask_name", language));
        }
        sessionStore.save(session);
    }

    private void handleReturningPatientConfirm(ConversationSession session, String input) {
        if ("returning:yes".equals(input)) {
            promptChooseDoctor(session);
        } else {
            session.setPatientId(null);
            session.setDraftName(null);
            session.setDraftAge(null);
            session.setDraftSex(null);
            session.setState(ConversationState.COLLECT_NAME);
            whatsAppClient.sendText(session.getPhoneNumber(), Messages.get("ask_name", session.getLanguage()));
        }
        sessionStore.save(session);
    }

    private void handleCollectName(ConversationSession session, String input) {
        if (input.isBlank()) {
            whatsAppClient.sendText(session.getPhoneNumber(), Messages.get("ask_name", session.getLanguage()));
            return;
        }
        session.setDraftName(input);
        session.setState(ConversationState.COLLECT_AGE);
        whatsAppClient.sendText(session.getPhoneNumber(), Messages.get("ask_age", session.getLanguage()));
        sessionStore.save(session);
    }

    private void handleCollectAge(ConversationSession session, String input) {
        try {
            int age = Integer.parseInt(input.trim());
            if (age <= 0 || age >= 130) throw new NumberFormatException();
            session.setDraftAge(age);
            session.setState(ConversationState.COLLECT_SEX);
            whatsAppClient.sendInteractiveButtons(session.getPhoneNumber(), Messages.get("ask_sex", session.getLanguage()),
                    List.of(new WhatsAppClient.Button("sex:male", "Male"),
                            new WhatsAppClient.Button("sex:female", "Female"),
                            new WhatsAppClient.Button("sex:other", "Other")));
            sessionStore.save(session);
        } catch (NumberFormatException e) {
            whatsAppClient.sendText(session.getPhoneNumber(), Messages.get("invalid_age", session.getLanguage()));
        }
    }

    private void handleCollectSex(ConversationSession session, String input) {
        String sex = switch (input) {
            case "sex:male" -> "Male";
            case "sex:female" -> "Female";
            case "sex:other" -> "Other";
            default -> null;
        };
        if (sex == null) {
            whatsAppClient.sendText(session.getPhoneNumber(), Messages.get("ask_sex", session.getLanguage()));
            return;
        }
        session.setDraftSex(sex);
        session.setState(ConversationState.CONFIRM_CONTACT);
        whatsAppClient.sendInteractiveButtons(session.getPhoneNumber(), Messages.get("confirm_contact", session.getLanguage()),
                List.of(new WhatsAppClient.Button("contact:same", yesLabel(session.getLanguage())),
                        new WhatsAppClient.Button("contact:different", noLabel(session.getLanguage()))));
        sessionStore.save(session);
    }

    private void handleConfirmContact(ConversationSession session, String input) {
        if ("contact:different".equals(input)) {
            session.setState(ConversationState.COLLECT_CONTACT_NUMBER);
            whatsAppClient.sendText(session.getPhoneNumber(), Messages.get("ask_contact_number", session.getLanguage()));
        } else {
            session.setContactNumber(session.getPhoneNumber());
            finalizePatientAndPromptDoctor(session);
        }
        sessionStore.save(session);
    }

    private void handleCollectContactNumber(ConversationSession session, String input) {
        String digits = input.replaceAll("[^0-9+]", "");
        if (digits.length() < 8) {
            whatsAppClient.sendText(session.getPhoneNumber(), Messages.get("invalid_contact_number", session.getLanguage()));
            return;
        }
        session.setContactNumber(digits);
        finalizePatientAndPromptDoctor(session);
        sessionStore.save(session);
    }

    private void handleChooseDoctor(ConversationSession session, String input) {
        if (input.startsWith(DOCTOR_PAGE_PREFIX)) {
            int page = 0;
            try {
                page = Integer.parseInt(input.substring(DOCTOR_PAGE_PREFIX.length()));
            } catch (NumberFormatException ignored) {
                // fall back to the first page
            }
            promptChooseDoctor(session, page);
            return;
        }
        if (!input.startsWith("doctor:")) {
            promptChooseDoctor(session);
            return;
        }
        Long doctorId = Long.parseLong(input.substring("doctor:".length()));
        session.setChosenDoctorId(doctorId);
        session.setState(ConversationState.CHOOSE_SLOT);
        promptChooseSlot(session);
        sessionStore.save(session);
    }

    private void handleChooseSlot(ConversationSession session, String input) {
        if (input.startsWith("doctor:")) { // patient tapped another doctor from an earlier list
            handleChooseDoctor(session, input);
            return;
        }
        if (input.startsWith("slot:") && hasActiveBooking(session)) {
            session.setState(ConversationState.CONFIRMED);
            sessionStore.save(session);
            whatsAppClient.sendText(session.getPhoneNumber(), Messages.get("already_booked", session.getLanguage()));
            return;
        }
        if (!input.startsWith("slot:")) {
            promptChooseSlot(session);
            return;
        }
        Long slotId = Long.parseLong(input.substring("slot:".length()));

        // A list sent earlier may still be on screen after its slot's start time has passed.
        Slot requested = slotRepository.findById(slotId).orElse(null);
        if (requested == null || !startsInFuture(requested)) {
            whatsAppClient.sendText(session.getPhoneNumber(), Messages.get("slot_time_passed", session.getLanguage()));
            promptChooseSlot(session);
            sessionStore.save(session);
            return;
        }
        session.setChosenSlotId(slotId);

        QueueEntry entry = queueService.bookSlot(session.getChosenDoctorId(), session.getPatientId(), slotId);
        Doctor doctor = doctorService.getDoctor(session.getChosenDoctorId());
        Slot slot = slotRepository.findById(slotId).orElseThrow();

        session.setState(ConversationState.CONFIRMED);
        sessionStore.save(session);

        whatsAppClient.sendText(session.getPhoneNumber(), Messages.format("booking_confirmed", session.getLanguage(),
                doctor.getName(), slot.getStartTime().format(TIME_FMT), slot.getEndTime().format(TIME_FMT), entry.getQueueNumber()));

        if (entry.getPaymentStatus() == com.queueflow.queueengine.PaymentStatus.PENDING) {
            sendPaymentLink(session, entry);
        }
        // Booked with <= 30 min to go: tell them straight away rather than at the next scheduler tick.
        // Delayed a couple of seconds so it arrives after the booking confirmation, not before it.
        Long tenantId = com.queueflow.tenant.TenantContext.getTenantId();
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            com.queueflow.tenant.TenantContext.setTenantId(tenantId);
            try {
                slotReminderService.sendIfDue(entry);
            } finally {
                com.queueflow.tenant.TenantContext.clear();
            }
        }, java.util.concurrent.CompletableFuture.delayedExecutor(2, java.util.concurrent.TimeUnit.SECONDS));
    }

    private void sendPaymentLink(ConversationSession session, QueueEntry entry) {
        com.queueflow.tenant.Tenant tenant = tenantService.getTenant(entry.getTenantId());
        if (tenant.getUpiVpa() == null || tenant.getUpiVpa().isBlank()) {
            log.warn("Doctor {} has a consult fee configured but tenant {} has no UPI VPA set - skipping payment link",
                    entry.getDoctorId(), entry.getTenantId());
            return;
        }
        String link = com.queueflow.payment.UpiLinkGenerator.build(
                tenant.getUpiVpa(), tenant.getName(), entry.getConsultFeePaise(), "Consult fee #" + entry.getQueueNumber());
        String rupees = java.math.BigDecimal.valueOf(entry.getConsultFeePaise(), 2).toPlainString();
        whatsAppClient.sendText(session.getPhoneNumber(), Messages.format("payment_required", session.getLanguage(), rupees, link));
    }

    private void handlePostConfirmation(ConversationSession session, String input) {
        String normalized = input.trim().toLowerCase();
        if (normalized.contains("cancel")) {
            handleCancelRequest(session);
            return;
        }
        if (normalized.contains("reschedule")) {
            handleRescheduleRequest(session);
            return;
        }
        // Anything else after a confirmed booking restarts a fresh booking conversation.
        sessionStore.clear(session.getPhoneNumber());
        handleInbound(new InboundMessage(session.getPhoneNumber(), input, null));
    }

    private void handleCancelRequest(ConversationSession session) {
        List<QueueEntry> active = queueService.findActiveForPatient(session.getPatientId());
        if (active.isEmpty()) {
            whatsAppClient.sendText(session.getPhoneNumber(), Messages.get("nothing_to_cancel", session.getLanguage()));
            return;
        }
        active.forEach(entry -> queueService.cancel(entry.getId()));
        sessionStore.clear(session.getPhoneNumber());
        whatsAppClient.sendText(session.getPhoneNumber(), Messages.get("cancel_confirmed", session.getLanguage()));
    }

    private void handleRescheduleRequest(ConversationSession session) {
        List<QueueEntry> active = queueService.findActiveForPatient(session.getPatientId());
        if (active.isEmpty()) {
            whatsAppClient.sendText(session.getPhoneNumber(), Messages.get("nothing_to_cancel", session.getLanguage()));
            return;
        }
        QueueEntry current = active.get(0);
        queueService.cancel(current.getId());
        session.setChosenDoctorId(current.getDoctorId());
        session.setState(ConversationState.CHOOSE_SLOT);
        promptChooseSlot(session);
        sessionStore.save(session);
    }

    // ---- shared steps -----------------------------------------------------

    private void finalizePatientAndPromptDoctor(ConversationSession session) {
        Patient patient = patientService.upsert(
                session.getContactNumber(),
                session.getDraftName(),
                session.getDraftAge().shortValue(),
                session.getDraftSex(),
                session.getLanguage());
        session.setPatientId(patient.getId());
        promptChooseDoctor(session);
    }

    private void promptChooseDoctor(ConversationSession session) {
        promptChooseDoctor(session, 0);
    }

    private void promptChooseDoctor(ConversationSession session, int page) {
        if (hasActiveBooking(session)) {
            // Stay reachable for "cancel"/"reschedule" via the CONFIRMED state handler.
            session.setState(ConversationState.CONFIRMED);
            whatsAppClient.sendText(session.getPhoneNumber(), Messages.get("already_booked", session.getLanguage()));
            return;
        }
        session.setState(ConversationState.CHOOSE_DOCTOR);
        List<Doctor> doctors = doctorService.listActiveDoctors().stream()
                .sorted(java.util.Comparator.comparing(Doctor::getId)).toList();
        if (doctors.isEmpty()) {
            whatsAppClient.sendText(session.getPhoneNumber(), Messages.get("no_doctors_available", session.getLanguage()));
            return;
        }
        List<WhatsAppClient.ListRow> rows = doctorRows(doctors, page);
        whatsAppClient.sendInteractiveList(session.getPhoneNumber(), Messages.get("choose_doctor", session.getLanguage()),
                "View doctors", rows);
    }

    static final String DOCTOR_PAGE_PREFIX = "doctors:page:";
    /** WhatsApp lists hold at most 10 rows; with paging, 9 doctors + 1 navigation row. */
    static final int MAX_LIST_ROWS = 10;
    static final int DOCTORS_PER_PAGE = MAX_LIST_ROWS - 1;

    /**
     * Rows for one page of the doctor picker. Up to 10 doctors fit on a single list; beyond that
     * the list is split into pages of 9 with a navigation row, so no doctor is ever cut off.
     */
    static List<WhatsAppClient.ListRow> doctorRows(List<Doctor> doctors, int requestedPage) {
        if (doctors.size() <= MAX_LIST_ROWS) {
            return doctors.stream().map(ConversationEngine::doctorRow).toList();
        }
        int pages = (doctors.size() + DOCTORS_PER_PAGE - 1) / DOCTORS_PER_PAGE;
        int page = Math.max(0, Math.min(requestedPage, pages - 1));
        List<WhatsAppClient.ListRow> rows = new java.util.ArrayList<>(doctors.stream()
                .skip((long) page * DOCTORS_PER_PAGE).limit(DOCTORS_PER_PAGE)
                .map(ConversationEngine::doctorRow).toList());
        rows.add(page + 1 < pages
                ? new WhatsAppClient.ListRow(DOCTOR_PAGE_PREFIX + (page + 1), "➡️ More doctors", "Page " + (page + 2) + " of " + pages)
                : new WhatsAppClient.ListRow(DOCTOR_PAGE_PREFIX + 0, "⬅️ Back to first page", "Page 1 of " + pages));
        return rows;
    }

    private static WhatsAppClient.ListRow doctorRow(Doctor d) {
        String name = d.getName() == null ? "" : d.getName();
        return new WhatsAppClient.ListRow("doctor:" + d.getId(), name.length() > 24 ? name.substring(0, 24) : name, d.getDepartment());
    }

    private boolean startsInFuture(Slot slot) {
        return java.time.LocalDateTime.of(slot.getSlotDate(), slot.getStartTime()).isAfter(clock.now());
    }

    private boolean hasActiveBooking(ConversationSession session) {
        return session.getPatientId() != null && !queueService.findActiveForPatient(session.getPatientId()).isEmpty();
    }

    private void promptChooseSlot(ConversationSession session) {
        LocalDate today = clock.today();
        List<Slot> open = slotRepository.findByDoctorIdAndSlotDateOrderByStartTimeAsc(session.getChosenDoctorId(), today)
                .stream().filter(Slot::hasCapacity).toList();
        // Only slots that haven't started yet can be booked.
        List<Slot> slots = open.stream().filter(this::startsInFuture).toList();

        if (slots.isEmpty()) {
            String key = open.isEmpty() ? "no_slots_available" : "slot_time_passed";
            whatsAppClient.sendText(session.getPhoneNumber(), Messages.get(key, session.getLanguage()));
            session.setChosenDoctorId(null);
            promptChooseDoctor(session); // let the patient pick a different doctor
            return;
        }
        List<WhatsAppClient.ListRow> rows = slots.stream()
                .map(s -> new WhatsAppClient.ListRow("slot:" + s.getId(),
                        s.getStartTime().format(TIME_FMT) + " - " + s.getEndTime().format(TIME_FMT), null))
                .toList();
        whatsAppClient.sendInteractiveList(session.getPhoneNumber(), Messages.get("choose_slot", session.getLanguage()),
                "View slots", rows);
    }

    private void sendLanguagePrompt(String phoneNumber) {
        whatsAppClient.sendInteractiveButtons(phoneNumber, Messages.get("language_prompt", "en"),
                List.of(new WhatsAppClient.Button("lang:en", "English"),
                        new WhatsAppClient.Button("lang:hi", "हिंदी"),
                        new WhatsAppClient.Button("lang:ta", "தமிழ்")));
    }

    private String yesLabel(String language) {
        return switch (language) {
            case "hi" -> "हाँ";
            case "ta" -> "ஆம்";
            default -> "Yes";
        };
    }

    private String noLabel(String language) {
        return switch (language) {
            case "hi" -> "नहीं";
            case "ta" -> "இல்லை";
            default -> "No";
        };
    }
}
