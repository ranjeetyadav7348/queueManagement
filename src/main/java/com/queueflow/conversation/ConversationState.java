package com.queueflow.conversation;

public enum ConversationState {
    LANGUAGE_SELECT,
    RETURNING_PATIENT_CONFIRM,
    COLLECT_NAME,
    COLLECT_AGE,
    COLLECT_SEX,
    CONFIRM_CONTACT,
    COLLECT_CONTACT_NUMBER,
    CHOOSE_DOCTOR,
    CHOOSE_SLOT,
    CONFIRMED,
    /** Waiting for the patient to answer "did you visit?" before anything else. */
    AWAIT_ATTENDANCE,
    /** Patient said they did not attend; waiting for their reason. */
    NO_SHOW_REASON
}
