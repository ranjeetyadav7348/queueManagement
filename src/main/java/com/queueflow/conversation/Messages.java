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
                    "en", "👋 *Welcome to our clinic!*\nस्वागत है! | வரவேற்கிறோம்!\n\n🌐 Please choose your language 👇",
                    "hi", "👋 *हमारे क्लिनिक में आपका स्वागत है!*\n\n🌐 कृपया अपनी भाषा चुनें 👇",
                    "ta", "👋 *எங்கள் கிளினிக்கிற்கு வரவேற்கிறோம்!*\n\n🌐 உங்கள் மொழியைத் தேர்ந்தெடுக்கவும் 👇")),
            Map.entry("ask_name", Map.of(
                    "en", "😊 Let's get you booked in just a minute!\n\n👤 Who is the appointment for? Please type the patient's *full name*.",
                    "hi", "😊 चलिए, बस एक मिनट में आपकी बुकिंग हो जाएगी!\n\n👤 अपॉइंटमेंट किसके लिए है? कृपया मरीज़ का *पूरा नाम* लिखें।",
                    "ta", "😊 ஒரே நிமிடத்தில் உங்கள் முன்பதிவை முடித்துவிடலாம்!\n\n👤 யாருக்காக முன்பதிவு? நோயாளியின் *முழுப் பெயரை* தட்டச்சு செய்யவும்.")),
            Map.entry("ask_age", Map.of(
                    "en", "🎂 Thank you! And how old is the patient? Please type the age in years, e.g. *34*.",
                    "hi", "🎂 धन्यवाद! अब मरीज़ की उम्र बताइए (साल में), जैसे *34*।",
                    "ta", "🎂 நன்றி! நோயாளியின் வயது என்ன? ஆண்டுகளில் தட்டச்சு செய்யவும், எ.கா. *34*.")),
            Map.entry("invalid_age", Map.of(
                    "en", "🙈 Oops, that doesn't look like an age. Please type it as a number, e.g. *34*.",
                    "hi", "🙈 अरे, यह उम्र जैसी नहीं लग रही। कृपया संख्या में लिखें, जैसे *34*।",
                    "ta", "🙈 அச்சச்சோ, இது வயது போல் தெரியவில்லை. தயவுசெய்து எண்ணாக உள்ளிடவும், எ.கா. *34*.")),
            Map.entry("ask_sex", Map.of(
                    "en", "🧑 Almost there! Please select the patient's gender 👇",
                    "hi", "🧑 बस थोड़ा सा और! कृपया मरीज़ का लिंग चुनें 👇",
                    "ta", "🧑 கிட்டத்தட்ட முடிந்துவிட்டது! நோயாளியின் பாலினத்தைத் தேர்ந்தெடுக்கவும் 👇")),
            Map.entry("confirm_contact", Map.of(
                    "en", "📱 Should we use this WhatsApp number for your appointment updates and reminders?",
                    "hi", "📱 क्या हम अपॉइंटमेंट की जानकारी और रिमाइंडर के लिए इसी व्हाट्सएप नंबर का उपयोग करें?",
                    "ta", "📱 உங்கள் முன்பதிவு தகவல்கள் மற்றும் நினைவூட்டல்களுக்கு இந்த வாட்ஸ்அப் எண்ணையே பயன்படுத்தலாமா?")),
            Map.entry("ask_contact_number", Map.of(
                    "en", "📞 No problem! Please type the number we should use, with country code, e.g. *+919876543210*.",
                    "hi", "📞 कोई बात नहीं! कृपया वह नंबर लिखें जिस पर हम संपर्क करें (देश कोड सहित), जैसे *+919876543210*।",
                    "ta", "📞 பரவாயில்லை! நாங்கள் தொடர்புகொள்ள வேண்டிய எண்ணை நாட்டுக் குறியீட்டுடன் தட்டச்சு செய்யவும், எ.கா. *+919876543210*.")),
            Map.entry("invalid_contact_number", Map.of(
                    "en", "🤔 Hmm, that number doesn't look right. Please try again with the country code, e.g. *+919876543210*.",
                    "hi", "🤔 हम्म, यह नंबर सही नहीं लग रहा। कृपया देश कोड के साथ दोबारा लिखें, जैसे *+919876543210*।",
                    "ta", "🤔 ம்ம், இந்த எண் சரியாகத் தெரியவில்லை. நாட்டுக் குறியீட்டுடன் மீண்டும் முயற்சிக்கவும், எ.கா. *+919876543210*.")),
            Map.entry("welcome_back", Map.of(
                    "en", "👋 Welcome back, *%s*! 😊 So nice to see you again.\n\nShall we book with the same details?",
                    "hi", "👋 फिर से स्वागत है, *%s*! 😊 आपको दोबारा देखकर अच्छा लगा।\n\nक्या इन्हीं जानकारियों से बुकिंग कर दें?",
                    "ta", "👋 மீண்டும் வரவேற்கிறோம், *%s*! 😊 உங்களை மீண்டும் பார்ப்பதில் மகிழ்ச்சி.\n\nஇதே விவரங்களுடன் முன்பதிவு செய்யலாமா?")),
            Map.entry("choose_doctor", Map.of(
                    "en", "🩺 Which doctor would you like to see today? Pick one from the list 👇",
                    "hi", "🩺 आज आप किस डॉक्टर से मिलना चाहेंगे? सूची में से चुनें 👇",
                    "ta", "🩺 இன்று எந்த மருத்துவரைப் பார்க்க விரும்புகிறீர்கள்? பட்டியலிலிருந்து தேர்ந்தெடுக்கவும் 👇")),
            Map.entry("no_doctors_available", Map.of(
                    "en", "😔 Sorry, no doctors are available right now. Please try again a little later — we'll be happy to help! 🙏",
                    "hi", "😔 माफ़ कीजिए, अभी कोई डॉक्टर उपलब्ध नहीं है। कृपया थोड़ी देर बाद फिर कोशिश करें — हमें आपकी मदद करके ख़ुशी होगी! 🙏",
                    "ta", "😔 மன்னிக்கவும், இப்போது மருத்துவர்கள் யாரும் இல்லை. சிறிது நேரம் கழித்து மீண்டும் முயற்சிக்கவும் — உதவ காத்திருக்கிறோம்! 🙏")),
            Map.entry("choose_slot", Map.of(
                    "en", "🕒 Choose a time that suits you today 👇",
                    "hi", "🕒 आज के लिए अपनी सुविधा का समय चुनें 👇",
                    "ta", "🕒 இன்று உங்களுக்குப் பொருத்தமான நேரத்தைத் தேர்ந்தெடுக்கவும் 👇")),
            Map.entry("no_slots_available", Map.of(
                    "en", "😔 Sorry, there are no slots left with this doctor today. Please choose another doctor and we'll find you a time! 🙏",
                    "hi", "😔 माफ़ कीजिए, आज इस डॉक्टर के पास कोई समय खाली नहीं है। कृपया दूसरे डॉक्टर को चुनें, हम आपके लिए समय ढूँढ लेंगे! 🙏",
                    "ta", "😔 மன்னிக்கவும், இன்று இந்த மருத்துவருக்கு நேரம் எதுவும் இல்லை. வேறு மருத்துவரைத் தேர்ந்தெடுக்கவும், நேரம் ஒதுக்கித் தருகிறோம்! 🙏")),
            Map.entry("booking_confirmed", Map.of(
                    "en", "🎉 *You're all set!* Your appointment is confirmed.\n\n🩺 Doctor: %1$s\n🕒 Time today: %2$s - %3$s\n\n🎟️ Your token number: *#%4$d*\n\n🔔 No need to keep checking — we'll remind you 30 and 15 minutes before your turn.\n\n🔄 Plans changed? Just reply *cancel* or *reschedule* anytime before your visit.\n\nWishing you good health! 💚",
                    "hi", "🎉 *आपकी बुकिंग पक्की हो गई!*\n\n🩺 डॉक्टर: %1$s\n🕒 आज का समय: %2$s - %3$s\n\n🎟️ आपका टोकन नंबर: *#%4$d*\n\n🔔 बार-बार देखने की ज़रूरत नहीं — आपकी बारी से 30 और 15 मिनट पहले हम आपको याद दिला देंगे।\n\n🔄 प्लान बदल गया? विज़िट से पहले कभी भी *cancel* या *reschedule* लिखकर भेजें।\n\nआपके अच्छे स्वास्थ्य की कामना! 💚",
                    "ta", "🎉 *உங்கள் முன்பதிவு உறுதியாகிவிட்டது!*\n\n🩺 மருத்துவர்: %1$s\n🕒 இன்றைய நேரம்: %2$s - %3$s\n\n🎟️ உங்கள் டோக்கன் எண்: *#%4$d*\n\n🔔 அடிக்கடி பார்க்க வேண்டாம் — உங்கள் முறைக்கு 30 மற்றும் 15 நிமிடங்களுக்கு முன் நினைவூட்டுவோம்.\n\n🔄 திட்டம் மாறியதா? வருகைக்கு முன் எப்போது வேண்டுமானாலும் *cancel* அல்லது *reschedule* என அனுப்பவும்.\n\nநலமுடன் இருக்க வாழ்த்துகள்! 💚")),
            Map.entry("fallback_restart", Map.of(
                    "en", "🙏 Sorry, I couldn't understand that. Let's start fresh — just send any message (like *hi*) to begin booking.",
                    "hi", "🙏 माफ़ कीजिए, मैं समझ नहीं पाया। चलिए फिर से शुरू करते हैं — बुकिंग शुरू करने के लिए कोई भी संदेश (जैसे *hi*) भेजें।",
                    "ta", "🙏 மன்னிக்கவும், எனக்குப் புரியவில்லை. மீண்டும் தொடங்குவோம் — முன்பதிவைத் தொடங்க ஏதேனும் செய்தி (எ.கா. *hi*) அனுப்பவும்.")),
            Map.entry("payment_required", Map.of(
                    "en", "💳 *Consultation fee: ₹%s*\n\nPay quickly and securely via UPI 👉 %s\n\n🙏 Thank you!",
                    "hi", "💳 *परामर्श शुल्क: ₹%s*\n\nUPI से आसानी से और सुरक्षित भुगतान करें 👉 %s\n\n🙏 धन्यवाद!",
                    "ta", "💳 *ஆலோசனைக் கட்டணம்: ₹%s*\n\nUPI மூலம் எளிதாகவும் பாதுகாப்பாகவும் செலுத்துங்கள் 👉 %s\n\n🙏 நன்றி!")),
            Map.entry("cancel_confirmed", Map.of(
                    "en", "✅ Done! Your booking has been cancelled.\n\n😊 Whenever you're ready, just send *hi* to book again. Take care! 💚",
                    "hi", "✅ हो गया! आपकी बुकिंग रद्द कर दी गई है।\n\n😊 जब भी ज़रूरत हो, फिर से बुक करने के लिए *hi* भेजें। अपना ख़याल रखिए! 💚",
                    "ta", "✅ முடிந்தது! உங்கள் முன்பதிவு ரத்து செய்யப்பட்டது.\n\n😊 எப்போது வேண்டுமானாலும் மீண்டும் முன்பதிவு செய்ய *hi* அனுப்பவும். உடல்நலத்தைப் பார்த்துக்கொள்ளுங்கள்! 💚")),
            Map.entry("already_booked", Map.of(
                    "en", "ℹ️ You already have an active booking with us 😊 — one at a time, please!\n\nTo make a change, just reply *cancel* or *reschedule*.",
                    "hi", "ℹ️ आपकी एक बुकिंग पहले से सक्रिय है 😊 — एक बार में एक ही बुकिंग हो सकती है!\n\nबदलाव के लिए बस *cancel* या *reschedule* लिखें।",
                    "ta", "ℹ️ உங்களிடம் ஏற்கனவே ஒரு முன்பதிவு உள்ளது 😊 — ஒரு நேரத்தில் ஒன்று மட்டுமே!\n\nமாற்ற *cancel* அல்லது *reschedule* என அனுப்பவும்.")),
            Map.entry("slot_time_passed", Map.of(
                    "en", "⏰ Oops, that time has just passed. Please pick a slot that's still ahead 👇",
                    "hi", "⏰ अरे, वह समय निकल चुका है। कृपया आगे का कोई समय चुनें 👇",
                    "ta", "⏰ அச்சச்சோ, அந்த நேரம் கடந்துவிட்டது. இன்னும் வரவிருக்கும் நேரத்தைத் தேர்ந்தெடுக்கவும் 👇")),
            Map.entry("slot_reminder_30", Map.of(
                    "en", "🔔 *Friendly reminder!*\n\nYour appointment with %1$s is at 🕒 %2$s, about ⏳ %4$d minutes from now.\n\n🎟️ Your token number: *#%3$d*\n\nSee you soon! 😊",
                    "hi", "🔔 *एक छोटा सा रिमाइंडर!*\n\n%1$s के साथ आपकी अपॉइंटमेंट 🕒 %2$s पर है, लगभग ⏳ %4$d मिनट में।\n\n🎟️ आपका टोकन नंबर: *#%3$d*\n\nजल्द मिलते हैं! 😊",
                    "ta", "🔔 *ஒரு சிறிய நினைவூட்டல்!*\n\n%1$s உடன் உங்கள் நேரம் 🕒 %2$s, சுமார் ⏳ %4$d நிமிடங்களில்.\n\n🎟️ உங்கள் டோக்கன் எண்: *#%3$d*\n\nவிரைவில் சந்திப்போம்! 😊")),
            Map.entry("slot_token_soon", Map.of(
                    "en", "🚨 *Almost your turn!*\n\n🎟️ Token number: *#%3$d* 🎯\n🩺 %1$s · 🕒 %2$s\n⏳ Only about %4$d minutes left!\n\n🏃 Please head to the clinic now so you don't miss your turn. 🙏",
                    "hi", "🚨 *आपकी बारी आने ही वाली है!*\n\n🎟️ टोकन नंबर: *#%3$d* 🎯\n🩺 %1$s · 🕒 %2$s\n⏳ बस लगभग %4$d मिनट बाकी!\n\n🏃 कृपया अभी क्लिनिक पहुँचें ताकि आपकी बारी न छूटे। 🙏",
                    "ta", "🚨 *உங்கள் முறை வரப்போகிறது!*\n\n🎟️ டோக்கன் எண்: *#%3$d* 🎯\n🩺 %1$s · 🕒 %2$s\n⏳ இன்னும் சுமார் %4$d நிமிடங்கள் மட்டுமே!\n\n🏃 உங்கள் முறை தவறாமல் இருக்க இப்போதே கிளினிக்கிற்கு வாருங்கள். 🙏")),
            Map.entry("attend_ask", Map.of(
                    "en", "🏥 We hope your visit with %1$s (🕒 %2$s) went well! 😊\n\nQuick question: were you able to attend? Please tap *Yes* or *No*.",
                    "hi", "🏥 उम्मीद है %1$s (🕒 %2$s) के साथ आपकी विज़िट अच्छी रही! 😊\n\nएक छोटा सा सवाल: क्या आप अपॉइंटमेंट में आ पाए? कृपया *हाँ* या *नहीं* चुनें।",
                    "ta", "🏥 %1$s (🕒 %2$s) உடனான உங்கள் வருகை நன்றாக அமைந்திருக்கும் என நம்புகிறோம்! 😊\n\nசிறு கேள்வி: நீங்கள் வர முடிந்ததா? *ஆம்* அல்லது *இல்லை* என்பதைத் தேர்ந்தெடுக்கவும்.")),
            Map.entry("attend_ask_first", Map.of(
                    "en", "👋 *Welcome back!* Before we continue, one quick question.\n\n🏥 Did you visit %1$s for your 🕒 %2$s appointment?\n\nPlease tap *Yes* or *No*.",
                    "hi", "👋 *फिर से स्वागत है!* आगे बढ़ने से पहले एक छोटा सा सवाल।\n\n🏥 क्या आप %1$s के पास अपनी 🕒 %2$s की अपॉइंटमेंट पर गए थे?\n\nकृपया *हाँ* या *नहीं* चुनें।",
                    "ta", "👋 *மீண்டும் வரவேற்கிறோம்!* தொடர்வதற்கு முன் ஒரு சிறு கேள்வி.\n\n🏥 🕒 %2$s மணிக்கான %1$s உடனான உங்கள் முன்பதிவுக்கு நீங்கள் சென்றீர்களா?\n\nதயவுசெய்து *ஆம்* அல்லது *இல்லை* என்பதைத் தேர்ந்தெடுக்கவும்.")),
            Map.entry("attend_yes_ack", Map.of(
                    "en", "🙏 Thank you for letting us know! Your visit has been recorded.\n\n💐 Wishing you a speedy recovery. Get well soon!",
                    "hi", "🙏 बताने के लिए धन्यवाद! आपकी विज़िट दर्ज कर ली गई है।\n\n💐 आप जल्दी स्वस्थ हों, यही कामना है!",
                    "ta", "🙏 தெரிவித்ததற்கு நன்றி! உங்கள் வருகை பதிவு செய்யப்பட்டது.\n\n💐 விரைவில் குணமடைய வாழ்த்துகள்!")),
            Map.entry("attend_no_ack", Map.of(
                    "en", "😔 *We're sorry we couldn't see you.* We hope you're doing okay.\n\n📝 Could you tell us what happened? Pick a reason below, or just type your own. It helps us serve you better. 💚",
                    "hi", "😔 *हमें खेद है कि आप नहीं आ पाए।* उम्मीद है आप ठीक हैं।\n\n📝 क्या आप बता सकते हैं कि क्या हुआ? नीचे से कारण चुनें या अपना कारण खुद लिख दें। इससे हम बेहतर सेवा दे पाएँगे। 💚",
                    "ta", "😔 *உங்களைச் சந்திக்க முடியாமல் போனதற்கு வருந்துகிறோம்.* நீங்கள் நலமாக இருப்பீர்கள் என நம்புகிறோம்.\n\n📝 என்ன நடந்தது என்று சொல்ல முடியுமா? கீழே ஒரு காரணத்தைத் தேர்ந்தெடுக்கவும் அல்லது உங்கள் காரணத்தை தட்டச்சு செய்யவும். இது உங்களுக்கு நன்றாகச் சேவை செய்ய உதவும். 💚")),
            Map.entry("attend_reason_thanks", Map.of(
                    "en", "🙏 Thank you for telling us. We really appreciate it!\n\n😊 Whenever you're ready, send *hi* to book a new appointment. Take care! 💚",
                    "hi", "🙏 बताने के लिए धन्यवाद! हम इसकी क़द्र करते हैं।\n\n😊 जब भी सुविधा हो, नई अपॉइंटमेंट बुक करने के लिए *hi* भेजें। अपना ख़याल रखिए! 💚",
                    "ta", "🙏 தெரிவித்ததற்கு நன்றி! இதை நாங்கள் மதிக்கிறோம்.\n\n😊 வசதிப்படும்போது புதிய முன்பதிவுக்கு *hi* அனுப்பவும். உடல்நலத்தைப் பார்த்துக்கொள்ளுங்கள்! 💚")),
            Map.entry("reason_type_prompt", Map.of(
                    "en", "✍️ No problem, please type your reason in a message.",
                    "hi", "✍️ कोई बात नहीं, कृपया अपना कारण एक संदेश में लिखें।",
                    "ta", "✍️ பரவாயில்லை, உங்கள் காரணத்தை ஒரு செய்தியாக தட்டச்சு செய்யவும்.")),
            Map.entry("reason_list_button", Map.of(
                    "en", "Choose a reason",
                    "hi", "कारण चुनें",
                    "ta", "காரணம் தேர்வு")),
            Map.entry("reason_better", Map.of(
                    "en", "Felt better",
                    "hi", "बेहतर महसूस हुआ",
                    "ta", "நலமாக உணர்ந்தேன்")),
            Map.entry("reason_busy", Map.of(
                    "en", "Too busy / work",
                    "hi", "काम / व्यस्तता",
                    "ta", "வேலை / பிஸி")),
            Map.entry("reason_wait", Map.of(
                    "en", "Long wait / crowded",
                    "hi", "लंबा इंतज़ार / भीड़",
                    "ta", "நீண்ட காத்திருப்பு")),
            Map.entry("reason_emergency", Map.of(
                    "en", "Emergency / personal",
                    "hi", "इमरजेंसी / निजी कारण",
                    "ta", "அவசரம் / தனிப்பட்ட")),
            Map.entry("reason_transport", Map.of(
                    "en", "Transport problem",
                    "hi", "आने-जाने की दिक्कत",
                    "ta", "போக்குவரத்து சிக்கல்")),
            Map.entry("reason_other", Map.of(
                    "en", "Something else",
                    "hi", "कुछ और (लिखें)",
                    "ta", "வேறு காரணம்")),
            Map.entry("nothing_to_cancel", Map.of(
                    "en", "🤔 You don't have an active booking right now.\n\n😊 Send *hi* to book a new appointment.",
                    "hi", "🤔 अभी आपकी कोई सक्रिय बुकिंग नहीं है।\n\n😊 नई अपॉइंटमेंट बुक करने के लिए *hi* भेजें।",
                    "ta", "🤔 தற்போது உங்களிடம் செயலில் உள்ள முன்பதிவு எதுவும் இல்லை.\n\n😊 புதிய முன்பதிவுக்கு *hi* அனுப்பவும்.")),
            Map.entry("slot_closed_by_doctor", Map.of(
                    "en", "😔 *Sorry, we had to cancel your appointment.*\n\n🩺 %1$s has closed the schedule for %3$s, so your 🕒 %2$s slot is no longer available.\n\n🙏 We're really sorry for the inconvenience. Send *hi* to book another time or doctor.",
                    "hi", "😔 *माफ़ कीजिए, आपकी अपॉइंटमेंट रद्द करनी पड़ी।*\n\n🩺 %1$s ने %3$s के लिए अपना शेड्यूल बंद कर दिया है, इसलिए आपका 🕒 %2$s का समय उपलब्ध नहीं है।\n\n🙏 असुविधा के लिए हमें खेद है। दूसरा समय या डॉक्टर चुनने के लिए *hi* भेजें।",
                    "ta", "😔 *மன்னிக்கவும், உங்கள் முன்பதிவை ரத்து செய்ய வேண்டியதாயிற்று.*\n\n🩺 %1$s %3$s அன்று தங்கள் அட்டவணையை மூடிவிட்டார், எனவே உங்கள் 🕒 %2$s நேரம் கிடைக்கவில்லை.\n\n🙏 சிரமத்திற்கு வருந்துகிறோம். வேறு நேரம் அல்லது மருத்துவரைத் தேர்ந்தெடுக்க *hi* அனுப்பவும்.")),
            Map.entry("reminder", Map.of(
                    "en", "⏳ *Queue update!*\n\n🎟️ Your token number: *#%1$s*\n🩺 %2$s\n👥 Patients ahead: %3$s · ⏱️ About %4$s minutes\n\n🔔 We'll ping you again closer to your turn.",
                    "hi", "⏳ *कतार की ताज़ा जानकारी!*\n\n🎟️ आपका टोकन नंबर: *#%1$s*\n🩺 %2$s\n👥 आपसे आगे: %3$s मरीज़ · ⏱️ लगभग %4$s मिनट\n\n🔔 आपकी बारी नज़दीक आने पर हम फिर बताएँगे।",
                    "ta", "⏳ *வரிசை நிலவரம்!*\n\n🎟️ உங்கள் டோக்கன் எண்: *#%1$s*\n🩺 %2$s\n👥 உங்களுக்கு முன்: %3$s நோயாளிகள் · ⏱️ சுமார் %4$s நிமிடங்கள்\n\n🔔 உங்கள் முறை நெருங்கும்போது மீண்டும் தெரிவிப்போம்."))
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
