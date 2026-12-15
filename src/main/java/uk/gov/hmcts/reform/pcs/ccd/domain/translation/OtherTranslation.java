package uk.gov.hmcts.reform.pcs.ccd.domain.translation;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.Document;

/** A translation of something not on the case: what it is, its language and the translated document. */
@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OtherTranslation {

    @CCD(label = "What is the document?", hint = "For example, a letter from the landlord", max = 75,
        searchable = false)
    private String description;

    @CCD(label = "Which language is the translation in?", searchable = false)
    private TranslatedInto language;

    @CCD(label = "Upload the translated document (PDF)", searchable = false)
    private Document translatedDocument;
}
