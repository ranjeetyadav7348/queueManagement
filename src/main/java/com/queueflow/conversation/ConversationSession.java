package com.queueflow.conversation;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Serialized to JSON and stored in Redis for the lifetime of one booking conversation. */
@Getter
@Setter
@NoArgsConstructor
public class ConversationSession {

    private String phoneNumber;
    private ConversationState state = ConversationState.LANGUAGE_SELECT;
    private String language = "en";

    private String draftName;
    private Integer draftAge;
    private String draftSex;
    private String contactNumber;

    private Long chosenDoctorId;
    private Long chosenSlotId;
    private Long patientId;

    /** The past appointment this conversation is resolving (AWAIT_ATTENDANCE / NO_SHOW_REASON). */
    private Long pendingEntryId;

    public ConversationSession(String phoneNumber) {
        this.phoneNumber = phoneNumber;
        this.contactNumber = phoneNumber;
    }
}
