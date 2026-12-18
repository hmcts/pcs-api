package uk.gov.hmcts.reform.pcs.notify.template.personalisation;

import lombok.Builder;

import java.util.Map;

@Builder
public class EvictionScheduledPersonalisation implements TemplatePersonalisation {

    private final String caseNumber;
    private final String caseName;
    private final String claimantName;
    private final String nextStepUrl;

    @Override
    public Map<String, Object> toMap() {
        return Map.of(
            "caseNumber", caseNumber,
            "caseName", caseName,
            "claimantName", claimantName,
            "nextStepUrl", nextStepUrl
        );
    }
}
