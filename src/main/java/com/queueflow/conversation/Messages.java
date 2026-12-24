package com.queueflow.conversation;

import java.util.Map;

/**
 * Message catalog. Adding a language is adding one more entry per key to each map -
 * deliberately flat instead of a resource-bundle framework, since this handful of
 * languages doesn't justify that machinery. Tamil ("ta") was added in Phase 4 purely to
 * prove that claim: every key below just grew a third entry, nothing else in
 * ConversationEngine or the WhatsApp flow needed to change.
 */
public final class Messages {

    private Messages() {}

    private static final Map<String, Map<String, String>> CATALOG = Map.ofEntries(
            Map.entry("language_prompt", Map.of(
                    "en", "👋 Welcome! Please choose your language.",
                    "hi", "👋 स्वागत है! कृपया अपनी भाषा चुनें।",
                    "ta", "👋 வரவேற்கிறோம்! உங்கள் மொழியைத் தேர்ந்தெடுக்கவும்.")),
            Map.entry("ask_name", Map.of(
                    "en", "👤 What is the patient's full name?",
                    "hi", "👤 मरीज़ का पूरा नाम बताइए।",
                    "ta", "👤 நோயாளியின் முழுப் பெயர் என்ன?")),
            Map.entry("ask_age", Map.of(
                    "en", "🎂 What is the patient's age (in years)?",
                    "hi", "🎂 मरीज़ की उम्र (वर्षों में) बताइए।",
                    "ta", "🎂 நோயாளியின் வயது (ஆண்டுகளில்) என்ன?")),
            Map.entry("invalid_age", Map.of(
                    "en", "⚠️ Please enter a valid age as a number, e.g. 34.",
                    "hi", "⚠️ कृपया सही उम्र संख्या में लिखें, जैसे 34.",
                    "ta", "⚠️ தயவுசெய்து சரியான வயதை எண்ணாக உள்ளிடவும், எ.கா. 34.")),
            Map.entry("ask_sex", Map.of(
                    "en", "🧑 Please select the patient's sex.",
                    "hi", "🧑 कृपया मरीज़ का लिंग चुनें।",
                    "ta", "🧑 நோயாளியின் பாலினத்தைத் தேர்ந்தெடுக்கவும்.")),
            Map.entry("confirm_contact", Map.of(
                    "en", "📱 Should we use this WhatsApp number as the contact number?",
                    "hi", "📱 क्या हम इसी व्हाट्सएप नंबर को संपर्क नंबर के रूप में उपयोग करें?",
                    "ta", "📱 இந்த வாட்ஸ்அப் எண்ணையே தொடர்பு எண்ணாகப் பயன்படுத்தலாமா?")),
            Map.entry("ask_contact_number", Map.of(
                    "en", "📞 Please type the contact number to use (with country code).",
                    "hi", "📞 कृपया उपयोग करने के लिए संपर्क नंबर लिखें (देश कोड सहित)।",
                    "ta", "📞 பயன்படுத்த வேண்டிய தொடர்பு எண்ணை (நாட்டுக் குறியீடுடன்) தட்டச்சு செய்யவும்.")),
            Map.entry("invalid_contact_number", Map.of(
                    "en", "⚠️ That doesn't look like a valid number. Please try again, including the country code.",
                    "hi", "⚠️ यह सही नंबर नहीं लग रहा। कृपया देश कोड सहित फिर से लिखें।",
                    "ta", "⚠️ இது சரியான எண் போல் தெரியவில்லை. நாட்டுக் குறியீடுடன் மீண்டும் முயற்சிக்கவும்.")),
            Map.entry("welcome_back", Map.of(
                    "en", "👋 Welcome back, %s! Continue booking with these details?",
                    "hi", "👋 वापसी पर स्वागत है, %s! क्या इन्हीं जानकारियों से आगे बढ़ें?",
                    "ta", "👋 மீண்டும் வரவேற்கிறோம், %s! இதே விவரங்களுடன் தொடரலாமா?")),
            Map.entry("choose_doctor", Map.of(
                    "en", "🩺 Please choose a doctor.",
                    "hi", "🩺 कृपया एक डॉक्टर चुनें।",
                    "ta", "🩺 தயவுசெய்து ஒரு மருத்துவரைத் தேர்ந்தெடுக்கவும்.")),
            Map.entry("no_doctors_available", Map.of(
                    "en", "😔 No doctors are available right now. Please try again later.",
                    "hi", "😔 फिलहाल कोई डॉक्टर उपलब्ध नहीं है। कृपया बाद में पुनः प्रयास करें।",
                    "ta", "😔 தற்போது மருத்துவர்கள் யாரும் இல்லை. பின்னர் முயற்சிக்கவும்.")),
            Map.entry("choose_slot", Map.of(
                    "en", "🕒 Please choose a time slot.",
                    "hi", "🕒 कृपया एक समय चुनें।",
                    "ta", "🕒 தயவுசெய்து ஒரு நேரத்தைத் தேர்ந்தெடுக்கவும்.")),
            Map.entry("no_slots_available", Map.of(
                    "en", "😔 No slots are available for this doctor today. Please choose a different doctor.",
                    "hi", "😔 आज इस डॉक्टर के लिए कोई समय उपलब्ध नहीं है। कृपया दूसरे डॉक्टर को चुनें।",
                    "ta", "😔 இன்று இந்த மருத்துவருக்கு நேரம் எதுவும் இல்லை. வேறு மருத்துவரைத் தேர்ந்தெடுக்கவும்.")),
            Map.entry("booking_confirmed", Map.of(
                    "en", "✅ Booked! 🩺 Dr. %1$s, 📅 %2$s - 🕒 %3$s\n\n🎟️ Your token number is: *#%4$d* 🎉\n\n🔔 We'll remind you at 30 and 15 minutes before your turn. Reply \"cancel\" or \"reschedule\" anytime before your visit.",
                    "hi", "✅ बुक हो गया! 🩺 डॉ. %1$s, 📅 %2$s - 🕒 %3$s\n\n🎟️ आपका टोकन नंबर है: *#%4$d* 🎉\n\n🔔 हम आपको आपकी बारी से 30 और 15 मिनट पहले सूचित करेंगे। अपनी विज़िट से पहले कभी भी \"cancel\" या \"reschedule\" लिखकर भेजें।",
                    "ta", "✅ முன்பதிவு செய்யப்பட்டது! 🩺 டாக்டர். %1$s, 📅 %2$s - 🕒 %3$s\n\n🎟️ உங்கள் டோக்கன் எண்: *#%4$d* 🎉\n\n🔔 உங்கள் முறைக்கு 30 மற்றும் 15 நிமிடங்களுக்கு முன் நினைவூட்டுவோம். ரத்து செய்ய அல்லது மாற்ற \"cancel\" அல்லது \"reschedule\" என அனுப்பவும்.")),
            Map.entry("fallback_restart", Map.of(
                    "en", "🙏 Sorry, I didn't understand that. Let's start again - send any message to begin booking.",
                    "hi", "🙏 माफ़ कीजिए, मैं समझ नहीं पाया। फिर से शुरू करते हैं - बुकिंग शुरू करने के लिए कोई भी संदेश भेजें।",
                    "ta", "🙏 மன்னிக்கவும், புரியவில்லை. மீண்டும் தொடங்குவோம் - முன்பதிவு செய்ய ஏதேனும் செய்தி அனுப்பவும்.")),
            Map.entry("payment_required", Map.of(
                    "en", "💳 Consult fee: ₹%s. Pay via UPI: %s",
                    "hi", "💳 परामर्श शुल्क: ₹%s। UPI से भुगतान करें: %s",
                    "ta", "💳 ஆலோசனைக் கட்டணம்: ₹%s. UPI மூலம் செலுத்தவும்: %s")),
            Map.entry("cancel_confirmed", Map.of(
                    "en", "❌ Your booking has been cancelled. Send any message to book again.",
                    "hi", "❌ आपकी बुकिंग रद्द कर दी गई है। फिर से बुक करने के लिए कोई भी संदेश भेजें।",
                    "ta", "❌ உங்கள் முன்பதிவு ரத்து செய்யப்பட்டது. மீண்டும் முன்பதிவு செய்ய ஏதேனும் செய்தி அனுப்பவும்.")),
            Map.entry("already_booked", Map.of(
                    "en", "ℹ️ You already have an active booking, so you can't book another slot. Reply \"cancel\" or \"reschedule\" to change it.",
                    "hi", "ℹ️ आपकी एक बुकिंग पहले से सक्रिय है, इसलिए आप दूसरा स्लॉट बुक नहीं कर सकते। बदलने के लिए \"cancel\" या \"reschedule\" लिखें।",
                    "ta", "ℹ️ உங்களிடம் ஏற்கனவே செயலில் உள்ள முன்பதிவு உள்ளது, எனவே மற்றொரு நேரத்தை பதிவு செய்ய முடியாது. மாற்ற \"cancel\" அல்லது \"reschedule\" என அனுப்புங்கள்.")),
            Map.entry("slot_time_passed", Map.of(
                    "en", "⏰ That time has already passed. Please book a slot in a future time or on a future date.",
                    "hi", "⏰ वह समय बीत चुका है। कृपया आने वाले समय या भविष्य की तारीख का स्लॉट बुक करें।",
                    "ta", "⏰ அந்த நேரம் முடிந்துவிட்டது. எதிர்கால நேரம் அல்லது தேதியில் பதிவு செய்யுங்கள்.")),
            Map.entry("slot_reminder_30", Map.of(
                    "en", "🔔 Reminder: your appointment with Dr. %s is at %s (queue #%d) - about %d minutes from now.",
                    "hi", "🔔 अनुस्मारक: डॉ. %s के साथ आपकी अपॉइंटमेंट %s पर है (क्रम #%d) - लगभग %d मिनट में।",
                    "ta", "🔔 நினைவூட்டல்: டாக்டர். %s உடன் உங்கள் நேரம் %s (வரிசை #%d) - சுமார் %d நிமிடங்களில்.")),
            Map.entry("slot_token_soon", Map.of(
                    "en", "🚨 Your token is coming very soon! Dr. %s, %s (queue #%d) - about %d minutes left. Please reach the clinic now.",
                    "hi", "🚨 आपकी बारी बहुत जल्द आने वाली है! डॉ. %s, %s (क्रम #%d) - लगभग %d मिनट बाकी। कृपया अभी क्लिनिक पहुँचें।",
                    "ta", "🚨 உங்கள் முறை மிக விரைவில் வருகிறது! டாக்டர். %s, %s (வரிசை #%d) - சுமார் %d நிமிடங்கள். இப்போதே கிளினிக்கிற்கு வாருங்கள்.")),
            Map.entry("attend_ask", Map.of(
                    "en", "🏥 Did you attend your appointment with Dr. %s (%s)? Please reply Yes or No.",
                    "hi", "🏥 क्या आप डॉ. %s (%s) के साथ अपनी अपॉइंटमेंट में आए थे? कृपया हाँ या नहीं बताएं।",
                    "ta", "🏥 டாக்டர். %s (%s) உடன் உங்கள் நேரத்திற்கு வந்தீர்களா? ஆம் அல்லது இல்லை என பதிலளிக்கவும்.")),
            Map.entry("attend_yes_ack", Map.of(
                    "en", "✅ Thank you - your visit is recorded as attended. Get well soon! 💐",
                    "hi", "✅ धन्यवाद - आपकी विज़िट उपस्थित के रूप में दर्ज हो गई। जल्दी स्वस्थ हों! 💐",
                    "ta", "✅ நன்றி - உங்கள் வருகை பதிவு செய்யப்பட்டது. விரைவில் குணமடையுங்கள்! 💐")),
            Map.entry("attend_no_ack", Map.of(
                    "en", "📝 Noted - recorded as not attended. Send \"hi\" any time to book a new slot.",
                    "hi", "📝 ठीक है - अनुपस्थित के रूप में दर्ज किया गया। नया स्लॉट बुक करने के लिए \"hi\" भेजें।",
                    "ta", "📝 சரி - வரவில்லை என பதிவு செய்யப்பட்டது. புதிய நேரத்தை பதிவு செய்ய \"hi\" அனுப்புங்கள்.")),
            Map.entry("nothing_to_cancel", Map.of(
                    "en", "ℹ️ You don't have an active booking to cancel or reschedule right now.",
                    "hi", "ℹ️ फिलहाल आपकी कोई सक्रिय बुकिंग नहीं है जिसे रद्द या पुनर्निर्धारित किया जा सके।",
                    "ta", "ℹ️ தற்போது ரத்து செய்ய அல்லது மாற்ற உங்களிடம் செயலில் உள்ள முன்பதிவு இல்லை.")),
            Map.entry("reminder", Map.of(
                    "en", "⏳ You're #%s in Dr. %s's queue - about %s patient(s) and %s minutes left. We'll notify you again closer to your turn.",
                    "hi", "⏳ आप डॉ. %s की कतार में #%s हैं - लगभग %s मरीज़ और %s मिनट बाकी हैं। आपकी बारी नज़दीक आने पर हम फिर सूचित करेंगे।",
                    "ta", "⏳ நீங்கள் #%s - டாக்டர். %s வரிசையில் - முன்னால் %s நோயாளிகள், %s நிமிடங்கள் உள்ளன. உங்கள் முறை நெருங்கும்போது மீண்டும் தெரிவிப்போம்."))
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
