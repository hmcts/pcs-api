package uk.gov.hmcts.reform.pcs.ccd.event.paperscan;

import com.google.common.collect.ImmutableSet;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.ConfigBuilderImpl;
import uk.gov.hmcts.ccd.sdk.ResolvedCCDConfig;
import uk.gov.hmcts.ccd.sdk.api.Event;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ScanExtractionCompletedTest {

    @Test
    void shouldDefineASystemOnlyEventThatMovesTheCaseOutOfExtraction() {
        // Given
        ResolvedCCDConfig<PCSCase, State, UserRole> config = new ResolvedCCDConfig<>(
            PCSCase.class, State.class, UserRole.class, Map.of(), ImmutableSet.of());
        ConfigBuilderImpl<PCSCase, State, UserRole> builder = new ConfigBuilderImpl<>(config);

        // When
        new ScanExtractionCompleted().configure(builder);

        // Then
        Event<PCSCase, UserRole, State> event = builder.build().getEvents().get("scanExtractionCompleted");
        assertThat(event.getPreState()).contains(State.AWAITING_SCAN_EXTRACTION);
        assertThat(event.getShowCondition()).isEqualTo(ShowConditions.NEVER_SHOW);
        assertThat(event.getGrants().get(UserRole.SYSTEM_USER))
            .containsExactlyInAnyOrder(Permission.C, Permission.R, Permission.U);
        assertThat(event.getName()).hasSizeLessThanOrEqualTo(30);
    }
}
