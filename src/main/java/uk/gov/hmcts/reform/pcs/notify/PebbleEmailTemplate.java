package uk.gov.hmcts.reform.pcs.notify;

public interface PebbleEmailTemplate {

    String getEnglishSubject();

    String getWelshSubject();

    String getBodyTemplatePath();

}
