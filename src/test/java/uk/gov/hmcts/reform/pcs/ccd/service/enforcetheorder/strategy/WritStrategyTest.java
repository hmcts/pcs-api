package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.strategy;

import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.PaymentsStatementDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.PaymentsStatementDocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.writ.NameAndAddressForEviction;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.writ.RawWritDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.writ.WritDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WritEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.StatementOfTruthService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentService;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.mapper.WritDetailsMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WritStrategyTest {

    @Mock
    private WritDetailsMapper writDetailsMapper;
    @Mock
    StatementOfTruthService statementOfTruthService;
    @Mock
    private DocumentService documentService;

    @InjectMocks
    private WritStrategy underTest;

    private EnforcementOrder enforcementOrder;
    private EnforcementApplicationEntity enforcementOrderEntity;
    private WritEntity writEntity;

    @BeforeEach
    void setUp() {
        StatementOfTruthDetails statementOfTruthDetails = new StatementOfTruthDetails();
        WritDetails writDetails = WritDetails.builder()
                .nameAndAddressForEviction(NameAndAddressForEviction.builder()
                        .correctNameAndAddress(VerticalYesNo.YES)
                        .build())
                .showChangeNameAddressPage(YesOrNo.NO)
                .hasHiredHighCourtEnforcementOfficer(VerticalYesNo.YES)
                .hceoDetails("Enforcement")
                .hasClaimTransferredToHighCourt(YesOrNo.YES)
                .build();
        enforcementOrder = EnforcementOrder.builder()
                .writDetails(writDetails)
                .rawWritDetails(RawWritDetails.builder()
                        .writStatementOfTruth(statementOfTruthDetails)
                        .build())
                .build();
        enforcementOrderEntity = new EnforcementApplicationEntity();
        writEntity = new WritEntity();

        // Given
        when(writDetailsMapper.toEntity(enforcementOrder, enforcementOrderEntity)).thenReturn(writEntity);
    }

    @Test
    void shouldProcessWritDetailsSuccessfully() {
        // Given
        when(writDetailsMapper.toEntity(enforcementOrder, enforcementOrderEntity)).thenReturn(writEntity);
        // When
        underTest.process(enforcementOrderEntity, enforcementOrder);

        // Then
        verify(writDetailsMapper).toEntity(enforcementOrder, enforcementOrderEntity);
        assertThat(enforcementOrderEntity.getWritDetails()).isSameAs(writEntity);
    }

    @Test
    void shouldProcessStatementOfTruth() {
        // Given & When
        underTest.process(enforcementOrderEntity, enforcementOrder);

        // Then
        verify(writDetailsMapper).toEntity(enforcementOrder, enforcementOrderEntity);
        verify(statementOfTruthService).processStatementOfTruth(
                enforcementOrder.getRawWritDetails().getWritStatementOfTruth(), enforcementOrderEntity);
    }

    @Test
    void shouldCreateAndAttachPaymentsStatementDocuments() {
        // Given
        List<ListValue<PaymentsStatementDocument>> documents = List.of(
            ListValue.<PaymentsStatementDocument>builder()
                .id("1")
                .value(PaymentsStatementDocument.builder()
                           .documentType(PaymentsStatementDocumentType.RENT_STATEMENT)
                           .build())
                .build());
        enforcementOrder.setWritUploadedDocuments(documents);
        PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();
        enforcementOrderEntity.setPcsCase(pcsCaseEntity);
        // DocumentService links each document to the case before saving it
        DocumentEntity documentEntity = DocumentEntity.builder().pcsCase(pcsCaseEntity).build();
        when(documentService.createPaymentsStatementDocuments(documents, pcsCaseEntity))
            .thenReturn(List.of(documentEntity));

        // When
        underTest.process(enforcementOrderEntity, enforcementOrder);

        // Then
        verify(documentService).createPaymentsStatementDocuments(documents, pcsCaseEntity);
        assertThat(enforcementOrderEntity.getDocuments()).containsExactly(documentEntity);
        assertThat(documentEntity.getEnfApplication()).isSameAs(enforcementOrderEntity);
        assertThat(documentEntity.getPcsCase()).isSameAs(pcsCaseEntity);
    }

    @ParameterizedTest
    @NullAndEmptySource
    void shouldAttachNoDocumentsWhenNoPaymentsStatementDocumentsUploaded(
        List<ListValue<PaymentsStatementDocument>> documents) {
        // Given
        enforcementOrder.setWritUploadedDocuments(documents);
        PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();
        enforcementOrderEntity.setPcsCase(pcsCaseEntity);
        when(documentService.createPaymentsStatementDocuments(documents, pcsCaseEntity)).thenReturn(List.of());

        // When
        underTest.process(enforcementOrderEntity, enforcementOrder);

        // Then
        verify(documentService).createPaymentsStatementDocuments(documents, pcsCaseEntity);
        assertThat(enforcementOrderEntity.getDocuments()).isEmpty();
    }
}
