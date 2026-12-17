package uk.gov.hmcts.reform.pcs.paperscan.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanEntity;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FieldOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.paperscan.repository.PaperScanRepository;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityResult;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.postcodecourt.service.EligibilityService;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ScanPropertyLocationServiceTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final String ADDRESS = "14 Acacia Avenue\tChorlton\tManchester\tGreater Manchester\tM219TB";

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private EligibilityService eligibilityService;
    @Mock
    private AddressMapper addressMapper;
    @Mock
    private PaperScanRepository paperScanRepository;

    @InjectMocks
    private ScanPropertyLocationService underTest;

    @Test
    void shouldGiveTheCaseItsAddressCountryRegionAndCourtFromTheScannedPostcode() {
        // Given
        PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();
        AddressEntity addressEntity = new AddressEntity();
        when(eligibilityService.checkEligibility("M21 9TB", null))
            .thenReturn(EligibilityResult.builder().legislativeCountry(LegislativeCountry.ENGLAND).build());
        doAnswer(call -> {
            PCSCase probe = call.getArgument(0);
            probe.setCaseManagementLocationNumber(20262);
            probe.setRegionId(4);
            return null;
        }).when(pcsCaseService).allocateRegionId(any(PCSCase.class));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(addressMapper.toAddressEntityAndNormalise(any())).thenReturn(addressEntity);

        // When
        boolean located = underTest.locate(CASE_REFERENCE, List.of(address(ADDRESS, FieldOutcome.EXTRACTED)));

        // Then
        assertThat(located).isTrue();
        assertThat(pcsCaseEntity.getPropertyAddress()).isSameAs(addressEntity);
        assertThat(pcsCaseEntity.getLegislativeCountry()).isEqualTo(LegislativeCountry.ENGLAND);
        assertThat(pcsCaseEntity.getRegionId()).isEqualTo(4);
        assertThat(pcsCaseEntity.getBaseLocation()).isEqualTo(20262);
        assertThat(pcsCaseEntity.getCaseManagementLocation()).isEqualTo(20262);
    }

    @Test
    void shouldLeaveTheCaseUnlocatedWhenThePostcodeIsInAnotherCountry() {
        // Given
        when(eligibilityService.checkEligibility("M21 9TB", null))
            .thenReturn(EligibilityResult.builder().legislativeCountry(LegislativeCountry.SCOTLAND).build());

        // When
        boolean located = underTest.locate(CASE_REFERENCE, List.of(address(ADDRESS, FieldOutcome.EXTRACTED)));

        // Then
        assertThat(located).isFalse();
        verifyNoInteractions(pcsCaseService);
    }

    @Test
    void shouldLeaveTheCaseAloneWhenTheAddressWasReadWithLowConfidence() {
        // When
        boolean located = underTest.locate(CASE_REFERENCE, List.of(address(ADDRESS, FieldOutcome.LOW_CONFIDENCE)));

        // Then
        assertThat(located).isFalse();
        verifyNoInteractions(eligibilityService, pcsCaseService);
    }

    @Test
    void shouldLeaveTheCaseAloneWhenThePostcodeIsNotAPostcode() {
        // When
        boolean located = underTest.locate(CASE_REFERENCE,
                                           List.of(address("14 Acacia Avenue\t\tManchester\t\tM21 9T8",
                                                           FieldOutcome.EXTRACTED)));

        // Then
        assertThat(located).isFalse();
        verifyNoInteractions(eligibilityService, pcsCaseService);
    }

    @Test
    void shouldLeaveTheCaseAloneWhenNoAddressWasRead() {
        // When
        boolean located = underTest.locate(CASE_REFERENCE,
                                           List.of(ExtractedField.missing(ScanField.PROPERTY_ADDRESS, null, null)));

        // Then
        assertThat(located).isFalse();
        verifyNoInteractions(eligibilityService, pcsCaseService);
    }

    @Test
    void shouldLeaveTheCaseAloneWhenThePostcodeGivesNoCountry() {
        // Given
        when(eligibilityService.checkEligibility("M21 9TB", null)).thenReturn(EligibilityResult.builder().build());

        // When
        boolean located = underTest.locate(CASE_REFERENCE, List.of(address(ADDRESS, FieldOutcome.EXTRACTED)));

        // Then
        assertThat(located).isFalse();
        verify(pcsCaseService, never()).loadCase(CASE_REFERENCE);
    }

    @Test
    void shouldNotOverwriteTheAddressOfAScanThatWasReviewedMeanwhile() {
        // Given
        when(paperScanRepository.findWithLockByPcsCaseCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(
            PaperScanEntity.builder().status(PaperScanStatus.REVIEWED).build()));

        // When
        boolean located = underTest.locate(CASE_REFERENCE, List.of(address(ADDRESS, FieldOutcome.EXTRACTED)));

        // Then
        assertThat(located).isFalse();
        verifyNoInteractions(eligibilityService, pcsCaseService);
    }

    private static ExtractedField address(String text, FieldOutcome outcome) {
        return new ExtractedField(ScanField.PROPERTY_ADDRESS, "Address", text, 0.9, 1, outcome);
    }
}
