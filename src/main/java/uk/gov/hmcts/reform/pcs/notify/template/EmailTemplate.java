package uk.gov.hmcts.reform.pcs.notify.template;

import lombok.Getter;

@Getter
public enum EmailTemplate {
    // Generic pass-through template for emails rendered in pcs-api
    GENERIC_PRE_RENDERED_CONTENT("generic-pre-rendered-content"),

    // Respond to Claim Email Templates
    RESPONSE_NO_COUNTERCLAIM("response-no-counterclaim"),
    RESPONSE_NO_COUNTERCLAIM_LEGAL_REP("response-no-counterclaim-legal-rep"),
    RESPONSE_WITH_COUNTERCLAIM_PAYMENT_REQUIRED("counterclaim-payment-required"),
    RESPONSE_WITH_COUNTERCLAIM_PAYMENT_REQUIRED_LEGAL_REP("counterclaim-payment-required-legal-rep"),
    COUNTERCLAIM_PAYMENT_SUCCESS("counterclaim-payment-success"),
    COUNTERCLAIM_PAYMENT_SUCCESS_LEGAL_REP("counterclaim-payment-success-legal-rep"),
    RESPONSE_WITH_COUNTERCLAIM_NO_PAYMENT_REQUIRED("counterclaim-no-payment-required"),
    RESPONSE_SUBMITTED_COUNTERCLAIM_NOT_SUBMITTED("counterclaim-not-submitted-yet"),

    // Make a Claim Email Templates
    MAKE_A_CLAIM_CLAIM_SAVED_FOR_LATER("make-a-claim-claim-saved-for-later"),
    MAKE_A_CLAIM_DEFENDANT_MADE_COUNTERCLAIM("make-a-claim-defendant-made-counterclaim"),
    MAKE_A_CLAIM_DEFENDANT_RESPONSE_RECEIVED("make-a-claim-defendant-response-received"),
    MAKE_A_CLAIM_CLAIM_ISSUED("make-a-claim-claim-issued"),

    // Citizen Make a Claim Email Templates
    CITIZEN_CLAIM_SAVED_FOR_LATER("citizen-claim-saved-for-later"),
    CITIZEN_CLAIM_ISSUED("citizen-claim-issued"),

    // Gen App Email Templates
    GENERAL_APPLICATION_RECEIVED("general-application-received"),

    // Hearing Notice Email Template
    NOTICE_OF_HEARING("notice-of-hearing"),
    NOTICE_OF_HEARING_WELSH("notice-of-hearing-cy"),
    HEARING_CHANGE_NOTICE("hearing-change-notice"),
    HEARING_CHANGE_NOTICE_WELSH("hearing-change-notice-cy"),

    // Order Email Template
    ORDER_ISSUED("order-issued"),

    // Enforcement Email Templates
    WRIT_OF_POSSESSION("writ-of-possession"),
    WARRANT_OF_POSSESSION("warrant-of-possession"),

    // Notice of Change Email Templates
    NOTICE_OF_CHANGE_COMPLETED("notice-of-change-completed"),
    NOTICE_OF_CHANGE_COMPLETE_LEGAL_REP("notice-of-change-complete-legal-rep"),
    NOTICE_OF_CHANGE_NO_LONGER_REPRESENTING("notice-of-change-no-longer-representing"),
    NOTICE_OF_CHANGE_OTHER_PARTY_REPRESENTED("notice-of-change-other-party-represented"),

    // Enforcement Email Templates
    ENFORCEMENT_DRAFT_REMINDER_WARRANT("enforcement-draft-reminder-warrant"),
    ENFORCEMENT_DRAFT_REMINDER_WARRANT_WELSH("enforcement-draft-reminder-warrant-welsh"),
    ENFORCEMENT_DRAFT_REMINDER_WRIT("enforcement-draft-reminder-writ"),
    ENFORCEMENT_DRAFT_REMINDER_WRIT_WELSH("enforcement-draft-reminder-writ-welsh");

    private final String templateKey;

    EmailTemplate(String templateKey) {
        this.templateKey = templateKey;
    }
}
