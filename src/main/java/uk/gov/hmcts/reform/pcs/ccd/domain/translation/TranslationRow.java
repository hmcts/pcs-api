package uk.gov.hmcts.reform.pcs.ccd.domain.translation;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.Document;

/**
 * A document waiting for translation, as the Upload translations event lists it: what it is, its source to download,
 * and the translation to upload, if the user has it. The collection item's id is the translation's.
 */
@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TranslationRow {

    @CCD(label = "Document", searchable = false)
    private String details;

    @CCD(label = "Document to translate", searchable = false)
    private Document source;

    @CCD(label = "Upload the translated document (PDF)", searchable = false)
    private Document translatedDocument;
}
