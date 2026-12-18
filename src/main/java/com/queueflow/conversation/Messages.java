package com.queueflow.conversation;

import java.util.Map;

/**
 * Bilingual message catalog. Adding a third language is adding one more inner map per
 * key - deliberately flat instead of a resource-bundle framework, since two languages
 * don't justify the machinery yet (see PRD Phase 4).
 */
public final class Messages {

    private Messages() {}

    private static final Map<String, Map<String, String>> CATALOG = Map.ofEntries(
            Map.entry("language_prompt", Map.of(
                    "en", "Welcome! Please choose your language.",
                    "hi", "स्वागत है! कृपया अपनी भाषा चुनें।")),
            Map.entry("ask_name", Map.of(
                    "en", "What is the patient's full name?",
                    "hi", "मरीज़ का पूरा नाम बताइए।")),
            Map.entry("ask_age", Map.of(
                    "en", "What is the patient's age (in years)?",
                    "hi", "मरीज़ की उम्र (वर्षों में) बताइए।")),
            Map.entry("invalid_age", Map.of(
                    "en", "Please enter a valid age as a number, e.g. 34.",
                    "hi", "कृपया सही उम्र संख्या में लिखें, जैसे 34.")),
            Map.entry("ask_sex", Map.of(
                    "en", "Please select the patient's sex.",
                    "hi", "कृपया मरीज़ का लिंग चुनें।")),
            Map.entry("confirm_contact", Map.of(
                    "en", "Should we use this WhatsApp number as the contact number?",
                    "hi", "क्या हम इसी व्हाट्सएप नंबर को संपर्क नंबर के रूप में उपयोग करें?")),
            Map.entry("ask_contact_number", Map.of(
                    "en", "Please type the contact number to use (with country code).",
                    "hi", "कृपया उपयोग करने के लिए संपर्क नंबर लिखें (देश कोड सहित)।")),
            Map.entry("invalid_contact_number", Map.of(
                    "en", "That doesn't look like a valid number. Please try again, including the country code.",
                    "hi", "यह सही नंबर नहीं लग रहा। कृपया देश कोड सहित फिर से लिखें।")),
            Map.entry("welcome_back", Map.of(
                    "en", "Welcome back, %s! Continue booking with these details?",
                    "hi", "वापसी पर स्वागत है, %s! क्या इन्हीं जानकारियों से आगे बढ़ें?")),
            Map.entry("choose_doctor", Map.of(
                    "en", "Please choose a doctor.",
                    "hi", "कृपया एक डॉक्टर चुनें।")),
            Map.entry("no_doctors_available", Map.of(
                    "en", "No doctors are available right now. Please try again later.",
                    "hi", "फिलहाल कोई डॉक्टर उपलब्ध नहीं है। कृपया बाद में पुनः प्रयास करें।")),
            Map.entry("choose_slot", Map.of(
                    "en", "Please choose a time slot.",
                    "hi", "कृपया एक समय चुनें।")),
            Map.entry("no_slots_available", Map.of(
                    "en", "No slots are available for this doctor today. Please try again tomorrow.",
                    "hi", "आज इस डॉक्टर के लिए कोई समय उपलब्ध नहीं है। कृपया कल पुनः प्रयास करें।")),
            Map.entry("booking_confirmed", Map.of(
                    "en", "Booked! Dr. %s, %s - %s. Your queue number is #%d. We'll remind you at 30 and 20 minutes before your turn. Reply \"cancel\" or \"reschedule\" anytime before your visit.",
                    "hi", "बुक हो गया! डॉ. %s, %s - %s। आपका क्रम संख्या #%d है। हम आपको आपकी बारी से 30 और 20 मिनट पहले सूचित करेंगे। अपनी विज़िट से पहले कभी भी \"cancel\" या \"reschedule\" लिखकर भेजें।")),
            Map.entry("fallback_restart", Map.of(
                    "en", "Sorry, I didn't understand that. Let's start again - send any message to begin booking.",
                    "hi", "माफ़ कीजिए, मैं समझ नहीं पाया। फिर से शुरू करते हैं - बुकिंग शुरू करने के लिए कोई भी संदेश भेजें।")),
            Map.entry("payment_required", Map.of(
                    "en", "Consult fee: ₹%s. Pay via UPI: %s",
                    "hi", "परामर्श शुल्क: ₹%s। UPI से भुगतान करें: %s")),
            Map.entry("cancel_confirmed", Map.of(
                    "en", "Your booking has been cancelled. Send any message to book again.",
                    "hi", "आपकी बुकिंग रद्द कर दी गई है। फिर से बुक करने के लिए कोई भी संदेश भेजें।")),
            Map.entry("nothing_to_cancel", Map.of(
                    "en", "You don't have an active booking to cancel or reschedule right now.",
                    "hi", "फिलहाल आपकी कोई सक्रिय बुकिंग नहीं है जिसे रद्द या पुनर्निर्धारित किया जा सके।")),
            Map.entry("reminder", Map.of(
                    "en", "You're #%s in Dr. %s's queue - about %s patient(s) and %s minutes left. We'll notify you again closer to your turn.",
                    "hi", "आप डॉ. %s की कतार में #%s हैं - लगभग %s मरीज़ और %s मिनट बाकी हैं। आपकी बारी नज़दीक आने पर हम फिर सूचित करेंगे।"))
    );

    public static String get(String key, String language) {
        Map<String, String> byLanguage = CATALOG.get(key);
        if (byLanguage == null) {
            throw new IllegalArgumentException("Unknown message key: " + key);
        }
        return byLanguage.getOrDefault(language, byLanguage.get("en"));
    }

    public static String format(String key, String language, Object... args) {
        return String.format(get(key, language), args);
    }
}
