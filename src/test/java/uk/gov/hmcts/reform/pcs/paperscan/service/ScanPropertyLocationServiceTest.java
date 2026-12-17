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
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FieldOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityResult;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.postcodecourt.service.EligibilityService;

import java.util.List;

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
    private static final String ADDRESS = "14 Acacia Avenue\nChorlton\nManchester\nGreater Manchester\nM219TB";

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private EligibilityService eligibilityService;
    @Mock
    private AddressMapper addressMapper;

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
        boolean located = underTest.locate(CASE_REFERENCE, List.of(address(ADDRESS, FieldOutcome.LOW_CONFIDENCE)));

        // Then
        assertThat(located).isTrue();
        assertThat(pcsCaseEntity.getPropertyAddress()).isSameAs(addressEntity);
        assertThat(pcsCaseEntity.getLegislativeCountry()).isEqualTo(LegislativeCountry.ENGLAND);
        assertThat(pcsCaseEntity.getRegionId()).isEqualTo(4);
        assertThat(pcsCaseEntity.getBaseLocation()).isEqualTo(20262);
        assertThat(pcsCaseEntity.getCaseManagementLocation()).isEqualTo(20262);
    }

    @Test
    void shouldLeaveTheCaseAloneWhenThePostcodeIsNotAPostcode() {
        // When
        boolean located = underTest.locate(CASE_REFERENCE,
                                           List.of(address("14 Acacia Avenue\n\nManchester\n\nM21 9T8",
                                                           FieldOutcome.LOW_CONFIDENCE)));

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

    private static ExtractedField address(String text, FieldOutcome outcome) {
        return new ExtractedField(ScanField.PROPERTY_ADDRESS, "Address", text, 0.9, 1, outcome);
    }
}
