package uk.gov.hmcts.reform.pcs.ccd.model;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class EnforcementOrderNumberResult {

    private final String warrantNumber;
    private final String writNumber;

}
