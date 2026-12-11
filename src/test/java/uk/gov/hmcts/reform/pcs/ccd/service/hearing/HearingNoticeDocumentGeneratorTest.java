package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.docassembly.domain.OutputType;
import uk.gov.hmcts.reform.pcs.document.model.hearingnotice.HearingNoticePayload;
import uk.gov.hmcts.reform.pcs.document.model.hearingnotice.HmcHearingNoticePayload;
import uk.gov.hmcts.reform.pcs.document.service.DocAssemblyService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HearingNoticeDocumentGeneratorTest {

    @Mock
    private DocAssemblyService docAssemblyService;

    @InjectMocks
    private HearingNoticeDocumentGenerator underTest;

    @Test
    void shouldGenerateTheNoticeAsAPdfWithTheGivenFilename() {
        HearingNoticePayload payload = HearingNoticePayload.builder().build();
        when(docAssemblyService.generateDocument(payload, HearingNoticeDocumentGenerator.TEMPLATE_ID,
            OutputType.PDF, "Notice of hearing 1 - Defendant 1")).thenReturn("document url");

        assertThat(underTest.generate(new HearingNoticeRenderContext(null, payload,
            "Notice of hearing 1 - Defendant 1", HearingNoticeDocumentGenerator.TEMPLATE_ID, null)))
            .isEqualTo("document url");
    }

    @Test
    void shouldGenerateTheHmcNoticeFromTheTemplateInItsContext() {
        HmcHearingNoticePayload payload = HmcHearingNoticePayload.builder().build();
        when(docAssemblyService.generateDocument(payload, HearingNoticeDocumentGenerator.HMC_WELSH_TEMPLATE_ID,
            OutputType.PDF, "Hearing Notice 1 Welsh - Defendant 1")).thenReturn("document url");

        assertThat(underTest.generate(new HmcHearingNoticeRenderContext(null, payload,
            HearingNoticeDocumentGenerator.HMC_WELSH_TEMPLATE_ID, "Hearing Notice 1 Welsh - Defendant 1", 1)))
            .isEqualTo("document url");
    }
}
