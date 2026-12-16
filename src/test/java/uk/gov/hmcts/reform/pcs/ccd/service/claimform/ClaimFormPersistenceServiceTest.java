package uk.gov.hmcts.reform.pcs.ccd.service.claimform;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import com.fasterxml.jackson.databind.ObjectMapper;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentStatement;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.PrivateLandlordDiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimEligibility;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPeriodEntry;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.citizenclaim.CitizenClaimSubmissionEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.citizenclaim.CitizenClaimSubmissionRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimApplicableAnswers;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.document.model.claimform.ClaimFormPayload;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClaimFormPersistenceServiceTest {

    private static final long CASE_REFERENCE = 1234567812345678L;
    private static final String DM_STORE_URL = "https://dm-store/xyz";
    private static final String RENT_URL = "https://dm-store/rent";
    private static final UUID CLAIM_ID = UUID.randomUUID();

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private ClaimFormPayloadBuilder payloadBuilder;
    @Mock
    private DocumentImportService documentImportService;
    @Mock
    private ClaimActivityLogService claimActivityLogService;

    @Mock
    private CitizenClaimSubmissionRepository submissionRepository;
    @Mock
    private DocumentRepository documentRepository;
    @Spy
    private RentStatementBuilder rentStatementBuilder = new RentStatementBuilder();
    @Spy
    private ObjectMapper objectMapper = new JacksonConfiguration().draftCaseDataObjectMapper();
    @Spy
    private CitizenPossessionClaimApplicableAnswers applicableAnswers =
        new CitizenPossessionClaimApplicableAnswers(new JacksonConfiguration().draftCaseDataObjectMapper());

    private ClaimFormPersistenceService underTest;

    @BeforeEach
    void setUp() {
        underTest = service(true);
    }

    private ClaimFormPersistenceService service(boolean welshRentStatementEnabled) {
        return new ClaimFormPersistenceService(pcsCaseService, payloadBuilder, documentImportService,
            claimActivityLogService, submissionRepository, rentStatementBuilder, documentRepository, objectMapper,
            applicableAnswers, welshRentStatementEnabled);
    }

    @Test
    void buildsPayloadWhenNotAttached() {
        ClaimEntity claim = mock(ClaimEntity.class);
        PcsCaseEntity loaded = mock(PcsCaseEntity.class);
        ClaimFormPayload payload = ClaimFormPayload.builder().build();
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(loaded);
        when(loaded.getClaims()).thenReturn(List.of(claim));
        when(claim.getClaimFormDocument()).thenReturn(null);
        when(payloadBuilder.build(loaded)).thenReturn(payload);

        assertThat(underTest.buildPayloadIfNotAttached(CASE_REFERENCE)).contains(payload);
    }

    @Test
    void returnsEmptyAndDoesNotBuildWhenAlreadyAttached() {
        ClaimEntity claim = mock(ClaimEntity.class);
        PcsCaseEntity loaded = mock(PcsCaseEntity.class);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(loaded);
        when(loaded.getClaims()).thenReturn(List.of(claim));
        when(claim.getClaimFormDocument()).thenReturn(DocumentEntity.builder().build());

        assertThat(underTest.buildPayloadIfNotAttached(CASE_REFERENCE)).isEmpty();
        verifyNoInteractions(payloadBuilder);
    }

    @Test
    void attachStoresTypesLinksDocumentAndLogsSuccess() {
        ClaimEntity claim = mock(ClaimEntity.class);
        PcsCaseEntity loaded = mock(PcsCaseEntity.class);
        DocumentEntity document = DocumentEntity.builder().build();
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(loaded);
        when(loaded.getClaims()).thenReturn(List.of(claim));
        when(claim.getClaimFormDocument()).thenReturn(null);
        when(documentImportService.addDocumentToCase(
            CASE_REFERENCE, DM_STORE_URL, CaseFileCategory.STATEMENTS_OF_CASE)).thenReturn(document);

        underTest.attach(CASE_REFERENCE, DM_STORE_URL);

        assertThat(document.getType()).isEqualTo(DocumentType.CLAIM);
        verify(claim).setClaimFormDocument(document);
        verify(claimActivityLogService).logGenerationSuccess(CASE_REFERENCE);
    }

    @Test
    void attachSkipsWhenAlreadyAttached() {
        ClaimEntity claim = mock(ClaimEntity.class);
        PcsCaseEntity loaded = mock(PcsCaseEntity.class);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(loaded);
        when(loaded.getClaims()).thenReturn(List.of(claim));
        when(claim.getClaimFormDocument()).thenReturn(DocumentEntity.builder().build());

        assertThat(underTest.attach(CASE_REFERENCE, DM_STORE_URL)).isFalse();

        verify(claim, never()).setClaimFormDocument(any());
        verifyNoInteractions(documentImportService, claimActivityLogService);
    }

    @Test
    void attachWithRentStatementAddsItAsARentStatementClaimDocumentInTheSameCall() {
        ClaimEntity claim = mock(ClaimEntity.class);
        PcsCaseEntity loaded = mock(PcsCaseEntity.class);
        DocumentEntity claimForm = DocumentEntity.builder().build();
        DocumentEntity rentStatement = DocumentEntity.builder().build();
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(loaded);
        when(loaded.getClaims()).thenReturn(List.of(claim));
        when(claim.getClaimFormDocument()).thenReturn(null);
        when(documentImportService.addDocumentToCase(
            CASE_REFERENCE, DM_STORE_URL, CaseFileCategory.STATEMENTS_OF_CASE)).thenReturn(claimForm);
        when(documentImportService.addDocumentToCase(
            CASE_REFERENCE, RENT_URL, CaseFileCategory.PROPERTY_DOCUMENTS)).thenReturn(rentStatement);
        when(documentRepository.save(rentStatement)).thenReturn(rentStatement);

        assertThat(underTest.attach(CASE_REFERENCE, DM_STORE_URL, RENT_URL)).isTrue();

        assertThat(claimForm.getType()).isEqualTo(DocumentType.CLAIM);
        assertThat(rentStatement.getType()).isEqualTo(DocumentType.RENT_STATEMENT);
        assertThat(rentStatement.getClaim()).isSameAs(claim);
        verify(claim).setClaimFormDocument(claimForm);
        verify(claim).addClaimDocuments(List.of(rentStatement));
        verify(claimActivityLogService).logGenerationSuccess(CASE_REFERENCE);
    }

    @Test
    void attachWithRentStatementSkipsBothWhenTheClaimFormIsAlreadyAttached() {
        ClaimEntity claim = mock(ClaimEntity.class);
        PcsCaseEntity loaded = mock(PcsCaseEntity.class);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(loaded);
        when(loaded.getClaims()).thenReturn(List.of(claim));
        when(claim.getClaimFormDocument()).thenReturn(DocumentEntity.builder().build());

        assertThat(underTest.attach(CASE_REFERENCE, DM_STORE_URL, RENT_URL)).isFalse();

        verifyNoInteractions(documentImportService, claimActivityLogService);
    }

    @Test
    void buildsTheRentStatementOfACitizenClaimWithACreatedStatement() throws Exception {
        ClaimEntity claim = citizenClaim();
        CitizenClaimSubmissionEntity stored = submission(claim,
            withRentHistory(englandClaim(true), RentArrearsProofType.TABLE, rows()));
        when(submissionRepository.findByClaimId(CLAIM_ID)).thenReturn(Optional.of(stored));

        var payload = underTest.buildRentStatementPayload(CASE_REFERENCE);

        assertThat(payload).hasValueSatisfying(statement -> {
            assertThat(statement.getTotalArrears()).isEqualTo("£950.00");
            assertThat(statement.getRentStatementRows()).hasSize(1);
        });
    }

    @ParameterizedTest
    @CsvSource({
        "WELSH,true,true", "ENGLISH_AND_WELSH,true,true", "ENGLISH,true,false",
        "WELSH,false,false", "ENGLISH_AND_WELSH,false,false", "ENGLISH,false,false"})
    void writesTheRentStatementInWelshOnlyForAWelshClaimWithTheWelshTemplateOn(
        LanguageUsed language, boolean flag, boolean welsh) throws Exception {
        ClaimEntity claim = citizenClaim();
        CitizenClaimSubmissionEntity stored = submission(claim,
            withRentHistory(englandClaim(true), RentArrearsProofType.TABLE, rows()));
        when(claim.getLanguageUsed()).thenReturn(language);
        when(submissionRepository.findByClaimId(CLAIM_ID)).thenReturn(Optional.of(stored));

        assertThat(service(flag).buildRentStatementPayload(CASE_REFERENCE)).hasValueSatisfying(statement -> {
            assertThat(statement.isWelsh()).isEqualTo(welsh);
            // the dates follow the same decision as the template
            assertThat(statement.getRentStatementRows().getFirst().getDateDue())
                .isEqualTo(welsh ? "1 Mehefin 2026" : "1 June 2026");
        });
    }

    @Test
    void buildsTheRentStatementInEnglishWhenEnglishIsForced() throws Exception {
        ClaimEntity claim = citizenClaim();
        CitizenClaimSubmissionEntity stored = submission(claim,
            withRentHistory(englandClaim(true), RentArrearsProofType.TABLE, rows()));
        when(claim.getLanguageUsed()).thenReturn(LanguageUsed.WELSH);
        when(submissionRepository.findByClaimId(CLAIM_ID)).thenReturn(Optional.of(stored));

        assertThat(service(true).buildRentStatementPayload(CASE_REFERENCE, true)).hasValueSatisfying(statement -> {
            assertThat(statement.isWelsh()).isFalse();
            assertThat(statement.getRentStatementRows().getFirst().getDateDue()).isEqualTo("1 June 2026");
        });
    }

    @Test
    void buildsNoRentStatementWhenTheProofIsAnUpload() throws Exception {
        ClaimEntity claim = citizenClaim();
        // a citizen who switched from creating a statement to uploading one still has the rows stored
        CitizenClaimSubmissionEntity stored = submission(claim,
            withRentHistory(englandClaim(true), RentArrearsProofType.UPLOAD_STATEMENT, rows()));
        when(submissionRepository.findByClaimId(CLAIM_ID)).thenReturn(Optional.of(stored));

        assertThat(underTest.buildRentStatementPayload(CASE_REFERENCE)).isEmpty();
    }

    @Test
    void buildsNoRentStatementWhenTheRentArrearsGroundWasRemovedAfterTheTableWasBuilt() throws Exception {
        ClaimEntity claim = citizenClaim();
        CitizenClaimSubmissionEntity stored = submission(claim,
            withRentHistory(englandClaim(false), RentArrearsProofType.TABLE, rows()));
        when(submissionRepository.findByClaimId(CLAIM_ID)).thenReturn(Optional.of(stored));

        assertThat(underTest.buildRentStatementPayload(CASE_REFERENCE)).isEmpty();
    }

    @Test
    void buildsNoRentStatementWhenTheCreatedStatementHasNoRows() throws Exception {
        ClaimEntity claim = citizenClaim();
        CitizenClaimSubmissionEntity stored = submission(claim,
            withRentHistory(englandClaim(true), RentArrearsProofType.TABLE, List.of()));
        when(submissionRepository.findByClaimId(CLAIM_ID)).thenReturn(Optional.of(stored));

        assertThat(underTest.buildRentStatementPayload(CASE_REFERENCE)).isEmpty();
    }

    @Test
    void buildsNoRentStatementForAClaimThatIsNotACitizenClaim() {
        ClaimEntity claim = mock(ClaimEntity.class);
        PcsCaseEntity loaded = mock(PcsCaseEntity.class);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(loaded);
        when(loaded.getClaims()).thenReturn(List.of(claim));
        when(claim.isCitizenClaim()).thenReturn(false);

        assertThat(underTest.buildRentStatementPayload(CASE_REFERENCE)).isEmpty();
        verifyNoInteractions(submissionRepository);
    }

    @Test
    void buildsNoRentStatementWithoutAStoredSubmission() {
        citizenClaim();
        when(submissionRepository.findByClaimId(CLAIM_ID)).thenReturn(Optional.empty());

        assertThat(underTest.buildRentStatementPayload(CASE_REFERENCE)).isEmpty();
    }

    private ClaimEntity citizenClaim() {
        ClaimEntity claim = mock(ClaimEntity.class);
        PcsCaseEntity loaded = mock(PcsCaseEntity.class);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(loaded);
        when(loaded.getClaims()).thenReturn(List.of(claim));
        when(claim.isCitizenClaim()).thenReturn(true);
        when(claim.getId()).thenReturn(CLAIM_ID);
        return claim;
    }

    private CitizenClaimSubmissionEntity submission(ClaimEntity claim, CitizenPossessionClaim submitted)
        throws Exception {
        return CitizenClaimSubmissionEntity.builder().claim(claim)
            .submittedClaim(objectMapper.writeValueAsString(submitted)).build();
    }

    /** An England claim on an excluded tenancy, which claims rent arrears only when it chose that ground. */
    private static CitizenPossessionClaim.CitizenPossessionClaimBuilder englandClaim(
        boolean withRentArrearsGround) {
        CitizenPossessionClaim.CitizenPossessionClaimBuilder claim = CitizenPossessionClaim.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder().privateLandlordTypeOfTenancyLicence(
                PrivateLandlordTenancyLicenceType.EXCLUDED_TENANCY).build());
        if (withRentArrearsGround) {
            claim.introductoryDemotedOrOtherGroundsForPossession(IntroductoryDemotedOtherGroundsForPossession.builder()
                .hasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.YES)
                .introductoryDemotedOrOtherGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS))
                .build());
        }
        return claim;
    }

    private static CitizenPossessionClaim withRentHistory(
        CitizenPossessionClaim.CitizenPossessionClaimBuilder claim, RentArrearsProofType proofType,
        List<ListValue<CitizenClaimRentPeriodEntry>> rows) {
        return claim
            .rentArrears(RentArrearsSection.builder().proofType(proofType).build())
            .rentStatement(CitizenClaimRentStatement.builder().rentHistoryTable(rows).build())
            .build();
    }

    private static List<ListValue<CitizenClaimRentPeriodEntry>> rows() {
        return List.of(ListValue.<CitizenClaimRentPeriodEntry>builder().id("1").value(
            CitizenClaimRentPeriodEntry.builder()
                .periodStart(LocalDate.of(2026, 6, 1))
                .dateDue(LocalDate.of(2026, 6, 1))
                .amountDue(new BigDecimal("1000.00"))
                .datePaid(LocalDate.of(2026, 6, 5))
                .amountPaid(new BigDecimal("50.00"))
                .build()).build());
    }

    @ParameterizedTest
    @CsvSource({"WALES,true", "ENGLAND,false"})
    void appliesTheCasesCountryBeforeReducingTheSubmittedClaim(LegislativeCountry country, boolean statement)
        throws Exception {
        ClaimEntity claim = citizenClaim();
        PcsCaseEntity loaded = pcsCaseService.loadCase(CASE_REFERENCE);
        when(loaded.getLegislativeCountry()).thenReturn(country);
        // the submitted eligibility says England whatever the case's country is
        CitizenPossessionClaim submitted = withRentHistory(CitizenPossessionClaim.builder()
            .eligibility(CitizenClaimEligibility.builder().legislativeCountry(LegislativeCountry.ENGLAND).build())
            .occupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
                .occupationLicenceTypeWales(OccupationLicenceTypeWales.STANDARD_CONTRACT).build())
            .groundsForPossessionWales(GroundsForPossessionWales.builder()
                .privateLandlordDiscretionaryGrounds(Set.of(PrivateLandlordDiscretionaryGroundWales.RENT_ARREARS_S157))
                .build()),
            RentArrearsProofType.TABLE, rows());
        String stored = objectMapper.writeValueAsString(submitted);
        when(submissionRepository.findByClaimId(CLAIM_ID)).thenReturn(Optional.of(
            CitizenClaimSubmissionEntity.builder().claim(claim).submittedClaim(stored).build()));

        assertThat(underTest.buildRentStatementPayload(CASE_REFERENCE).isPresent()).isEqualTo(statement);
    }

    @Test
    void keepsTheSubmittedCountryWhenTheCaseHasNone() throws Exception {
        ClaimEntity claim = citizenClaim();
        CitizenClaimSubmissionEntity stored = submission(claim,
            withRentHistory(englandClaim(true), RentArrearsProofType.TABLE, rows()));
        when(submissionRepository.findByClaimId(CLAIM_ID)).thenReturn(Optional.of(stored));

        assertThat(underTest.buildRentStatementPayload(CASE_REFERENCE)).isPresent();
    }

}
