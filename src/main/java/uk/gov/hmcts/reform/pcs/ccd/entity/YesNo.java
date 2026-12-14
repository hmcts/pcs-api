package uk.gov.hmcts.reform.pcs.ccd.entity;

public enum YesNo {
    Y,
    N;

    public static YesNo from(Boolean booleanValue) {
        if (booleanValue == null) {
            return null;
        }
        return booleanValue ? Y : N;
    }

    public boolean toBoolean() {
        return this == Y;
    }
}
