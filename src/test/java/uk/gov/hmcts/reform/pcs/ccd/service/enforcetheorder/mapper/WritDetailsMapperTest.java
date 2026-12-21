package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.mapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.YesNoNotSure;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.writ.NameAndAddressForEviction;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.writ.WritDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WritEntity;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
@DisplayName("WritDetailsMapper Tests")
class WritDetailsMapperTest {

    @InjectMocks
    private WritDetailsMapper underTest;

    private WritDetails writDetails;

    private EnforcementApplicationEntity enforcementOrderEntity;
    private EnforcementOrder enforcementOrder;


    @BeforeEach
    void setUp() {
        NameAndAddressForEviction nameAndAddressForEviction = NameAndAddressForEviction.builder()
            .correctNameAndAddress(VerticalYesNo.YES)
            .build();

        writDetails = WritDetails.builder()
            .nameAndAddressForEviction(nameAndAddressForEviction)
            .showChangeNameAddressPage(YesOrNo.NO)
            .hasHiredHighCourtEnforcementOfficer(VerticalYesNo.YES)
            .hceoDetails("John Smith, Enforcement Ltd")
            .hasClaimTransferredToHighCourt(YesOrNo.YES)
            .build();

        enforcementOrderEntity = new EnforcementApplicationEntity();
        enforcementOrder = EnforcementOrder.builder()
                .writDetails(writDetails)
                .build();
    }

    @Test
    void shouldMapAllFieldsSuccessfully() {
        // When
        WritEntity entity = underTest.toEntity(enforcementOrder, enforcementOrderEntity);

        // Then
        assertThat(entity.getCorrectNameAndAddress()).isEqualTo(VerticalYesNo.YES);
        assertThat(entity.getHasHiredHighCourtEnforcementOfficer()).isEqualTo(VerticalYesNo.YES);
        assertThat(entity.getHceoDetails()).isEqualTo("John Smith, Enforcement Ltd");
        assertThat(entity.getHasClaimTransferredToHighCourt()).isEqualTo(YesOrNo.YES);
        assertThat(entity.getEnfApplication()).isSameAs(enforcementOrderEntity);
    }

    @Test
    void shouldHandleNullNameAndAddressForEviction() {
        // Given
        writDetails.setNameAndAddressForEviction(null);

        // When
        WritEntity entity = underTest.toEntity(enforcementOrder, enforcementOrderEntity);

        // Then
        assertThat(entity.getCorrectNameAndAddress()).isNull();
        assertThat(entity.getHceoDetails()).isEqualTo("John Smith, Enforcement Ltd");
    }

    @Test
    void shouldHandleAllNullCompositeObjects() {
        // Given
        writDetails.setNameAndAddressForEviction(null);
        writDetails.setLandRegistryFees(null);
        writDetails.setLegalCosts(null);
        writDetails.setMoneyOwedByDefendants(null);

        // When
        WritEntity entity = underTest.toEntity(enforcementOrder, enforcementOrderEntity);

        assertThat(entity.getCorrectNameAndAddress()).isNull();
        assertThat(entity.getHceoDetails()).isEqualTo("John Smith, Enforcement Ltd");
    }

    @Test
    @DisplayName("Should map with all NO/false values")
    void shouldMapWithAllNoValues() {
        // Given
        WritDetails noWritDetails = WritDetails.builder()
            .nameAndAddressForEviction(NameAndAddressForEviction.builder()
                                           .correctNameAndAddress(VerticalYesNo.NO)
                                           .build())
            .showChangeNameAddressPage(YesOrNo.NO)
            .hasHiredHighCourtEnforcementOfficer(VerticalYesNo.NO)
            .hasClaimTransferredToHighCourt(YesOrNo.NO)
            .build();

        enforcementOrder.setWritDetails(noWritDetails);

        // When
        WritEntity entity = underTest.toEntity(enforcementOrder, enforcementOrderEntity);

        // Then
        assertThat(entity.getCorrectNameAndAddress()).isEqualTo(VerticalYesNo.NO);
        assertThat(entity.getHasHiredHighCourtEnforcementOfficer()).isEqualTo(VerticalYesNo.NO);
        assertThat(entity.getHasClaimTransferredToHighCourt()).isEqualTo(YesOrNo.NO);
    }

    @Test
    void shouldMapWithMaxLengthHceoDetails() {
        // Given
        String maxLengthHceoDetails = "A".repeat(120);
        writDetails.setHceoDetails(maxLengthHceoDetails);

        // When
        WritEntity entity = underTest.toEntity(enforcementOrder, enforcementOrderEntity);

        // Then
        assertThat(entity.getHceoDetails()).hasSize(120);
        assertThat(entity.getHceoDetails()).isEqualTo(maxLengthHceoDetails);
    }

    @Test
    void shouldMapWithNullHceoDetails() {
        // Given
        writDetails.setHceoDetails(null);

        // When
        WritEntity entity = underTest.toEntity(enforcementOrder, enforcementOrderEntity);

        // Then
        assertThat(entity.getHceoDetails()).isNull();
        assertThat(entity.getHasHiredHighCourtEnforcementOfficer()).isEqualTo(VerticalYesNo.YES);
    }

    @Test
    void shouldMapPartialDataCorrectly() {
        // Given
        WritDetails partialWritDetails = WritDetails.builder()
            .hasHiredHighCourtEnforcementOfficer(VerticalYesNo.NO)
            .hasClaimTransferredToHighCourt(YesOrNo.YES)
            .build();
        enforcementOrder.setWritDetails(partialWritDetails);
        // When
        WritEntity entity = underTest.toEntity(enforcementOrder, enforcementOrderEntity);

        // Then
        assertThat(entity.getHasHiredHighCourtEnforcementOfficer()).isEqualTo(VerticalYesNo.NO);
        assertThat(entity.getHasClaimTransferredToHighCourt()).isEqualTo(YesOrNo.YES);
        assertThat(entity.getCorrectNameAndAddress()).isNull();
    }

    @Test
    void shouldMapLanguageUsed() {
        // Given
        writDetails.setLanguageUsed(LanguageUsed.ENGLISH);

        // When
        WritEntity entity = underTest.toEntity(enforcementOrder, enforcementOrderEntity);

        // Then
        assertThat(entity.getLanguageUsed()).isEqualTo(LanguageUsed.ENGLISH);
    }

    @Test
    void shouldMapRepaymentCostsAllNull() {
        // Given
        writDetails.setRepaymentCosts(null);

        // When
        WritEntity entity = underTest.toEntity(enforcementOrder, enforcementOrderEntity);

        // Then
        assertThat(entity.getRepaymentChoice()).isNull();
        assertThat(entity.getAmountOfRepaymentCosts()).isNull();
        assertThat(entity.getRepaymentSummaryMarkdown()).isNull();
    }

    @ParameterizedTest
    @EnumSource(YesNoNotSure.class)
    void shouldMapDefendantInBreathingSpace(YesNoNotSure defendantInBreathingSpace) {
        // Given
        writDetails.setDefendantInBreathingSpace(defendantInBreathingSpace);

        // When
        WritEntity result = underTest.toEntity(enforcementOrder, enforcementOrderEntity);

        // Then
        assertThat(result.getDefendantInBreathingSpace()).isEqualTo(defendantInBreathingSpace);
    }

    @ParameterizedTest
    @EnumSource(VerticalYesNo.class)
    void shouldMapDefendantsMissedPayments(VerticalYesNo defendantMissedPayments) {
        // Given
        writDetails.setDefendantMissedPayments(defendantMissedPayments);

        // When
        WritEntity result = underTest.toEntity(enforcementOrder, enforcementOrderEntity);

        // Then
        assertThat(result.getDefendantMissedPayments()).isEqualTo(defendantMissedPayments);
    }
}
