package uk.gov.hmcts.reform.pcs.notify.template.personalisation;

import lombok.Builder;

import java.util.HashMap;
import java.util.Map;

/**
 * Personalisation for the notice of hearing and hearing change notice emails: the standard recipient and case
 * opening, and the link to sign in and view the notice.
 */
@Builder
public class HearingNoticePersonalisation implements TemplatePersonalisation {

    private final BasePersonalisation base;
    private final String loginUrl;

    @Override
    public Map<String, Object> toMap() {
        Map<String, Object> map = new HashMap<>(base.toMap());
        map.put("loginUrl", loginUrl);
        return Map.copyOf(map);
    }
}
