package uk.gov.hmcts.reform.pcs.feesandpay.model;

import lombok.Getter;

@Getter
public enum FeeType {
    CASE_ISSUE_FEE("caseIssueFee"),
    HEARING_FEE("hearingFee"),
    ENFORCEMENT_WARRANT_FEE("enforcementWarrantFee"),
    ENFORCEMENT_WRIT_FEE("enforcementWritFee"),
    GEN_APP_STANDARD_FEE("genAppStandardFee"),
    GEN_APP_MAX_FEE("genAppMaxFee"),
    GEN_APP_SUSPEND_FEE("genAppSuspendFee"),
    COUNTER_CLAIM_FLAT_FEE("counterClaimFlatFee"),
    COUNTER_CLAIM_RANGED("counterClaimRanged"),
    COUNTER_CLAIM("counterClaim");

    private final String code;

    FeeType(String code) {
        this.code = code;
    }

    public boolean isRanged() {
        return this == COUNTER_CLAIM || this == COUNTER_CLAIM_RANGED;
    }
}
