package uk.gov.hmcts.reform.pcs.notify.template.personalisation.enforcement;

import lombok.Builder;
import lombok.Getter;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.TemplatePersonalisation;

import java.util.HashMap;
import java.util.Map;

@Builder
@Getter
public class WarrantOutcomePersonalisation implements TemplatePersonalisation {

    private final String salutationName;
    private final String caseNumber;
    private final String caseName;
    private final String caseOverviewUrl;
    private final String bailiffComments;

    @Override
    public Map<String, Object> toMap() {
        Map<String, Object> map = new HashMap<>();
        map.put("salutationName", salutationName);
        map.put("caseNumber", caseNumber);
        map.put("caseName", caseName);
        map.put("caseOverviewUrl", caseOverviewUrl);
        map.put("bailiffComments", bailiffComments);
        return map;
    }

}
