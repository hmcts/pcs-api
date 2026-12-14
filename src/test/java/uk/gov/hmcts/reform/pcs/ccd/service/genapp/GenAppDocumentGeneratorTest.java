package uk.gov.hmcts.reform.pcs.ccd.service.genapp;

import uk.gov.hmcts.reform.pcs.ccd.service.workallocation.TranslationWAService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.docassembly.domain.FormPayload;
import uk.gov.hmcts.reform.docassembly.domain.OutputType;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppType;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseNameFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReferenceFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimActivityLogService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentNameService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.document.model.Document;
import uk.gov.hmcts.reform.pcs.document.model.Party;
import uk.gov.hmcts.reform.pcs.document.model.StatementOfTruth;
import uk.gov.hmcts.reform.pcs.document.model.genapp.GenAppFormPayload;
import uk.gov.hmcts.reform.pcs.document.service.DocAssemblyService;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mock.Strictness.LENIENT;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

@ExtendWith(MockitoExtension.class)
class GenAppDocumentGeneratorTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final LocalDate FIXED_CURRENT_DATE = LocalDate.of(2026, 4, 27);
    private static final String CREATED_DOCUMENT_URL = "created document url";

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private PartyService partyService;
    @Mock
    private DocAssemblyService docAssemblyService;
    @Mock
    private AddressMapper addressMapper;
    @Mock
    private AddressFormatter addressFormatter;
    @Mock
    private CaseReferenceFormatter caseReferenceFormatter;
    @Mock
    private CaseNameFormatter caseNameFormatter;
    @Mock(strictness = LENIENT)
    private DocumentNameService documentNameService;
    @Mock
    private DocumentImportService documentImportService;
    @Mock
    private ClaimActivityLogService claimActivityLogService;
    @Mock
    private TranslationWAService translationWAService;
    @Mock
    private ModelMapper modelMapper;
    @Mock
    private Clock ukClock;

    @Mock
    private PcsCaseEntity pcsCaseEntity;
    @Mock
    private ClaimEntity mainClaimEntity;
    @Mock
    private GenAppEntity genAppEntity;
    @Mock
    private StatementOfTruthEntity statementOfTruthEntity;
    @Mock
    private PartyEntity applicantPartyEntity;
    @Captor
    private ArgumentCaptor<FormPayload> formPayloadArgumentCaptor;

    private GenAppDocumentGenerator underTest;

    @BeforeEach
    void setUp() {
        stubUKClock();
        stubCaseData();
        stubDocumentNameService("some modified filename");
        stubDocumentGenerationAndImport();

        when(genAppEntity.getParty()).thenReturn(applicantPartyEntity);
        when(genAppEntity.getStatementOfTruth()).thenReturn(statementOfTruthEntity);

        underTest = new GenAppDocumentGenerator(pcsCaseService, partyService, docAssemblyService, addressMapper,
                                                addressFormatter, caseReferenceFormatter, caseNameFormatter,
                                                documentNameService, documentImportService, claimActivityLogService,
                                                translationWAService,
                                                modelMapper, ukClock);
    }

    private void stubUKClock() {
        when(ukClock.instant()).thenReturn(FIXED_CURRENT_DATE
                                               .atTime(10, 35)
                                               .atZone(UK_ZONE_ID)
                                               .toInstant());

        when(ukClock.getZone()).thenReturn(UK_ZONE_ID);
    }

    private void stubCaseData() {
        when(pcsCaseEntity.getClaims()).thenReturn(List.of(mainClaimEntity));


        ClaimPartyEntity claimantClaimPartyEntity = mock(ClaimPartyEntity.class);
        PartyEntity claimantPartyEntity = mock(PartyEntity.class);
        when(claimantClaimPartyEntity.getRole()).thenReturn(PartyRole.CLAIMANT);
        when(claimantClaimPartyEntity.getParty()).thenReturn(claimantPartyEntity);

        ClaimPartyEntity applicantClaimPartyEntity = mock(ClaimPartyEntity.class);
        applicantPartyEntity = mock(PartyEntity.class);
        UUID applicantPartyId = UUID.randomUUID();

        when(applicantClaimPartyEntity.getRole()).thenReturn(PartyRole.DEFENDANT);
        when(applicantClaimPartyEntity.getParty()).thenReturn(applicantPartyEntity);
        when(applicantPartyEntity.getId()).thenReturn(applicantPartyId);

        when(mainClaimEntity.getClaimParties())
            .thenReturn(List.of(claimantClaimPartyEntity, applicantClaimPartyEntity));
        when(partyService.getPartyEntityByEntityId(applicantPartyId, CASE_REFERENCE)).thenReturn(applicantPartyEntity);

        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
    }

    @Test
    void shouldCallDocAssemblyWithModfiedFilenameAndPdfType() {
        // Given
        String expectedModifiedFilename = "expected modified filename.pdf";
        stubDocumentNameService(expectedModifiedFilename);

        // When
        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        // Then
        ArgumentCaptor<String> filenameCaptor = ArgumentCaptor.forClass(String.class);
        verify(docAssemblyService)
            .generateDocument(any(FormPayload.class), anyString(), eq(OutputType.PDF), filenameCaptor.capture());
        assertThat(filenameCaptor.getValue()).isEqualTo(expectedModifiedFilename);
    }

    @Test
    void shouldSetCaseReferenceInFormPayload() {
        // Given
        String expectedFormattedCaseReference = "formatted case reference";
        when(caseReferenceFormatter.formatCaseReferenceWithDashes(CASE_REFERENCE))
            .thenReturn(expectedFormattedCaseReference);

        // When
        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        // Then
        GenAppFormPayload formPayload = getFormPayload();
        assertThat(formPayload.getCaseReference()).isEqualTo(expectedFormattedCaseReference);
    }

    @Test
    void shouldSetCaseNameInFormPayload() {
        // Given
        String expectedCaseName = "some case name";
        when(caseNameFormatter.formatCaseName(anyList(), anyList())).thenReturn(expectedCaseName);

        // When
        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        // Then
        GenAppFormPayload formPayload = getFormPayload();
        assertThat(formPayload.getCaseName()).isEqualTo(expectedCaseName);
    }

    @Test
    void shouldSetPropertyAddress() {
        // Given
        String expectedPropertyAddress = "formatted property address";
        stubFormattedPropertyAddress(expectedPropertyAddress);

        // When
        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        // Then
        GenAppFormPayload formPayload = getFormPayload();
        assertThat(formPayload.getPropertyAddress()).isEqualTo(expectedPropertyAddress);
    }

    @Test
    void shouldSetSubmittedOnDate() {
        // When
        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        // Then
        GenAppFormPayload formPayload = getFormPayload();
        assertThat(formPayload.getSubmittedOn()).isEqualTo(FIXED_CURRENT_DATE);
    }

    @Test
    void shouldSetIssuedOnDate() {
        // When
        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        // Then
        GenAppFormPayload formPayload = getFormPayload();
        assertThat(formPayload.getIssuedOn()).isEqualTo(FIXED_CURRENT_DATE);
    }

    @Test
    void shouldSetApplicantPartyDetails() {
        // Given
        String partyName = "some party name";
        String emailAddress = "some email address";
        String phoneNumber = "some phone number";

        when(partyService.getPartyName(applicantPartyEntity)).thenReturn(partyName);
        when(applicantPartyEntity.getEmailAddress()).thenReturn(emailAddress);
        when(applicantPartyEntity.getPhoneNumber()).thenReturn(phoneNumber);

        // When
        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        // Then
        GenAppFormPayload formPayload = getFormPayload();
        Party applicantParty = formPayload.getApplicant();
        assertThat(applicantParty.getName()).isEqualTo(partyName);
        assertThat(applicantParty.getEmailAddress()).isEqualTo(emailAddress);
        assertThat(applicantParty.getTelephoneNumber()).isEqualTo(phoneNumber);
    }

    @Test
    void shouldSetApplicantPartyAddressIfKnownAndDifferentToProperty() {
        // Given
        when(applicantPartyEntity.getAddressKnown()).thenReturn(VerticalYesNo.YES);
        when(applicantPartyEntity.getAddressSameAsProperty()).thenReturn(VerticalYesNo.NO);

        stubFormattedPropertyAddress("some property address");

        String formattedApplicantAddress = "formatted applicant address";
        stubFormattedApplicantAddress(formattedApplicantAddress);

        // When
        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        // Then
        GenAppFormPayload formPayload = getFormPayload();
        Party applicantParty = formPayload.getApplicant();
        assertThat(applicantParty.getCorrespondenceAddress()).isEqualTo(formattedApplicantAddress);
    }

    @Test
    void shouldSetApplicantPartyAddressIfKnownAndSameAsPropertyAddress() {
        // Given
        when(applicantPartyEntity.getAddressKnown()).thenReturn(VerticalYesNo.YES);
        when(applicantPartyEntity.getAddressSameAsProperty()).thenReturn(VerticalYesNo.YES);

        String formattedPropertyAddress = "formatted property address";
        stubFormattedPropertyAddress(formattedPropertyAddress);

        // When
        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        // Then
        GenAppFormPayload formPayload = getFormPayload();
        Party applicantParty = formPayload.getApplicant();
        assertThat(applicantParty.getCorrespondenceAddress()).isEqualTo(formattedPropertyAddress);
    }

    @Test
    void shouldSetApplicantPartyAddressAsNullIfNotKnown() {
        // Given
        when(applicantPartyEntity.getAddressKnown()).thenReturn(VerticalYesNo.NO);

        // When
        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        // Then
        GenAppFormPayload formPayload = getFormPayload();
        Party applicantParty = formPayload.getApplicant();
        assertThat(applicantParty.getCorrespondenceAddress()).isNull();
    }

    @Test
    void shouldSetApplicationType() {
        // Given
        GenAppType expectedApplicationType = GenAppType.ADJOURN;
        when(genAppEntity.getType()).thenReturn(expectedApplicationType);

        // When
        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        // Then
        GenAppFormPayload formPayload = getFormPayload();
        assertThat(formPayload.getApplicationType()).isEqualTo(expectedApplicationType);
    }

    @ParameterizedTest
    @EnumSource(VerticalYesNo.class)
    void shouldSetWithin14DaysFlag(VerticalYesNo isWithin14Days) {
        // Given
        when(genAppEntity.getWithin14Days()).thenReturn(isWithin14Days);

        // When
        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        // Then
        GenAppFormPayload formPayload = getFormPayload();
        assertThat(formPayload.getWithin14Days()).isEqualTo(isWithin14Days);
    }

    @Test
    void shouldSetOrderWanted() {
        // Given
        String expectedOrderWanted = "some order";
        when(genAppEntity.getWhatOrderWanted()).thenReturn(expectedOrderWanted);

        // When
        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        // Then
        GenAppFormPayload formPayload = getFormPayload();
        assertThat(formPayload.getWhatOrderWanted()).isEqualTo(expectedOrderWanted);
        assertThat(formPayload.getDraftOrderWording()).isNull();
    }

    @Test
    void sendsDraftOrderFormattingToDocmosisWithoutExternalImages() {
        String draftOrder = "<ol><li><strong>Costs reserved.</strong></li><li><u>Hearing adjourned.</u></li></ol>";
        when(genAppEntity.getDraftOrderWording()).thenReturn(
            draftOrder + "<img src=\"https://example.com/image.png\">");

        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        assertThat(getFormPayload().getDraftOrderWording()).isEqualTo(draftOrder);
    }

    @ParameterizedTest
    @EnumSource(VerticalYesNo.class)
    void shouldSetOtherPartiesAgreedFlag(VerticalYesNo otherPartiesAgreed) {
        // Given
        when(genAppEntity.getOtherPartiesAgreed()).thenReturn(otherPartiesAgreed);

        // When
        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        // Then
        GenAppFormPayload formPayload = getFormPayload();
        assertThat(formPayload.getOtherPartiesAgreed()).isEqualTo(otherPartiesAgreed);
    }

    @ParameterizedTest
    @EnumSource(VerticalYesNo.class)
    void shouldSetWithoutNoticeFlag(VerticalYesNo isWithoutNotice) {
        // Given
        when(genAppEntity.getWithoutNotice()).thenReturn(isWithoutNotice);

        // When
        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        // Then
        GenAppFormPayload formPayload = getFormPayload();
        assertThat(formPayload.getWithoutNotice()).isEqualTo(isWithoutNotice);
    }

    @Test
    void shouldSetWithoutNoticeReason() {
        // Given
        String expectedWithoutNoticeReason = "some reason";
        when(genAppEntity.getWithoutNoticeReason()).thenReturn(expectedWithoutNoticeReason);

        // When
        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        // Then
        GenAppFormPayload formPayload = getFormPayload();
        assertThat(formPayload.getWithoutNoticeReason()).isEqualTo(expectedWithoutNoticeReason);
    }

    @Test
    void shouldSetSupportingDocumentsFromGenAppEntity() {
        // Given
        when(genAppEntity.getDocumentsUploaded()).thenReturn(VerticalYesNo.YES);

        String filename1 = "filename1";
        String filename2 = "filename2";
        DocumentEntity documentEntity1 = createDocumentEntity(filename1);
        DocumentEntity documentEntity2 = createDocumentEntity(filename2);
        when(genAppEntity.getDocuments()).thenReturn(List.of(documentEntity1, documentEntity2));

        // When
        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        // Then
        GenAppFormPayload formPayload = getFormPayload();
        assertThat(formPayload.getDocumentUploadWanted()).isEqualTo(VerticalYesNo.YES);
        assertThat(formPayload.getUploadedDocuments())
            .extracting(Document::getFilename)
            .containsExactly(filename1, filename2);
    }

    @Test
    void shouldSetStatementOfTruth() {
        // Given
        String expectedSotFullName = "some full name";
        when(statementOfTruthEntity.getFullName()).thenReturn(expectedSotFullName);

        // When
        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        // Then
        GenAppFormPayload formPayload = getFormPayload();
        StatementOfTruth statementOfTruth = formPayload.getStatementOfTruth();
        assertThat(statementOfTruth.getSubmittedOn()).isEqualTo(FIXED_CURRENT_DATE);
        assertThat(statementOfTruth.getFullName()).isEqualTo(expectedSotFullName);
    }

    @Test
    void shouldImportGeneratedDocument() {
        // Given
        DocumentEntity documentEntity = mock(DocumentEntity.class);
        when(documentImportService
                 .addDocumentToCase(CASE_REFERENCE, CREATED_DOCUMENT_URL, CaseFileCategory.APPLICATIONS))
            .thenReturn(documentEntity);

        // When
        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        // Then
        verify(documentImportService)
            .addDocumentToCase(CASE_REFERENCE, CREATED_DOCUMENT_URL, CaseFileCategory.APPLICATIONS);
        verify(genAppEntity).setSubmissionDocument(documentEntity);
        verify(documentEntity).setType(DocumentType.GENERAL_APPLICATION);
        verify(documentEntity).setGeneralApplication(genAppEntity);
        verify(claimActivityLogService).logGenerationSuccess(pcsCaseEntity, applicantPartyEntity);
    }

    @Test
    void shouldLogDocumentsCreatedAfterSubmissionDocumentIsAttached() {
        DocumentEntity documentEntity = mock(DocumentEntity.class);
        when(documentImportService
                 .addDocumentToCase(CASE_REFERENCE, CREATED_DOCUMENT_URL, CaseFileCategory.APPLICATIONS))
            .thenReturn(documentEntity);

        underTest.createSubmissionDocument(CASE_REFERENCE, genAppEntity);

        verify(pcsCaseService, atLeastOnce()).loadCase(CASE_REFERENCE);
        verify(claimActivityLogService).logGenerationSuccess(pcsCaseEntity, applicantPartyEntity);
    }

    private void stubFormattedPropertyAddress(String expectedPropertyAddress) {
        AddressEntity propertyAddressEntity = mock(AddressEntity.class);
        AddressUK propertyAddressUK = mock(AddressUK.class);
        when(pcsCaseEntity.getPropertyAddress()).thenReturn(propertyAddressEntity);
        when(addressMapper.toAddressUK(propertyAddressEntity)).thenReturn(propertyAddressUK);
        when(addressFormatter.formatFullAddress(propertyAddressUK, "\n"))
            .thenReturn(expectedPropertyAddress);
    }

    private void stubFormattedApplicantAddress(String formattedApplicantAddress) {
        AddressEntity applicantAddressEntity = mock(AddressEntity.class);
        AddressUK applicantAddressUK = mock(AddressUK.class);
        when(applicantPartyEntity.getAddress()).thenReturn(applicantAddressEntity);
        when(addressMapper.toAddressUK(applicantAddressEntity)).thenReturn(applicantAddressUK);
        when(addressFormatter.formatFullAddress(applicantAddressUK, "\n"))
            .thenReturn(formattedApplicantAddress);
    }

    private void stubDocumentNameService(String modifiedFilename) {
        when(documentNameService.expectedGenAppFilename(any(GenAppEntity.class), any(ClaimEntity.class)))
            .thenReturn(modifiedFilename);
    }

    private void stubDocumentGenerationAndImport() {
        when(docAssemblyService.generateDocument(any(FormPayload.class), anyString(), eq(OutputType.PDF), anyString()))
            .thenReturn(CREATED_DOCUMENT_URL);

        DocumentEntity documentEntity = mock(DocumentEntity.class);
        when(documentImportService
                 .addDocumentToCase(CASE_REFERENCE, CREATED_DOCUMENT_URL, CaseFileCategory.APPLICATIONS))
            .thenReturn(documentEntity);
    }

    private static DocumentEntity createDocumentEntity(String filename) {
        DocumentEntity documentEntity = mock(DocumentEntity.class);
        when(documentEntity.getFileName()).thenReturn(filename);
        return documentEntity;
    }

    private GenAppFormPayload getFormPayload() {
        verify(docAssemblyService)
            .generateDocument(formPayloadArgumentCaptor.capture(), anyString(), any(OutputType.class), anyString());

        FormPayload formPayload = formPayloadArgumentCaptor.getValue();
        assertThat(formPayload).isInstanceOf(GenAppFormPayload.class);

        return (GenAppFormPayload) formPayload;
    }
}
