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

import java.io.IOException;
import java.io.StringWriter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The Translations tab: the case's translations, waiting ones first. Whoever may upload translations is linked to each
 * way of uploading that is on: pcs-frontend's workspace, at each waiting translation and for something not listed, and
 * XUI's Upload translations event.
 */
@Component
@AllArgsConstructor
public class TranslationsView {

    private final PebbleEngine pebbleEngine;
    private final TranslationRows translationRows;
    private final TranslationLinks translationLinks;
    private final UserRoleService userRoleService;

    /** A translation as the tab shows it, with the link to upload it in the workspace if this user may. */
    public record Row(TranslationStart.Translation translation, String uploadUrl) {
    }

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        boolean workspace = translationLinks.workspaceOn();
        boolean event = translationLinks.eventOn();
        if (!workspace && !event) {
            return;
        }
        long caseReference = pcsCaseEntity.getCaseReference();
        // The workspace's links name the user, so the frontend signs in again anyone else whose session it holds.
        Optional<String> uploader = Optional.of(userRoleService.getCurrentUserOrganisationalRoles())
            .filter(roles -> TranslationRoles.mayUpload(roles.roles()))
            .map(UserRoles::userId);
        List<Row> rows = translationRows.of(pcsCaseEntity).stream()
            .map(translation -> new Row(translation, uploader
                .filter(user -> workspace && translation.status() == TranslationStart.Status.PENDING)
                .map(user -> translationLinks.workspace(caseReference, user, translation.id()))
                .orElse(null)))
            .toList();
        Map<String, Object> context = new HashMap<>();
        context.put("rows", rows);
        uploader.filter(user -> workspace)
            .ifPresent(user -> context.put("otherUrl", translationLinks.workspace(caseReference, user, null)));
        uploader.filter(user -> event)
            .ifPresent(user -> context.put("eventUrl", translationLinks.event(caseReference)));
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
