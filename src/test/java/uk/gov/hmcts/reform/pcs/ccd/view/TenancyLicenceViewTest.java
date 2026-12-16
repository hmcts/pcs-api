package uk.gov.hmcts.reform.pcs.ccd.view;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.TenancyLicenceEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TenancyLicenceViewTest {

    private static final LocalDateTime UPLOAD_TIMESTAMP = LocalDateTime.of(2026, 5, 14, 9, 30);

    @Mock
    private PCSCase pcsCase;
    @Mock
    private PcsCaseEntity pcsCaseEntity;
    @Mock
    private UploadTimestampProvider uploadTimestampProvider;

    private TenancyLicenceView underTest;

    @BeforeEach
    void setUp() {
        underTest = new TenancyLicenceView(uploadTimestampProvider);
    }

    @Test
    void shouldNotSetAnythingIfNoTenancyLicence() {
        // Given
        when(pcsCaseEntity.getTenancyLicence()).thenReturn(null);

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        // Then
        verifyNoInteractions(pcsCase);
    }

    @Test
    void shouldHandleNullDocument() {
        // Given
        TenancyLicenceEntity tenancyLicenceEntity = mock(TenancyLicenceEntity.class);
        when(pcsCaseEntity.getTenancyLicence()).thenReturn(tenancyLicenceEntity);

        String otherTypeDetails = "other type details";
        LocalDate tenancyStartDate = mock(LocalDate.class);
        VerticalYesNo hasCopyOfTenancyLicence = VerticalYesNo.NO;

        when(tenancyLicenceEntity.getType()).thenReturn(CombinedLicenceType.SECURE_TENANCY);
        when(tenancyLicenceEntity.getOtherTypeDetails()).thenReturn(otherTypeDetails);
        when(tenancyLicenceEntity.getStartDate()).thenReturn(tenancyStartDate);
        when(tenancyLicenceEntity.getHasCopyOfTenancyLicence()).thenReturn(hasCopyOfTenancyLicence);

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        // Then
        ArgumentCaptor<TenancyLicenceDetails> tenancyLicenceDetailsCaptor
                = ArgumentCaptor.forClass(TenancyLicenceDetails.class);

        verify(pcsCase).setTenancyLicenceDetails(tenancyLicenceDetailsCaptor.capture());
        assertThat(tenancyLicenceDetailsCaptor.getValue().getTenancyLicenceDocuments()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = CombinedLicenceType.class, names = {"REGULATED_TENANCY", "EXCLUDED_TENANCY"})
    void shouldShowARegulatedOrExcludedTenancyAsThePrivateLandlordType(CombinedLicenceType type) {
        TenancyLicenceEntity tenancyLicenceEntity = TenancyLicenceEntity.builder().type(type).build();
        when(pcsCaseEntity.getTenancyLicence()).thenReturn(tenancyLicenceEntity);

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        ArgumentCaptor<TenancyLicenceDetails> captor = ArgumentCaptor.forClass(TenancyLicenceDetails.class);
        verify(pcsCase).setTenancyLicenceDetails(captor.capture());
        assertThat(captor.getValue().getTypeOfTenancyLicence()).isNull();
        assertThat(captor.getValue().getPrivateLandlordTypeOfTenancyLicence())
            .isEqualTo(PrivateLandlordTenancyLicenceType.from(type));
        assertThat(captor.getValue().combinedLicenceType()).isEqualTo(type);
    }

    @Test
    void shouldShowACitizenPrivateLandlordClaimsAssuredTenancyAsThePrivateLandlordType() {
        PcsCaseEntity entity = new PcsCaseEntity();
        entity.setParties(new HashSet<>());
        entity.addParty(PartyEntity.builder()
                            .idamId("citizen-idam-id").claimCreator(true).build());
        entity.setClaims(List.of(ClaimEntity.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD).pcsCase(entity).build()));
        entity.setTenancyLicence(TenancyLicenceEntity.builder().type(CombinedLicenceType.ASSURED_TENANCY).build());

        underTest.setCaseFields(pcsCase, entity);

        ArgumentCaptor<TenancyLicenceDetails> captor = ArgumentCaptor.forClass(TenancyLicenceDetails.class);
        verify(pcsCase).setTenancyLicenceDetails(captor.capture());
        assertThat(captor.getValue().getTypeOfTenancyLicence()).isEqualTo(TenancyLicenceType.ASSURED_TENANCY);
        assertThat(captor.getValue().getPrivateLandlordTypeOfTenancyLicence())
            .isEqualTo(PrivateLandlordTenancyLicenceType.ASSURED_TENANCY);
    }

    @Test
    void shouldShowAnAssuredTenancyAsTheEnglandType() {
        when(pcsCaseEntity.getTenancyLicence())
            .thenReturn(TenancyLicenceEntity.builder().type(CombinedLicenceType.ASSURED_TENANCY).build());

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        ArgumentCaptor<TenancyLicenceDetails> captor = ArgumentCaptor.forClass(TenancyLicenceDetails.class);
        verify(pcsCase).setTenancyLicenceDetails(captor.capture());
        assertThat(captor.getValue().getTypeOfTenancyLicence()).isEqualTo(TenancyLicenceType.ASSURED_TENANCY);
        assertThat(captor.getValue().getPrivateLandlordTypeOfTenancyLicence()).isNull();
    }

    @ParameterizedTest
    @EnumSource(value = CombinedLicenceType.class, names = {"ASSURED_TENANCY", "OTHER", "REGULATED_TENANCY"})
    void shouldShowAPrivateLandlordClaimsTypeAsThePrivateLandlordType(CombinedLicenceType type) {
        ClaimEntity claim = mock(ClaimEntity.class);
        when(claim.isPrivateLandlordClaim()).thenReturn(true);
        when(pcsCaseEntity.getMainClaim()).thenReturn(claim);
        when(pcsCaseEntity.getTenancyLicence()).thenReturn(TenancyLicenceEntity.builder().type(type).build());

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        ArgumentCaptor<TenancyLicenceDetails> captor = ArgumentCaptor.forClass(TenancyLicenceDetails.class);
        verify(pcsCase).setTenancyLicenceDetails(captor.capture());
        assertThat(captor.getValue().getTypeOfTenancyLicence())
            .isEqualTo(type == CombinedLicenceType.REGULATED_TENANCY ? null : TenancyLicenceType.from(type));
        assertThat(captor.getValue().getPrivateLandlordTypeOfTenancyLicence())
            .isEqualTo(PrivateLandlordTenancyLicenceType.from(type));
    }

    @ParameterizedTest
    @EnumSource(value = CombinedLicenceType.class, names = {"ASSURED_TENANCY", "OTHER"})
    void shouldKeepTheEnglandTypeOnlyForAClaimThatIsNotAPrivateLandlordClaim(CombinedLicenceType type) {
        ClaimEntity claim = mock(ClaimEntity.class);
        when(claim.isPrivateLandlordClaim()).thenReturn(false);
        when(pcsCaseEntity.getMainClaim()).thenReturn(claim);
        when(pcsCaseEntity.getTenancyLicence()).thenReturn(TenancyLicenceEntity.builder().type(type).build());

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        ArgumentCaptor<TenancyLicenceDetails> captor = ArgumentCaptor.forClass(TenancyLicenceDetails.class);
        verify(pcsCase).setTenancyLicenceDetails(captor.capture());
        assertThat(captor.getValue().getTypeOfTenancyLicence()).isEqualTo(TenancyLicenceType.from(type));
        assertThat(captor.getValue().getPrivateLandlordTypeOfTenancyLicence()).isNull();
    }

    @Test
    void shouldHandleNullDocumentForWales() {
        // Given
        TenancyLicenceEntity tenancyLicenceEntity = mock(TenancyLicenceEntity.class);
        when(pcsCaseEntity.getTenancyLicence()).thenReturn(tenancyLicenceEntity);
        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.WALES);

        String otherTypeDetails = "other type details";
        LocalDate tenancyStartDate = mock(LocalDate.class);

        when(tenancyLicenceEntity.getType()).thenReturn(CombinedLicenceType.SECURE_CONTRACT);
        when(tenancyLicenceEntity.getOtherTypeDetails()).thenReturn(otherTypeDetails);
        when(tenancyLicenceEntity.getStartDate()).thenReturn(tenancyStartDate);
        when(pcsCaseEntity.getDocuments()).thenReturn(null);

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        // Then
        ArgumentCaptor<OccupationLicenceDetailsWales> occupationLicenceDetailsCaptor
                = ArgumentCaptor.forClass(OccupationLicenceDetailsWales.class);

        verify(pcsCase).setOccupationLicenceDetailsWales(occupationLicenceDetailsCaptor.capture());
        verify(pcsCase, never()).setTenancyLicenceDetails(any());

        assertThat(occupationLicenceDetailsCaptor.getValue().getLicenceDocuments()).isEmpty();
    }

    @Test
    void shouldSetTenancyLicenceFieldsForNonWales() {
        // Given
        TenancyLicenceEntity tenancyLicenceEntity = mock(TenancyLicenceEntity.class);
        when(pcsCaseEntity.getTenancyLicence()).thenReturn(tenancyLicenceEntity);

        String otherTypeDetails = "other type details";
        LocalDate tenancyStartDate = mock(LocalDate.class);
        VerticalYesNo hasCopyOfTenancyLicence = VerticalYesNo.NO;
        String reasonsForNoTenancyLicence = "reasons for no tenancy licence";
        final UUID tenancyLicenceDocumentId = UUID.randomUUID();

        when(tenancyLicenceEntity.getType()).thenReturn(CombinedLicenceType.SECURE_TENANCY);
        when(tenancyLicenceEntity.getOtherTypeDetails()).thenReturn(otherTypeDetails);
        when(tenancyLicenceEntity.getStartDate()).thenReturn(tenancyStartDate);
        when(tenancyLicenceEntity.getHasCopyOfTenancyLicence()).thenReturn(hasCopyOfTenancyLicence);
        when(tenancyLicenceEntity.getReasonsForNoTenancyLicence()).thenReturn(reasonsForNoTenancyLicence);
        when(uploadTimestampProvider.uploadTimestamp(any())).thenReturn(UPLOAD_TIMESTAMP);
        when(pcsCaseEntity.getDocuments()).thenReturn(
            List.of(
                DocumentEntity.builder()
                    .id(tenancyLicenceDocumentId)
                    .type(DocumentType.TENANCY_AGREEMENT)
                    .build()
            )
        );

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        // Then
        ArgumentCaptor<TenancyLicenceDetails> tenancyLicenceDetailsCaptor
            = ArgumentCaptor.forClass(TenancyLicenceDetails.class);

        verify(pcsCase).setTenancyLicenceDetails(tenancyLicenceDetailsCaptor.capture());
        verify(pcsCase, never()).setOccupationLicenceDetailsWales(any());

        TenancyLicenceDetails tenancyLicenceDetails = tenancyLicenceDetailsCaptor.getValue();
        assertThat(tenancyLicenceDetails.getTypeOfTenancyLicence()).isEqualTo(TenancyLicenceType.SECURE_TENANCY);
        assertThat(tenancyLicenceDetails.getDetailsOfOtherTypeOfTenancyLicence()).isEqualTo(otherTypeDetails);
        assertThat(tenancyLicenceDetails.getTenancyLicenceDate()).isEqualTo(tenancyStartDate);
        assertThat(tenancyLicenceDetails.getHasCopyOfTenancyLicence()).isEqualTo(hasCopyOfTenancyLicence);
        assertThat(tenancyLicenceDetails.getReasonsForNoTenancyLicenceDocuments())
            .isEqualTo(reasonsForNoTenancyLicence);
        List<ListValue<Document>> tenancyLicenceDocuments = tenancyLicenceDetails.getTenancyLicenceDocuments();
        assertThat(tenancyLicenceDocuments).hasSize(1);
        assertThat(tenancyLicenceDocuments.getFirst().getId()).isEqualTo(tenancyLicenceDocumentId.toString());
        assertThat(tenancyLicenceDocuments.getFirst().getValue().getUploadTimestamp()).isEqualTo(UPLOAD_TIMESTAMP);
    }

    @Test
    void shouldSetTenancyLicenceFieldsForWales() {
        // Given
        TenancyLicenceEntity tenancyLicenceEntity = mock(TenancyLicenceEntity.class);
        when(pcsCaseEntity.getTenancyLicence()).thenReturn(tenancyLicenceEntity);
        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.WALES);

        String otherTypeDetails = "other type details";
        LocalDate tenancyStartDate = mock(LocalDate.class);
        final UUID tenancyLicenceDocumentId = UUID.randomUUID();

        when(tenancyLicenceEntity.getType()).thenReturn(CombinedLicenceType.SECURE_CONTRACT);
        when(tenancyLicenceEntity.getOtherTypeDetails()).thenReturn(otherTypeDetails);
        when(tenancyLicenceEntity.getStartDate()).thenReturn(tenancyStartDate);
        when(uploadTimestampProvider.uploadTimestamp(any())).thenReturn(UPLOAD_TIMESTAMP);
        when(pcsCaseEntity.getDocuments()).thenReturn(
            List.of(
                DocumentEntity.builder()
                    .id(tenancyLicenceDocumentId)
                    .type(DocumentType.OCCUPATION_LICENCE)
                    .build()
            )
        );

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        // Then
        ArgumentCaptor<OccupationLicenceDetailsWales> occupationLicenceDetailsCaptor
            = ArgumentCaptor.forClass(OccupationLicenceDetailsWales.class);

        verify(pcsCase).setOccupationLicenceDetailsWales(occupationLicenceDetailsCaptor.capture());
        verify(pcsCase, never()).setTenancyLicenceDetails(any());

        OccupationLicenceDetailsWales occupationLicenceDetails = occupationLicenceDetailsCaptor.getValue();
        assertThat(occupationLicenceDetails.getOccupationLicenceTypeWales())
            .isEqualTo(OccupationLicenceTypeWales.SECURE_CONTRACT);
        assertThat(occupationLicenceDetails.getOtherLicenceTypeDetails()).isEqualTo(otherTypeDetails);
        assertThat(occupationLicenceDetails.getLicenceStartDate()).isEqualTo(tenancyStartDate);
        List<ListValue<Document>> licenceDocuments = occupationLicenceDetails.getLicenceDocuments();
        assertThat(licenceDocuments).hasSize(1);
        assertThat(licenceDocuments.getFirst().getId()).isEqualTo(tenancyLicenceDocumentId.toString());
        assertThat(licenceDocuments.getFirst().getValue().getUploadTimestamp()).isEqualTo(UPLOAD_TIMESTAMP);
    }

    @Test
    void shouldResolveTenancyTypeFromMrdKeyWhenKeyPresent() {
        // Given
        TenancyLicenceEntity tenancyLicenceEntity = mock(TenancyLicenceEntity.class);
        when(pcsCaseEntity.getTenancyLicence()).thenReturn(tenancyLicenceEntity);

        // Key is the source of truth: it resolves without consulting the legacy type column
        when(tenancyLicenceEntity.getTenancyTypeKey())
            .thenReturn(CombinedLicenceType.SECURE_TENANCY.getMrdKey());

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        // Then
        ArgumentCaptor<TenancyLicenceDetails> captor = ArgumentCaptor.forClass(TenancyLicenceDetails.class);
        verify(pcsCase).setTenancyLicenceDetails(captor.capture());
        assertThat(captor.getValue().getTypeOfTenancyLicence()).isEqualTo(TenancyLicenceType.SECURE_TENANCY);
    }

    @Test
    void shouldFallBackToLegacyTypeColumnWhenMrdKeyMissing() {
        // Given
        TenancyLicenceEntity tenancyLicenceEntity = mock(TenancyLicenceEntity.class);
        when(pcsCaseEntity.getTenancyLicence()).thenReturn(tenancyLicenceEntity);

        // No key (old un-backfilled case) -> fall back to the stored enum column
        when(tenancyLicenceEntity.getTenancyTypeKey()).thenReturn(null);
        when(tenancyLicenceEntity.getType()).thenReturn(CombinedLicenceType.ASSURED_TENANCY);

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        // Then
        ArgumentCaptor<TenancyLicenceDetails> captor = ArgumentCaptor.forClass(TenancyLicenceDetails.class);
        verify(pcsCase).setTenancyLicenceDetails(captor.capture());
        assertThat(captor.getValue().getTypeOfTenancyLicence()).isEqualTo(TenancyLicenceType.ASSURED_TENANCY);
    }

    @Test
    void shouldNotIncludeAdditionalDocumentUploaded() {
        // Given
        TenancyLicenceEntity tenancyLicenceEntity = mock(TenancyLicenceEntity.class);
        when(pcsCaseEntity.getTenancyLicence()).thenReturn(tenancyLicenceEntity);

        String otherTypeDetails = "other type details";
        LocalDate tenancyStartDate = mock(LocalDate.class);
        VerticalYesNo hasCopyOfTenancyLicence = VerticalYesNo.NO;
        String reasonsForNoTenancyLicence = "reasons for no tenancy licence";
        final UUID tenancyLicenceDocumentId = UUID.randomUUID();

        when(tenancyLicenceEntity.getType()).thenReturn(CombinedLicenceType.SECURE_TENANCY);
        when(tenancyLicenceEntity.getOtherTypeDetails()).thenReturn(otherTypeDetails);
        when(tenancyLicenceEntity.getStartDate()).thenReturn(tenancyStartDate);
        when(tenancyLicenceEntity.getHasCopyOfTenancyLicence()).thenReturn(hasCopyOfTenancyLicence);
        when(tenancyLicenceEntity.getReasonsForNoTenancyLicence()).thenReturn(reasonsForNoTenancyLicence);
        when(pcsCaseEntity.getDocuments()).thenReturn(
                List.of(
                        DocumentEntity.builder()
                                .id(tenancyLicenceDocumentId)
                                .type(DocumentType.TENANCY_AGREEMENT)
                                .description(null)
                                .build(),
                        DocumentEntity.builder()
                                .id(UUID.randomUUID())
                                .type(DocumentType.TENANCY_AGREEMENT)
                                .generalApplication(GenAppEntity.builder().build())
                                .build(),
                        DocumentEntity.builder()
                                .id(UUID.randomUUID())
                                .type(DocumentType.TENANCY_AGREEMENT)
                                .description("Non-empty description")
                                .build(),
                        DocumentEntity.builder()
                                .id(UUID.randomUUID())
                                .type(DocumentType.WITNESS_STATEMENT)
                                .description("Witness statement uploaded")
                                .build())
        );

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        // Then
        ArgumentCaptor<TenancyLicenceDetails> tenancyLicenceDetailsCaptor
                = ArgumentCaptor.forClass(TenancyLicenceDetails.class);

        verify(pcsCase).setTenancyLicenceDetails(tenancyLicenceDetailsCaptor.capture());
        verify(pcsCase, never()).setOccupationLicenceDetailsWales(any());

        TenancyLicenceDetails tenancyLicenceDetails = tenancyLicenceDetailsCaptor.getValue();

        List<ListValue<Document>> tenancyLicenceDocuments = tenancyLicenceDetails.getTenancyLicenceDocuments();
        assertThat(tenancyLicenceDocuments).hasSize(1);
        assertThat(tenancyLicenceDocuments.getFirst().getId()).isEqualTo(tenancyLicenceDocumentId.toString());
    }

    @Test
    void shouldNotIncludeAdditionalDocumentUploadedForWales() {
        // Given
        TenancyLicenceEntity tenancyLicenceEntity = mock(TenancyLicenceEntity.class);
        when(pcsCaseEntity.getTenancyLicence()).thenReturn(tenancyLicenceEntity);

        String otherTypeDetails = "other type details";
        LocalDate tenancyStartDate = mock(LocalDate.class);
        final UUID tenancyLicenceDocumentId = UUID.randomUUID();

        when(pcsCase.getLegislativeCountry()).thenReturn(LegislativeCountry.WALES);
        when(tenancyLicenceEntity.getType()).thenReturn(CombinedLicenceType.SECURE_CONTRACT);
        when(tenancyLicenceEntity.getOtherTypeDetails()).thenReturn(otherTypeDetails);
        when(tenancyLicenceEntity.getStartDate()).thenReturn(tenancyStartDate);
        when(pcsCaseEntity.getDocuments()).thenReturn(
                List.of(
                    DocumentEntity.builder()
                        .id(tenancyLicenceDocumentId)
                        .type(DocumentType.OCCUPATION_LICENCE)
                        .build(),
                    DocumentEntity.builder()
                        .id(UUID.randomUUID())
                        .type(DocumentType.OCCUPATION_LICENCE)
                        .generalApplication(GenAppEntity.builder().build())
                        .build(),
                    DocumentEntity.builder()
                        .id(UUID.randomUUID())
                        .type(DocumentType.OCCUPATION_LICENCE)
                        .description("Non-empty description")
                        .build(),
                        DocumentEntity.builder()
                        .id(UUID.randomUUID())
                        .type(DocumentType.GAS_SAFETY_CERTIFICATE)
                        .description("Gas safety certificate uploaded")
                        .build()
                )
        );

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        // Then
        ArgumentCaptor<OccupationLicenceDetailsWales> occupationLicenceDetailsCaptor
                = ArgumentCaptor.forClass(OccupationLicenceDetailsWales.class);

        verify(pcsCase).setOccupationLicenceDetailsWales(occupationLicenceDetailsCaptor.capture());
        verify(pcsCase, never()).setTenancyLicenceDetails(any());

        OccupationLicenceDetailsWales occupationLicenceDetails = occupationLicenceDetailsCaptor.getValue();
        List<ListValue<Document>> occupationLicenceDocs = occupationLicenceDetails.getLicenceDocuments();
        assertThat(occupationLicenceDocs).hasSize(1);
        assertThat(occupationLicenceDocs.getFirst().getId()).isEqualTo(tenancyLicenceDocumentId.toString());
    }
}
