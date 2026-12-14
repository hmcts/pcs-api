package uk.gov.hmcts.reform.pcs.ccd.view;

import io.pebbletemplates.pebble.PebbleEngine;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.TranslationRoles;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.TranslationUpload;
import uk.gov.hmcts.reform.pcs.ccd.domain.translation.TranslationStart;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoles;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoleService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.TranslationLinks;
import uk.gov.hmcts.reform.pcs.ccd.service.document.TranslationRows;
import uk.gov.hmcts.reform.pcs.exception.TemplateRenderingException;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.io.IOException;
import java.io.StringWriter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The Translations tab: the case's translations, pending ones first. Whoever may upload translations is linked to the
 * translation workspace, at each pending one and for something not listed.
 */
@Component
@AllArgsConstructor
public class TranslationsView {

    private final PebbleEngine pebbleEngine;
    private final FeatureToggleService featureToggleService;
    private final TranslationRows translationRows;
    private final TranslationLinks translationLinks;
    private final UserRoleService userRoleService;

    /** A translation as the tab shows it, with the link to upload it if this user may. */
    public record Row(TranslationStart.Translation translation, String uploadUrl) {
    }

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        if (!featureToggleService.isEnabled(FeatureFlag.TRANSLATION_REQUESTS)) {
            return;
        }
        long caseReference = pcsCaseEntity.getCaseReference();
        // The links name the user, so the frontend signs in again anyone else whose session it holds.
        Optional<String> uploader = Optional.of(userRoleService.getCurrentUserOrganisationalRoles())
            .filter(roles -> TranslationRoles.mayUpload(roles.roles()))
            .map(UserRoles::userId);
        List<Row> rows = translationRows.of(pcsCaseEntity).stream()
            .map(translation -> new Row(translation, uploader
                .filter(user -> translation.status() == TranslationStart.Status.PENDING)
                .map(user -> translationLinks.forUser(caseReference, user, translation.id()))
                .orElse(null)))
            .toList();
        Map<String, Object> context = new HashMap<>();
        context.put("rows", rows);
        uploader.ifPresent(user -> context.put("otherUrl", translationLinks.forUser(caseReference, user, null)));
        StringWriter writer = new StringWriter();
        try {
            pebbleEngine.getTemplate("tabs/translations").evaluate(writer, context);
        } catch (IOException e) {
            throw new TemplateRenderingException("Failed to render template", e);
        }
        TranslationUpload translation = Optional.ofNullable(pcsCase.getTranslation()).orElseGet(TranslationUpload::new);
        translation.setTranslationsMarkdown(writer.toString());
        pcsCase.setTranslation(translation);
    }
}
