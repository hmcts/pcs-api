package uk.gov.hmcts.reform.pcs.ccd.domain;

import lombok.AllArgsConstructor;
import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;

import java.util.EnumSet;
import java.util.Set;

@AllArgsConstructor
@Getter
public enum DocumentType implements HasLabel {

    RENT_STATEMENT("Rent statement"),
    OCCUPATION_LICENCE("Occupation contract or licence"),
    ENERGY_PERFORMANCE_CERTIFICATE("Energy performance certificate"),
    GAS_SAFETY_CERTIFICATE("Gas safety certificate"),
    EICR_REPORT("Electrical Installation Condition Report (EICR)"),
    TENANCY_LICENCE("Tenancy licence"),
    NOTICE_SERVED("Notice served"),
    WITNESS_STATEMENT("Witness statement"),
    TENANCY_AGREEMENT("Tenancy agreement"),
    CERTIFICATE_OF_SERVICE("Certificate of service"),
    CORRESPONDENCE_BETWEEN_PARTIES("Correspondence between parties"),
    CORRESPONDENCE_FROM_DEFENDANT("Correspondence from defendant"),
    CORRESPONDENCE_FROM_CLAIMANT("Correspondence from claimant"),
    POSSESSION_NOTICE("Possession notice"),
    NOTICE_FOR_SERVICE_OUT_OF_JURISDICTION("Notice for service out of the jurisdiction"),
    PHOTOGRAPHIC_EVIDENCE("Photographic evidence"),
    INSPECTION_OR_REPORT("Inspection or report"),
    AMENDED_CLAIM_FORM("Amended claim form"),
    PART_20_COUNTERCLAIM("Part 20 counterclaim"),
    CERTIFICATE_OF_SUITABILITY_AS_LF("Certificate of suitability as litigation friend"),
    LEGAL_AID_CERTIFICATE("Legal aid certificate"),
    POLICE_REPORT("Police report"),
    CLAIM("Claim"),
    DEFENDANT_ACCESS_CODE("Defendant access code"),
    // What a print-ready letter carried after its coversheet and access code letters, as posted.
    POSTED_EVIDENCE("Evidence as posted"),
    DOCUMENTS_SUPPORTING_A_COUNTERCLAIM("Documents supporting a Counterclaim"),
    GAS_SAFETY_REPORT("Gas safety report"),
    ELECTRICAL_INSTALLATION_CONDITION("Electrical installation condition"),
    DEFENDANT_RESPONSE("Defendant response"),
    COUNTERCLAIM("Counterclaim"),
    NOTICE_OF_HEARING("Notice of hearing"),
    HEARING_CHANGE_NOTICE("Hearing change notice"),
    WITH_NOTICE_ORDER("With notice order"),
    WITHOUT_NOTICE_ORDER("Without notice order"),
    ORDER("Order"),
    NOTICE_OF_ALLOCATION_TO_TRACK("Notice of allocation to track"),
    GENERAL_APPLICATION("General application"),
    WRIT_OF_POSSESSION("Writ of possession"),
    WARRANT_OF_POSSESSION("Warrant of possession"),
    RISK_ASSESSMENT("Risk assessment"),
    CLAIM_TRANSLATED("Claim form translation"),
    GENERAL_APPLICATION_TRANSLATED("General application form translation"),
    DEFENDANT_RESPONSE_TRANSLATED("Response translation"),
    COUNTERCLAIM_TRANSLATED("Counterclaim translation"),
    SUPPORTING_DOCUMENT_TRANSLATED("Supporting document translation"),
    OTHER("Other document");

    private static final Set<DocumentType> TRANSLATIONS = EnumSet.of(
        CLAIM_TRANSLATED,
        GENERAL_APPLICATION_TRANSLATED,
        DEFENDANT_RESPONSE_TRANSLATED,
        COUNTERCLAIM_TRANSLATED,
        SUPPORTING_DOCUMENT_TRANSLATED
    );

    private final String label;

    /** Whether this is a translation a caseworker uploaded, which is never itself sent for translation. */
    public boolean isTranslation() {
        return TRANSLATIONS.contains(this);
    }

    /**
     * Documents kept for posting or as a record of what was posted, which no user sees in case file view: access
     * code letters and the evidence of posted letters as printed.
     */
    public static boolean isPostalRecord(DocumentType type) {
        return type == DEFENDANT_ACCESS_CODE || type == POSTED_EVIDENCE;
    }
}
