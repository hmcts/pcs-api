package uk.gov.hmcts.reform.pcs.ccd.event;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport.Actor;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.camunda.TaskType;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.TranslationUpload;
import uk.gov.hmcts.reform.pcs.ccd.domain.translation.OtherTranslation;
import uk.gov.hmcts.reform.pcs.ccd.domain.translation.TranslatedInto;
import uk.gov.hmcts.reform.pcs.ccd.domain.translation.TranslationRow;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentTranslationService;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.OrderEventIT;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static uk.gov.hmcts.reform.pcs.ccd.event.UploadTranslations.NOTHING_UPLOADED;
import static uk.gov.hmcts.reform.pcs.ccd.event.UploadTranslations.NOT_PDF;
import static uk.gov.hmcts.reform.pcs.ccd.event.UploadTranslations.NO_LANGUAGE;
import static uk.gov.hmcts.reform.pcs.ccd.event.UploadTranslations.TASK_NOT_UPLOADED;
import static uk.gov.hmcts.reform.pcs.ccd.event.UploadTranslations.TOO_MANY;

@DisplayName("Upload translations in XUI")
class UploadTranslationsIT extends OrderEventIT {

    private static final String EVENT = "uploadTranslations";

    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;
    @Autowired
    private IssuedCases cases;
    @Autowired
    private DocumentTranslationService documentTranslationService;

    private long caseReference;
    private Actor unit;

    @BeforeEach
    void eventOn() {
        doReturn(true).when(featureToggleService).isEnabled(FeatureFlag.TRANSLATION_UPLOAD_EVENT);
        caseReference = cases.issue();
        unit = events.registerActor("Welsh", "Translator", "caseworker-pcs", "wlu-admin");
    }

    @Test
    @DisplayName("lists every document waiting, the task's first, and uploads those filled in, leaving the rest")
    void uploadsTheTranslationsFilledIn() {
        UUID defence = request("Defence - Defendant 1.pdf");
        UUID statement = request("Witness statement.pdf");
        UUID letter = request("Letter.pdf");

        TranslationUpload opened = start(fromTask(statement));

        assertThat(opened.getTranslationRows()).extracting(ListValue::getId)
            .containsExactly(statement.toString(), defence.toString(), letter.toString());
        TranslationRow first = opened.getTranslationRows().getFirst().getValue();
        assertThat(first.getDetails()).startsWith("Witness statement.pdf · Date ")
            .endsWith(" · For Court · Welsh to English");
        assertThat(first.getSource().getFilename()).isEqualTo("Witness statement.pdf");
        assertThat(first.getTranslatedDocument()).isNull();

        opened.getTranslationRows().get(0).getValue().setTranslatedDocument(pdf("Datganiad.pdf"));
        opened.getTranslationRows().get(1).getValue().setTranslatedDocument(pdf("Amddiffyniad.pdf"));
        opened.setOtherTranslations(List.of(ListValue.<OtherTranslation>builder().id("1").value(
            new OtherTranslation("Letter from the landlord", TranslatedInto.WELSH, pdf("Llythyr.pdf"))).build()));
        submit(opened);

        assertThat(start(Map.of()).getTranslationRows()).extracting(ListValue::getId)
            .containsExactly(letter.toString());
        // XUI completes the task the event started from; the other uploaded translation's task is closed here.
        verify(camundaService).cancelMessageTask(caseReference, defence, TaskType.TRANSLATE_DOCUMENT);
        verify(camundaService, never()).cancelMessageTask(eq(caseReference), eq(statement), any());
        assertThat(jdbcTemplate.queryForList("SELECT d.file_name FROM document_translation t JOIN document d "
            + "ON d.id = t.translated_document_id JOIN pcs_case c ON c.id = t.case_id WHERE c.case_reference = ? "
            + "ORDER BY d.file_name", String.class, caseReference))
            .containsExactly("Amddiffyniad.pdf", "Datganiad.pdf", "Llythyr.pdf");
    }

    @Test
    @DisplayName("refuses an upload that leaves out the task's own document, as XUI would complete its task")
    void refusesAnUploadLeavingOutTheTasksDocument() {
        UUID defence = request("Defence - Defendant 1.pdf");
        UUID statement = request("Witness statement.pdf");
        TranslationUpload opened = start(fromTask(statement));

        opened.getTranslationRows().get(1).getValue().setTranslatedDocument(pdf("Amddiffyniad.pdf"));

        assertThat(errors(opened)).containsExactly(TASK_NOT_UPLOADED.formatted("Witness statement.pdf"));
        assertThat(start(Map.of()).getTranslationRows()).extracting(ListValue::getId)
            .containsExactly(defence.toString(), statement.toString());
    }

    @Test
    @DisplayName("refuses nothing uploaded, a file that is not a PDF, a document not listed with no language, "
        + "and more than 25 at once")
    void refusesAnIncompleteUpload() {
        request("Defence - Defendant 1.pdf");
        TranslationUpload opened = start(Map.of());

        assertThat(errors(opened)).containsExactly(NOTHING_UPLOADED);

        opened.getTranslationRows().getFirst().getValue().setTranslatedDocument(pdf("Amddiffyniad.docx"));
        opened.setOtherTranslations(List.of(ListValue.<OtherTranslation>builder().id("1").value(
            new OtherTranslation("A letter", null, pdf("Llythyr.pdf"))).build()));
        assertThat(errors(opened)).containsExactly(NOT_PDF.formatted("Amddiffyniad.docx"), NO_LANGUAGE);

        opened.getTranslationRows().getFirst().getValue().setTranslatedDocument(pdf("Amddiffyniad.pdf"));
        List<ListValue<OtherTranslation>> many = new ArrayList<>();
        IntStream.range(0, 25).forEach(index -> many.add(ListValue.<OtherTranslation>builder().id("o" + index)
            .value(new OtherTranslation("Letter " + index, TranslatedInto.ENGLISH, pdf("L" + index + ".pdf")))
            .build()));
        opened.setOtherTranslations(many);
        assertThat(errors(opened)).containsExactly(TOO_MANY);
    }

    private TranslationUpload start(Map<String, Object> clientContext) {
        return events.start(caseReference, EVENT).as(unit).withClientContext(clientContext).startExpectingSuccess()
            .caseData().getTranslation();
    }

    private void submit(TranslationUpload form) {
        events.event(caseReference, EVENT, PCSCase.builder().translation(form).build()).as(unit)
            .submitExpectingSuccess();
    }

    private List<String> errors(TranslationUpload form) {
        return events.event(caseReference, EVENT, PCSCase.builder().translation(form).build()).as(unit)
            .submitExpectingErrors().errors();
    }

    /** XUI's client context for an event started from the translation's task. */
    private static Map<String, Object> fromTask(UUID translation) {
        return Map.of("client_context", Map.of("user_task", Map.of("task_data",
            Map.of("additional_properties", Map.of("messageId", translation.toString())))));
    }

    private Document pdf(String filename) {
        return events.documents().store(filename);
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
            id[0] = pcsCase.getTranslations().getLast().getId();
        });
        return id[0];
    }
}
