package uk.gov.hmcts.reform.pcs.notify.template;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum EmailTemplateLanguage {

    ENGLISH("en"),
    WELSH("cy");

    private final String folderName;

}
