package uk.gov.hmcts.reform.pcs.ccd.service.document;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.UUID;

/**
 * Links that open the upload of a translation, in whichever way of uploading is on: pcs-frontend's translation
 * workspace, through its event route, which checks the user is the one the link was made for and hands the translation
 * on to the event's start; XUI's Upload translations event; or, with neither, XUI's upload of one translation.
 */
@Component
public class TranslationLinks {

    /** The XUI event, which lists every waiting translation, the task's first. */
    public static final String UPLOAD_TRANSLATIONS = "uploadTranslations";

    private final String frontendUrl;
    private final FeatureToggleService featureToggleService;

    public TranslationLinks(@Value("${frontend.url}") String frontendUrl, FeatureToggleService featureToggleService) {
        this.frontendUrl = frontendUrl;
        this.featureToggleService = featureToggleService;
    }

    /** The link in a translation's task, which names the task for the upload to complete. */
    public String fromTask(long caseReference, UUID translationId) {
        if (workspaceOn()) {
            return workspace(caseReference, "${[EXPECTED_SUB]}", translationId) + "&taskId=${[id]}";
        }
        String event = eventOn() ? UPLOAD_TRANSLATIONS : "uploadTranslation";
        return "/cases/case-details/%d/trigger/%s?tid=${[id]}".formatted(caseReference, event);
    }

    /** The workspace, for the user viewing the case, selecting the translation if one is given. */
    public String workspace(long caseReference, String userId, UUID translationId) {
        String link = "%s/cases/%d/event/ext:uploadTranslation?expected_sub=%s".formatted(frontendUrl, caseReference,
            userId);
        return translationId == null ? link : link + "&translationId=" + translationId;
    }

    /** XUI's Upload translations event. */
    public String event(long caseReference) {
        return "/cases/case-details/%d/trigger/%s".formatted(caseReference, UPLOAD_TRANSLATIONS);
    }

    public boolean workspaceOn() {
        return featureToggleService.isEnabled(FeatureFlag.TRANSLATION_WORKSPACE);
    }

    public boolean eventOn() {
        return featureToggleService.isEnabled(FeatureFlag.TRANSLATION_UPLOAD_EVENT);
    }
}
