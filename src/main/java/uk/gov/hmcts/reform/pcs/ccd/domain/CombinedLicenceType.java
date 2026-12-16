package uk.gov.hmcts.reform.pcs.ccd.domain;

public enum CombinedLicenceType {

    // Non-Wales
    ASSURED_TENANCY,
    SECURE_TENANCY,
    INTRODUCTORY_TENANCY,
    FLEXIBLE_TENANCY,
    DEMOTED_TENANCY,
    REGULATED_TENANCY,
    EXCLUDED_TENANCY,

    // Wales
    SECURE_CONTRACT,
    STANDARD_CONTRACT,

    // All countries
    OTHER

}
