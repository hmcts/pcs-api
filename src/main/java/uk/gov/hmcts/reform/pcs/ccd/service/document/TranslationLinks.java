package uk.gov.hmcts.reform.pcs.ccd.service.document;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.UUID;

/**
 * Links that open the upload of one translation. With translation requests they go to pcs-frontend's translation
 * workspace, through its event route, which checks the user is the one the link was made for and hands the
 * translation on to the event's start; before them, to XUI's upload event, which takes the translation from the task.
 */
@Component
public class TranslationLinks {

    private final String frontendUrl;
    private final FeatureToggleService featureToggleService;

    public TranslationLinks(@Value("${frontend.url}") String frontendUrl, FeatureToggleService featureToggleService) {
        this.frontendUrl = frontendUrl;
        this.featureToggleService = featureToggleService;
    }

    /** The link in a translation's task, which names the task for the upload to complete. */
    public String fromTask(long caseReference, UUID translationId) {
        if (!featureToggleService.isEnabled(FeatureFlag.TRANSLATION_REQUESTS)) {
            return "/cases/case-details/%d/trigger/uploadTranslation?tid=${[id]}".formatted(caseReference);
        }
        return "%s/cases/%d/event/ext:uploadTranslation?expected_sub=${[EXPECTED_SUB]}&translationId=%s&taskId=${[id]}"
            .formatted(frontendUrl, caseReference, translationId);
    }

    /** The link from the case, for the user viewing it, selecting the translation if one is given. */
    public String forUser(long caseReference, String userId, UUID translationId) {
        String link = "%s/cases/%d/event/ext:uploadTranslation?expected_sub=%s".formatted(frontendUrl, caseReference,
            userId);
        return translationId == null ? link : link + "&translationId=" + translationId;
    }
}
