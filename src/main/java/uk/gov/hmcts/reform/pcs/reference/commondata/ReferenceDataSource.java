package uk.gov.hmcts.reform.pcs.reference.commondata;

import lombok.Getter;

@Getter
public enum ReferenceDataSource {

    JUDGE_TYPE("judge_type", "JudgeType"),
    HEARING_CHANNEL("hearing_channel", "HearingChannel"),
    HEARING_PRIORITY("hearing_priority", "HearingPriority"),
    HEARING_CASE_SUBTYPE("hearing_case_subtype", "caseSubType"),
    FACILITIES("facilities", "Facilities"),
    AUTO_LIST_CHANGE_REASONS("auto_list_change_reasons", "AutoListChangeReasons"),
    ADDITIONAL_ROLES("additional_roles", "AdditionalRoles"),
    ACTUAL_PART_HEARD_REASON("actual_part_heard_reason", "ActualPartHeardReasonCodes"),
    CHANGE_REASONS("change_reasons", "ChangeReasons"),
    LISTING_STATUS("listing_status", "ListingStatus"),
    ACTUAL_CANCELLATION_REASON("actual_cancellation_reason", "ActualCancellationReasonCodes"),
    CASE_MANAGEMENT_CANCELLATION_REASON("case_management_cancellation_reason", "CaseManagementCancellationReasons"),
    HEARING_TYPE("hearing_type", "HearingType"),
    SIGN_LANGUAGE("sign_language", "SignLanguage"),
    UNAVAILABLE_TYPE("unavailable_type", "UnavailableType"),
    HEARING_CASE_TYPE("hearing_case_type", "caseType"),
    INTERPRETER_LANGUAGE("interpreter_language", "InterpreterLanguage"),
    HEARING_SUBCHANNEL("hearing_subchannel", "HearingSubChannel"),
    CUSTODY_STATUS("custody_status", "CustodyStatus"),
    PARTY_RELATIONSHIP_TYPE("party_relationship_type", "PartyRelationshipType"),
    CLAIMANT_TYPE("claimant_type", "claimantType"),
    CLAIM_TYPE("claim_type", "claimType"),
    GROUND_TYPE("ground_type", "GroundsType"),
    GROUND_SUBTYPE("ground_subtype", "GroundsSubType"),
    TENANCY_TYPE("tenancy_type", "tenancyType"),
    ENTITY_ROLE_CODE("entity_role_code", "EntityRoleCode"),
    TRACK_TYPE("track_type", "TrackType"),
    CLAIM_OUTCOME_TYPE("claim_outcome_type", "TBC_ClaimOutcomeType"),  // not yet mapped
    GENERAL_APPLICATION_TYPE("general_application_type", "TBC_GeneralApplicationType"),  // not yet mapped
    ENFORCEMENT_TYPE("enforcement_type", "TBC_EnforcementType"); // not yet mapped

    private final String tableName;
    private final String categoryId;

    ReferenceDataSource(String tableName, String categoryId) {
        this.tableName = tableName;
        this.categoryId = categoryId;
    }
}
