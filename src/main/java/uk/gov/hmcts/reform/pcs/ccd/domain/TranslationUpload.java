package uk.gov.hmcts.reform.pcs.ccd.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.DynamicList;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.InternalTabAccess;
import uk.gov.hmcts.reform.pcs.ccd.domain.translation.OtherTranslation;
import uk.gov.hmcts.reform.pcs.ccd.domain.translation.TranslationRow;

import java.util.List;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.Label;

/** The fields of the upload translation event, and the Translations tab. */
@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TranslationUpload {

    /** The pending translation whose task the upload was started from, if it was. */
    @CCD(searchable = false)
    private String translationTaskId;

    @CCD(label = "Document you have translated", searchable = false)
    private String translationDocumentName;

    @CCD(label = "Which document have you translated?", searchable = false)
    private DynamicList translationList;

    @CCD(label = "Upload the translation", searchable = false)
    private Document translationUpload;

    @CCD(label = "Documents waiting for translation", searchable = false)
    private List<ListValue<TranslationRow>> translationRows;

    @CCD(label = "Translations of something not listed", max = 25, searchable = false)
    private List<ListValue<OtherTranslation>> otherTranslations;

    @CCD(searchable = false, access = {InternalTabAccess.class})
    private String translationsMarkdown;

    @CCD(
        label = "${translationsMarkdown}",
        typeOverride = Label,
        searchable = false,
        access = {InternalTabAccess.class}
    )
    private String translationsMarkdownLabel;
}
