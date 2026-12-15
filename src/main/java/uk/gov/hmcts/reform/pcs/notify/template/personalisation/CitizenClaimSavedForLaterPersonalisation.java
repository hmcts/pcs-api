package uk.gov.hmcts.reform.pcs.notify.template.personalisation;

import lombok.Builder;

import java.util.Map;

@Builder
public class CitizenClaimSavedForLaterPersonalisation implements TemplatePersonalisation {
    private final String toLineClaimantName;
    private final String caseNumber;
    private final String caseName;

    @Override
    public Map<String, Object> toMap() {
        return Map.of(
            "toLineClaimantName", toLineClaimantName,
            "caseNumber", caseNumber,
            "caseName", caseName
        );
    }
}
