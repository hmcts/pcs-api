package uk.gov.hmcts.reform.pcs.ccd.event;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport.Actor;
import uk.gov.hmcts.ccd.sdk.testing.ExternalEvent;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.reform.pcs.camunda.TaskType;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.translation.TranslationStart;
import uk.gov.hmcts.reform.pcs.ccd.domain.translation.TranslationStart.Status;
import uk.gov.hmcts.reform.pcs.ccd.domain.translation.TranslationStart.Translation;
import uk.gov.hmcts.reform.pcs.ccd.domain.translation.UploadTranslationRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.translation.UploadTranslationRequest.Upload;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormPersistenceService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentTranslationService;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.OrderEventIT;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static uk.gov.hmcts.reform.pcs.ccd.event.TranslationWorkspace.DESCRIPTION_TOO_LONG;
import static uk.gov.hmcts.reform.pcs.ccd.event.TranslationWorkspace.NOT_AVAILABLE;
import static uk.gov.hmcts.reform.pcs.ccd.event.TranslationWorkspace.NOT_PDF;
import static uk.gov.hmcts.reform.pcs.ccd.event.TranslationWorkspace.NOT_PENDING;
import static uk.gov.hmcts.reform.pcs.ccd.event.TranslationWorkspace.NOT_PERMITTED;
import static uk.gov.hmcts.reform.pcs.ccd.event.TranslationWorkspace.NO_DESCRIPTION;
import static uk.gov.hmcts.reform.pcs.ccd.event.TranslationWorkspace.NO_FILE;
import static uk.gov.hmcts.reform.pcs.ccd.event.TranslationWorkspace.NO_LANGUAGE;
import static uk.gov.hmcts.reform.pcs.ccd.event.TranslationWorkspace.UPLOAD_TRANSLATION;

@DisplayName("Translation workspace")
class TranslationWorkspaceIT extends OrderEventIT {

    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;
    @Autowired
    private IssuedCases cases;
    @Autowired
    private DocumentTranslationService documentTranslationService;
    @Autowired
    private ClaimFormPersistenceService claimFormPersistenceService;
    @Autowired
    private DocumentImportService documentImportService;
    @Autowired
    private PcsCaseService pcsCaseService;

    private long caseReference;
    private Actor unit;

    @BeforeEach
    void translationRequestsOn() {
        doReturn(true).when(featureToggleService).isEnabled(FeatureFlag.TRANSLATION_REQUESTS);
        caseReference = cases.issue();
        unit = events.registerActor("Welsh", "Translator", "caseworker-pcs", "wlu-admin");
    }

    @AfterEach
    void dropAttachJobs() {
        jdbcTemplate.update("DELETE FROM scheduled_tasks WHERE task_instance LIKE 'translation-%'");
    }

    @Test
    @DisplayName("opens on the translation its link names, and uploads it on its own, completing its task")
    void uploadsTheTranslationTheLinkNames() {
        UUID defence = request("Defence - Defendant 1.pdf");
        UUID statement = request("Witness statement.pdf");
        ExternalEvent<TranslationStart, UploadTranslationRequest> workspace = workspace()
            .withClientContext(Map.of("translationId", defence.toString()));

        TranslationStart opened = workspace.start();

        assertThat(opened.selected()).isEqualTo(defence);
        assertThat(opened.mayUpload()).isTrue();
        assertThat(opened.descriptionLimit()).isEqualTo(75);
        assertThat(opened.translations()).extracting(Translation::id, Translation::name, Translation::recipient,
                Translation::from, Translation::to, Translation::status)
            .containsExactly(
                tuple(defence, "Defence - Defendant 1.pdf", "Court", LanguageUsed.WELSH, LanguageUsed.ENGLISH,
                    Status.PENDING),
                tuple(statement, "Witness statement.pdf", "Court", LanguageUsed.WELSH, LanguageUsed.ENGLISH,
                    Status.PENDING));
        assertThat(opened.translations().getFirst().source().binaryUrl()).endsWith("/binary");

        workspace.submitExpectingSuccess(new UploadTranslationRequest(defence, null, null,
            upload("Amddiffyniad.pdf"), "task-1"));

        verify(taskManagementApi).completeTask(any(), any(), eq("task-1"), any());
        assertThat(workspace().start().translations())
            .extracting(Translation::id, Translation::status, translation -> translation.translated() == null
                ? null : translation.translated().filename())
            .containsExactly(tuple(statement, Status.PENDING, null),
                tuple(defence, Status.UPLOADED, "Amddiffyniad.pdf"));
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM scheduled_tasks "
            + "WHERE task_name = 'attach-document-task' AND task_instance LIKE 'translation-%'", Integer.class))
            .as("the upload is attached to the case").isEqualTo(1);
        assertThat(workspace().submitExpectingRejection(new UploadTranslationRequest(defence, null, null,
            upload("Amddiffyniad.pdf"), null)).errors()).as("uploaded once").containsExactly(NOT_PENDING);
    }

    @Test
    @DisplayName("closes the task of a translation uploaded from the case rather than from its task")
    void closesTheTaskOfATranslationUploadedFromTheCase() {
        UUID defence = request("Defence - Defendant 1.pdf");

        workspace().submitExpectingSuccess(new UploadTranslationRequest(defence, null, null,
            upload("Amddiffyniad.pdf"), null));

        verify(camundaService).cancelMessageTask(caseReference, defence, TaskType.TRANSLATE_DOCUMENT);
    }

    @Test
    @DisplayName("records a translation of something not on the case, with what it is, in Uncategorised")
    void recordsATranslationOfSomethingNotListed() {
        workspace().submitExpectingSuccess(new UploadTranslationRequest(null, "  Letter from the landlord  ",
            LanguageUsed.WELSH, upload("Llythyr.pdf"), null));

        assertThat(workspace().start().translations()).extracting(Translation::name, Translation::to,
                Translation::status, translation -> translation.translated().filename())
            .containsExactly(tuple("Letter from the landlord", LanguageUsed.WELSH, Status.UPLOADED, "Llythyr.pdf"));
        assertThat(jdbcTemplate.queryForMap("SELECT d.type, d.category_id, t.document_id FROM document_translation t "
            + "JOIN document d ON d.id = t.translated_document_id JOIN pcs_case c ON c.id = t.case_id "
            + "WHERE c.case_reference = ?", caseReference))
            .containsEntry("type", DocumentType.OTHER.name())
            .containsEntry("category_id", CaseFileCategory.UNCATEGORISED_DOCUMENTS.getId())
            .containsEntry("document_id", null);
    }

    @Test
    @DisplayName("refuses an upload that is not a PDF, has no file, or describes nothing in no language")
    void refusesAnIncompleteUpload() {
        UUID defence = request("Defence - Defendant 1.pdf");

        assertThat(rejection(new UploadTranslationRequest(defence, null, null, upload("Amddiffyniad.docx"), null)))
            .containsExactly(NOT_PDF);
        assertThat(rejection(new UploadTranslationRequest(defence, null, null,
            new Upload(upload("A.pdf").url(), null, "A.pdf", null), null))).containsExactly(NO_FILE);
        assertThat(rejection(new UploadTranslationRequest(null, " ", LanguageUsed.WELSH, upload("A.pdf"), null)))
            .containsExactly(NO_DESCRIPTION);
        assertThat(rejection(new UploadTranslationRequest(null, "x".repeat(76), LanguageUsed.WELSH,
            upload("A.pdf"), null))).containsExactly(DESCRIPTION_TOO_LONG);
        assertThat(rejection(new UploadTranslationRequest(null, "A letter", null, upload("A.pdf"), null)))
            .containsExactly(NO_LANGUAGE);
        assertThat(workspace().start().translations()).extracting(Translation::status)
            .containsExactly(Status.PENDING);
    }

    @Test
    @DisplayName("tells the page a user who may not upload translations may not, and refuses their upload")
    void refusesAUserWhoMayNotUpload() {
        UUID defence = request("Defence - Defendant 1.pdf");
        Actor judge = events.registerActor("Sarah", "Hughes", "caseworker-pcs", "judiciary");
        var asJudge = events.external(caseReference, UPLOAD_TRANSLATION).as(judge);

        assertThat(asJudge.start().mayUpload()).isFalse();
        assertThat(asJudge.submitExpectingRejection(new UploadTranslationRequest(defence, null, null,
            upload("Amddiffyniad.pdf"), null)).errors()).containsExactly(NOT_PERMITTED);
    }

    @Test
    @DisplayName("lists the case's translations on the Translations tab, linking whoever may upload one to it")
    void listsTranslationsOnTheirTab() {
        UUID defence = request("Defence - Defendant 1.pdf");
        Actor judge = events.registerActor("Sarah", "Hughes", "caseworker-pcs", "judiciary");

        String tab = events.view(caseReference, unit).getTranslation().getTranslationsMarkdown();

        assertThat(tab).contains("Defence - Defendant 1.pdf", "Welsh to English", "Waiting")
            .contains("/event/ext:uploadTranslation?expected_sub=" + unit.uid() + "&amp;translationId=" + defence)
            .contains("Upload a translation of something not listed");
        assertThat(events.view(caseReference, judge).getTranslation().getTranslationsMarkdown())
            .contains("Defence - Defendant 1.pdf").doesNotContain("ext:uploadTranslation");
    }

    @Test
    @DisplayName("is not available without translation requests")
    void isNotAvailableWithoutTranslationRequests() {
        doReturn(false).when(featureToggleService).isEnabled(FeatureFlag.TRANSLATION_REQUESTS);

        assertThat(workspace().startExpectingRejection()).containsExactly(NOT_AVAILABLE);
    }

    @Test
    @DisplayName("asks for a claim form written in Welsh to be translated once it is generated, with a task linking "
        + "to the workspace")
    void asksForAGeneratedClaimFormToBeTranslated() {
        cases.update(caseReference, pcsCase -> pcsCase.getMainClaim().setLanguageUsed(LanguageUsed.WELSH));
        Document generated = generatedClaimForm();

        claimFormPersistenceService.attach(caseReference, generated.getUrl());

        Translation claimForm = workspace().start().translations().getFirst();
        assertThat(claimForm).extracting(Translation::name, Translation::from, Translation::to, Translation::status)
            .containsExactly("Claim form.pdf", LanguageUsed.WELSH, LanguageUsed.ENGLISH, Status.PENDING);
        verify(camundaService).createTask(eq(caseReference), eq(TaskType.TRANSLATE_DOCUMENT),
            contains("/event/ext:uploadTranslation?expected_sub=${[EXPECTED_SUB]}&amp;translationId="
                + claimForm.id()), eq(false), eq(claimForm.id()));
    }

    @Test
    @DisplayName("asks for nothing to be translated without translation requests")
    void asksForNothingWithoutTranslationRequests() {
        doReturn(false).when(featureToggleService).isEnabled(FeatureFlag.TRANSLATION_REQUESTS);
        cases.update(caseReference, pcsCase -> pcsCase.getMainClaim().setLanguageUsed(LanguageUsed.WELSH));
        Document generated = generatedClaimForm();

        claimFormPersistenceService.attach(caseReference, generated.getUrl());

        verify(camundaService, never()).createTask(eq(caseReference), eq(TaskType.TRANSLATE_DOCUMENT), anyString(),
            anyBoolean(), any());
    }

    /** The claim form's PDF, which generating it adds to the case. */
    private Document generatedClaimForm() {
        Document generated = events.documents().store("Claim form.pdf");
        doAnswer(invocation -> {
            DocumentEntity document = DocumentEntity.builder().url(generated.getUrl())
                .binaryUrl(generated.getBinaryUrl()).fileName("Claim form.pdf").documentId(UUID.randomUUID())
                .categoryId(CaseFileCategory.STATEMENTS_OF_CASE.getId()).build();
            pcsCaseService.loadCase(caseReference).addDocument(document);
            return document;
        }).when(documentImportService).addDocumentToCase(eq(caseReference), anyString(), any());
        return generated;
    }

    private ExternalEvent<TranslationStart, UploadTranslationRequest> workspace() {
        return events.external(caseReference, UPLOAD_TRANSLATION).as(unit);
    }

    private List<String> rejection(UploadTranslationRequest request) {
        return workspace().submitExpectingRejection(request).errors();
    }

    /** A party's document on the case, written in Welsh, which the court needs in English. */
    private UUID request(String filename) {
        Document stored = events.documents().store(filename);
        UUID[] id = new UUID[1];
        cases.update(caseReference, pcsCase -> {
            DocumentEntity document = DocumentEntity.builder().url(stored.getUrl())
                .binaryUrl(stored.getBinaryUrl()).fileName(filename).documentId(UUID.randomUUID())
                .type(DocumentType.OTHER).categoryId(CaseFileCategory.UNCATEGORISED_DOCUMENTS.getId()).build();
            pcsCase.addDocument(document);
            documentTranslationService.request(document, LanguageUsed.WELSH, LanguageUsed.ENGLISH);
            id[0] = lastTranslation(pcsCase);
        });
        return id[0];
    }

    private static UUID lastTranslation(PcsCaseEntity pcsCase) {
        return pcsCase.getTranslations().getLast().getId();
    }

    private Upload upload(String filename) {
        Document stored = events.documents().store(filename);
        return new Upload(stored.getUrl(), stored.getBinaryUrl(), filename, "hash-token");
    }
}
