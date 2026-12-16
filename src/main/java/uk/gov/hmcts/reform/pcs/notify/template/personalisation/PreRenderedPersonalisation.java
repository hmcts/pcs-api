package uk.gov.hmcts.reform.pcs.notify.template.personalisation;

import lombok.Builder;

import java.util.HashMap;
import java.util.Map;

@Builder
public class PreRenderedPersonalisation implements TemplatePersonalisation {

    private final String subject;
    private final String emailContent;

    @Override
    public Map<String, Object> toMap() {
        Map<String, Object> map = new HashMap<>();
        map.put("subject", subject);
        map.put("emailContent", emailContent);
        return map;
    }

}
