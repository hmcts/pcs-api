package uk.gov.hmcts.reform.pcs.ccd.event.order;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalRejectionException;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.HearingRepository;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HearingRecordsTest {

    @Mock
    private HearingRepository hearingRepository;

    @InjectMocks
    private HearingRecords hearingRecords;

    @Test
    void shouldFindAHearingMadeInPcs() {
        PcsCaseEntity pcsCase = pcsCase();
        HearingEntity hearing = HearingEntity.builder().id(1).pcsCase(pcsCase).build();
        when(hearingRepository.findById(1)).thenReturn(Optional.of(hearing));

        assertThat(hearingRecords.hearing(pcsCase, 1)).isSameAs(hearing);
    }

    @Test
    void shouldRejectAHearingFromHmc() {
        PcsCaseEntity pcsCase = pcsCase();
        HearingEntity hearing = HearingEntity.builder().id(1).pcsCase(pcsCase).hmcHearingId("2000000001").build();
        when(hearingRepository.findById(1)).thenReturn(Optional.of(hearing));

        assertThatThrownBy(() -> hearingRecords.hearing(pcsCase, 1))
            .isInstanceOf(ExternalRejectionException.class)
            .hasMessage("The hearing is not one of this case's hearings");
    }

    private static PcsCaseEntity pcsCase() {
        PcsCaseEntity pcsCase = new PcsCaseEntity();
        pcsCase.setId(UUID.randomUUID());
        return pcsCase;
    }
}
