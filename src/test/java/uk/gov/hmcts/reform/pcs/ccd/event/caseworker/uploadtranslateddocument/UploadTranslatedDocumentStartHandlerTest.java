package uk.gov.hmcts.reform.pcs.ccd.event.caseworker.uploadtranslateddocument;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.translateddocument.TranslationRelatesToListService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.exception.CaseAccessException;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.UPLOAD_TRANSLATED_DOCUMENT;

@ExtendWith(MockitoExtension.class)
class UploadTranslatedDocumentStartHandlerTest {

    private static final long CASE_REFERENCE = 1234L;

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private TranslationRelatesToListService translationRelatesToListService;
    @Mock
    private FeatureToggleService featureToggleService;

    @InjectMocks
    private UploadTranslatedDocumentStartHandler underTest;

    @Test
    void shouldPopulateRelatesToOptions() {
        PcsCaseEntity pcsCaseEntity = mock(PcsCaseEntity.class);
        when(featureToggleService.isEnabled(UPLOAD_TRANSLATED_DOCUMENT)).thenReturn(true);
        DynamicStringList relatesTo = DynamicStringList.builder().listItems(List.of()).build();
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(translationRelatesToListService.buildRelatesToList(pcsCaseEntity)).thenReturn(relatesTo);

        PCSCase result = underTest.start(new EventPayload<>(CASE_REFERENCE, PCSCase.builder().build(), null));

        assertThat(result.getTranslatedDocumentDetails().getRelatesTo()).isSameAs(relatesTo);
        assertThat(result.getTranslatedDocumentDetails().getOtherDocumentType()).isNull();
    }

    @Test
    void shouldRefuseToStartWhenFlagOff() {
        when(featureToggleService.isEnabled(UPLOAD_TRANSLATED_DOCUMENT)).thenReturn(false);
        EventPayload<PCSCase, State> payload = new EventPayload<>(CASE_REFERENCE, PCSCase.builder().build(), null);

        assertThatThrownBy(() -> underTest.start(payload))
            .isInstanceOf(CaseAccessException.class)
            .hasMessage("Uploading a translated document is not available");
        verifyNoInteractions(pcsCaseService, translationRelatesToListService);
    }
}
