package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantOfRestitutionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WritEntity;

import static org.assertj.core.api.Assertions.assertThat;

class BailiffAssignmentPolicyTest {

    @ParameterizedTest
    @EnumSource(value = EnforcementState.class, names = {"AWAITING_BAILIFF_ALLOCATION", "JUDICIAL_REFERRAL",
        "HEARING_READINESS", "PREPARE_FOR_HEARING_CONDUCT_HEARING", "AWAITING_SCHEDULING",
        "AWAITING_PROPERTY_VISIT", "AWAITING_ENFORCEMENT_OUTCOME"})
    void possessionWarrantsCanBeAssignedInThePermittedStates(EnforcementState state) {
        var application = EnforcementApplicationEntity.builder().state(state)
            .warrantDetails(new WarrantEntity()).build();
        assertThat(BailiffAssignmentPolicy.isEligible(application)).isTrue();
        application.setWarrantDetails(null);
        application.setWarrantOfRestitutionDetails(new WarrantOfRestitutionEntity());
        assertThat(BailiffAssignmentPolicy.isEligible(application)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = EnforcementState.class, names = {"AWAITING_BAILIFF_ALLOCATION", "JUDICIAL_REFERRAL",
        "HEARING_READINESS", "PREPARE_FOR_HEARING_CONDUCT_HEARING", "AWAITING_SCHEDULING",
        "AWAITING_PROPERTY_VISIT", "AWAITING_ENFORCEMENT_OUTCOME"}, mode = EnumSource.Mode.EXCLUDE)
    void otherStatesCannotBeAssigned(EnforcementState state) {
        assertThat(BailiffAssignmentPolicy.isEligible(EnforcementApplicationEntity.builder().state(state)
            .warrantDetails(new WarrantEntity()).build())).isFalse();
    }

    @Test
    void missingWarrantsAndWritsCannotBeAssigned() {
        var application = EnforcementApplicationEntity.builder()
            .state(EnforcementState.AWAITING_BAILIFF_ALLOCATION).build();
        assertThat(BailiffAssignmentPolicy.isEligible(application)).isFalse();
        application.setWarrantDetails(new WarrantEntity());
        application.setWritDetails(new WritEntity());
        assertThat(BailiffAssignmentPolicy.isEligible(application)).isFalse();
        assertThat(BailiffAssignmentPolicy.isEligible(null)).isFalse();
    }
}
