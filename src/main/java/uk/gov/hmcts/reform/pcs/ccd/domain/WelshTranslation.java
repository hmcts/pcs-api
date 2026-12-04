package uk.gov.hmcts.reform.pcs.ccd.domain;

/**
 * Where an order or hearing notice issued on a case needing Welsh is with the Welsh Language Unit. Held while
 * awaiting its Welsh version, which only court staff and judges see and nobody is sent; released once the unit uploads
 * it, when both go out as any other order or notice does.
 */
public enum WelshTranslation {
    AWAITING,
    RELEASED
}
