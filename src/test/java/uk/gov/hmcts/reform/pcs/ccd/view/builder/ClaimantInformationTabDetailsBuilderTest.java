package uk.gov.hmcts.reform.pcs.ccd.view.builder;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimMadeFor;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.Party;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.shared.ClaimantInformationTabDetails;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class ClaimantInformationTabDetailsBuilderTest {

    private ClaimantInformationTabDetailsBuilder claimantInformationTabDetailsBuilder;

    @BeforeEach
    void setUp() {
        claimantInformationTabDetailsBuilder = new ClaimantInformationTabDetailsBuilder();
    }

    @ParameterizedTest
    @EnumSource(value = ClaimMadeFor.class, names = {"A_CLIENT", "LITIGATION_FRIEND"})
    void shouldSetSummaryClaimantNameFromTheClient(ClaimMadeFor claimMadeFor) {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .claimMadeFor(claimMadeFor)
            .clientClaimantDetails(ClientClaimantDetails.builder()
                                       .clientClaimantType(ClientClaimantType.INDIVIDUAL)
                                       .firstName("Jo")
                                       .lastName("Smith")
                                       .build())
            .claimantInformation(ClaimantInformation.builder().claimantName("Firm name").build())
            .build();

        // When
        ClaimantInformationTabDetails claimantInformationTabDetails =
            claimantInformationTabDetailsBuilder.createSummaryClaimantTabDetails(pcsCase);

        // Then
        assertThat(claimantInformationTabDetails.getClaimantName()).isEqualTo("Jo Smith");
    }

    @Test
    void shouldNotUseTheFirmNameAsTheClaimantNameForAClientDraftWithoutAClientName() {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .claimMadeFor(ClaimMadeFor.A_CLIENT)
            .claimantInformation(ClaimantInformation.builder().claimantName("Firm name").build())
            .build();

        // When
        ClaimantInformationTabDetails claimantInformationTabDetails =
            claimantInformationTabDetailsBuilder.createSummaryClaimantTabDetails(pcsCase);

        // Then
        assertThat(claimantInformationTabDetails).isNull();
    }

    @Test
    void shouldSetSummaryClaimantNameFromTheFirmForMyOrganisation() {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .claimMadeFor(ClaimMadeFor.MY_ORGANISATION)
            .clientClaimantDetails(ClientClaimantDetails.builder()
                                       .clientClaimantType(ClientClaimantType.ORGANISATION)
                                       .organisationName("Acme Lettings Ltd")
                                       .build())
            .claimantInformation(ClaimantInformation.builder().claimantName("Firm name").build())
            .build();

        // When
        ClaimantInformationTabDetails claimantInformationTabDetails =
            claimantInformationTabDetailsBuilder.createSummaryClaimantTabDetails(pcsCase);

        // Then
        assertThat(claimantInformationTabDetails.getClaimantName()).isEqualTo("Firm name");
    }

    @Test
    void shouldSetSummaryClaimantNameFromAnIndividualClaimant() {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .allClaimants(List.of(ListValue.<Party>builder()
                                      .value(Party.builder().firstName("Jo").lastName("Smith").build())
                                      .build()))
            .build();

        // When
        ClaimantInformationTabDetails claimantInformationTabDetails =
            claimantInformationTabDetailsBuilder.createSummaryClaimantTabDetails(pcsCase);

        // Then
        assertThat(claimantInformationTabDetails.getClaimantName()).isEqualTo("Jo Smith");
    }

    @Test
    void shouldSetSummaryClaimantNameFromFallbackName() {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .claimantInformation(ClaimantInformation.builder()
                                     .orgNameFound(YesOrNo.NO)
                                     .fallbackClaimantName("Fallback claimant")
                                     .build())
            .build();

        // When
        ClaimantInformationTabDetails claimantInformationTabDetails =
            claimantInformationTabDetailsBuilder.createSummaryClaimantTabDetails(pcsCase);

        // Then
        assertThat(claimantInformationTabDetails.getClaimantName()).isEqualTo("Fallback claimant");
    }

    @Test
    void shouldSetSummaryClaimantNameFromOverriddenName() {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .claimantInformation(ClaimantInformation.builder()
                                     .isClaimantNameCorrect(VerticalYesNo.NO)
                                     .overriddenClaimantName("Overridden claimant")
                                     .build())
            .build();

        // When
        ClaimantInformationTabDetails claimantInformationTabDetails =
            claimantInformationTabDetailsBuilder.createSummaryClaimantTabDetails(pcsCase);

        // Then
        assertThat(claimantInformationTabDetails.getClaimantName()).isEqualTo("Overridden claimant");
    }

    @Test
    void shouldSetSummaryClaimantNameFromClaimantInformationName() {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .claimantInformation(ClaimantInformation.builder()
                                     .claimantName("Claimant information name")
                                     .build())
            .build();

        // When
        ClaimantInformationTabDetails claimantInformationTabDetails =
            claimantInformationTabDetailsBuilder.createSummaryClaimantTabDetails(pcsCase);

        // Then
        assertThat(claimantInformationTabDetails.getClaimantName()).isEqualTo("Claimant information name");
    }

    @Test
    void shouldSetSummaryClaimantNameFromAllClaimants() {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .allClaimants(List.of(listValue(Party.builder().orgName("Claimant party").build())))
            .build();

        // When
        ClaimantInformationTabDetails claimantInformationTabDetails =
            claimantInformationTabDetailsBuilder.createSummaryClaimantTabDetails(pcsCase);

        // Then
        assertThat(claimantInformationTabDetails.getClaimantName()).isEqualTo("Claimant party");
    }

    @Test
    void shouldReturnNullWithNoClaimantData() {
        // Given
        PCSCase pcsCase = PCSCase.builder().build();

        // When
        ClaimantInformationTabDetails claimantInformationTabDetails =
            claimantInformationTabDetailsBuilder.createSummaryClaimantTabDetails(pcsCase);

        // Then
        assertThat(claimantInformationTabDetails).isNull();
    }

    private static <T> ListValue<T> listValue(T value) {
        return ListValue.<T>builder()
            .value(value)
            .build();
    }
}
