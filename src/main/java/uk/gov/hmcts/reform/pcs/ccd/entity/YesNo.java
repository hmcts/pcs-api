package uk.gov.hmcts.reform.pcs.ccd.entity;

public enum YesNo {
    YES,
    NO;

    public static YesNo from(Boolean booleanValue) {
        if (booleanValue == null) {
            return null;
        }
        return booleanValue ? YES : NO;
    }

    public boolean toBoolean() {
        return this == YES;
    }
}
