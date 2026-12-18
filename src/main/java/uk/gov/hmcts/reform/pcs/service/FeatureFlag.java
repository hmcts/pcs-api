package uk.gov.hmcts.reform.pcs.service;

import org.apache.commons.lang3.BooleanUtils;

import java.util.Optional;

// LaunchDarkly flags; the boolean is the fail-safe default served when LD cannot be evaluated
// and there is no system property override. A flag created with perUser true is evaluated for the signed-in user,
// so LaunchDarkly can turn it on for chosen users; background work still evaluates it as pcs-api.
public enum FeatureFlag {

    CASE_BUNDLE_VIEW("case-bundle-view-enabled", false),
    BULK_PRINT_2("bulk-print-2-enabled", false), // Gates bulk print v2 work. See HDPI-10018 Jira ticket for details.
    // Claimant's evidence in defendant claim packs only (HDPI-9548), without the rest of bulk print v2.
    CLAIM_PACK_EVIDENCE("claim-pack-evidence-enabled", false),
    SDP_EXPORT("sdp-export-enabled", false),
    CUI_RESPOND_TO_CLAIM_LR("cui-respond-to-claim-lr-enabled", true),
    DEFENDANT_GENERAL_APPLICATIONS_R_2("defendant-general-applications-r-2", false),
    RELEASE_1_DOT_4("release-1.4-enabled", false),
    MAKE_ORDER("make-order-enabled", false, true),
    ENFORCEMENT("enforcement-enabled", false),
    DELETE_UNISSUED_CLAIM("delete-unissued-claim-enabled", false),
    HMC_INTEGRATION("hmc-integration-enabled", false),
    CASE_MANAGEMENT_R2("case-management-r-2-enabled", false),
    BAILIFF_MANAGEMENT("bailiff-management-enabled", false),
    RECORD_WARRANT_RETURN("record-warrant-return-enabled", false),
    // Shows chosen users the Case hearings and Notifications tabs before case management release 2, which shows them
    // to all court staff.
    HEARING_AND_NOTIFICATION_TABS("hearing-and-notification-tabs-enabled", false, true),
    // Gives chosen users the updated Manage hearing before case management release 2, which gives it to all court
    // staff.
    MANAGE_HEARING_R2("manage-hearing-r-2-enabled", false, true),
    // Sends notices of hearing, and hearing change notices when they adjourn a hearing, for hearings chosen staff add
    // or change in Manage hearing, before case management release 2 sends them for all court staff.
    HEARING_NOTICES("hearing-notices-enabled", false, true),
    // Shows chosen users each posted letter's evidence as it was printed, in case file view's Correspondence folder.
    POSTED_EVIDENCE_CASE_FILE_VIEW("posted-evidence-case-file-view-enabled", false, true),
    PRIVATE_LANDLORD_MAKE_A_CLAIM("private-landlord-make-a-claim-enabled", false),
    // Lets chosen legal representatives make a claim for a private landlord in Manage Case. The citizen journey is
    // gated separately by PRIVATE_LANDLORD_MAKE_A_CLAIM.
    LR_PRIVATE_LANDLORD_MAKE_A_CLAIM("lr-private-landlord-make-a-claim-enabled", false, true),
    // Gives chosen legal representatives the make a claim task list in Manage Case, in place of the linear journey.
    MAKE_A_CLAIM_LEGAL_REP_TASK_LIST("make-a-claim-legal-rep-task-list", false, true);

    private final String key;
    private final boolean defaultValue;
    private final boolean perUser;

    FeatureFlag(String key, boolean fallbackValue) {
        this(key, fallbackValue, false);
    }

    FeatureFlag(String key, boolean fallbackValue, boolean perUser) {
        this.key = key;
        this.perUser = perUser;

        this.defaultValue = Optional.ofNullable(System.getProperty("feature." + key))
            .map(BooleanUtils::toBoolean)
            .orElse(fallbackValue);
    }

    public String key() {
        return key;
    }

    public boolean defaultValue() {
        return defaultValue;
    }

    public boolean perUser() {
        return perUser;
    }
}
