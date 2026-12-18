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
    CONFIRMED
}
