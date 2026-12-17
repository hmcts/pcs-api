package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.BailiffDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.AllocatedBailiff;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.BailiffAllocationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WritEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.BailiffAllocationRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoleService;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoles;
import uk.gov.hmcts.reform.pcs.ccd.type.StaffUser;
import uk.gov.hmcts.reform.pcs.exception.BailiffAssignmentException;
import uk.gov.hmcts.reform.pcs.exception.StaffLookupException;
import uk.gov.hmcts.reform.pcs.reference.api.RdCaseworkerApi.Profile;
import uk.gov.hmcts.reform.pcs.reference.api.RdCaseworkerApi.WorkArea;
import uk.gov.hmcts.reform.pcs.reference.service.StaffProfileService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.BailiffAssignmentService.NOT_PROVIDED;
import static uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.BailiffAssignmentService.SELECT_BAILIFF;
import static uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.BailiffAssignmentService.UNAVAILABLE_APPLICATION;
import static uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.BailiffAssignmentService.UNAVAILABLE_STAFF;

@ExtendWith(MockitoExtension.class)
class BailiffAssignmentServiceTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final UUID APPLICATION_ID = UUID.randomUUID();
    private static final String ALEX = "11111111-1111-4111-8111-111111111111";
    private static final String SAM = "22222222-2222-4222-8222-222222222222";

    private static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");

    @Mock
    private EntityManager entityManager;
    @Mock
    private Clock utcClock;
    @Mock
    private FeatureToggleService flags;
    @Mock
    private UserRoleService userRoleService;
    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private EnforcementOrderRepository repository;
    @Mock
    private BailiffAllocationRepository allocations;
    @Mock
    private StaffProfileService staff;
    @Mock
    private BailiffRoleService bailiffRoles;
    @InjectMocks
    private BailiffAssignmentService service;

    private EnforcementApplicationEntity application;
    private BailiffAllocationEntity allocation;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(flags.isEnabled(FeatureFlag.ALLOCATE_ENFORCEMENT_CASE)).thenReturn(true);
        org.mockito.Mockito.lenient().when(userRoleService.getCurrentUserCaseRoles(CASE_REFERENCE))
            .thenReturn(new UserRoles("operator", List.of("bailiff-admin")));
        org.mockito.Mockito.lenient().when(bailiffRoles.findRole(org.mockito.ArgumentMatchers.anyString()))
            .thenReturn(Optional.of("bailiff-admin"));
        application = eligible(APPLICATION_ID);
        allocation = BailiffAllocationEntity.builder().enfWarrant(application.getWarrantDetails())
            .allocatedBailiff(ALEX).startDate(NOW.minusSeconds(3600)).build();
        org.mockito.Mockito.lenient().when(utcClock.instant()).thenReturn(NOW);
        org.mockito.Mockito.lenient().when(pcsCaseService.loadCase(CASE_REFERENCE))
            .thenReturn(PcsCaseEntity.builder()
            .enforcementApplications(Set.of(application)).build());
    }

    @Test
    void startRestoresTheSavedSelectionWithoutUpdatingAnything() {
        allocation.setAllocatedBailiff(ALEX);
        when(allocations.findByEnfWarrantIdAndEndDateIsNull(42))
            .thenReturn(Optional.of(allocation));
        var data = service.start(CASE_REFERENCE, PCSCase.builder().build());
        assertThat(data.getBailiffAssignmentApplicationId()).isEqualTo(APPLICATION_ID);
        assertThat(data.getBailiffDetails()).isEqualTo(new BailiffDetails(new StaffUser(ALEX), null));
        verifyNoInteractions(repository, staff);
    }

    @Test
    void startClearsAnUnrelatedClientSelectionForAnUnallocatedApplication() {
        var data = selection(SAM);
        service.start(CASE_REFERENCE, data);
        assertThat(data.getBailiffDetails()).isEqualTo(new BailiffDetails());
        verifyNoInteractions(repository, staff);
    }

    @Test
    void continuingFetchesEmailAndChangingSelectionReplacesItWithoutSaving() {
        when(staff.findByIdamId(ALEX)).thenReturn(Optional.of(profile(ALEX, "Alex", "alex@example.test")));
        when(staff.findByIdamId(SAM)).thenReturn(Optional.of(profile(SAM, "Sam", "sam@example.test")));
        var data = selection(ALEX);
        service.refresh(CASE_REFERENCE, data);
        assertThat(data.getBailiffDetails().getEmail()).isEqualTo("alex@example.test");
        data.getBailiffDetails().setName(new StaffUser(SAM));
        service.refresh(CASE_REFERENCE, data);
        assertThat(data.getBailiffDetails().getEmail()).isEqualTo("sam@example.test");
        verifyNoInteractions(repository);
    }

    @Test
    void missingEmailIsDisplayedAsNotProvidedAndDoesNotBlockAllocation() {
        when(staff.findByIdamId(ALEX)).thenReturn(Optional.of(profile(ALEX, "Alex", " ")));
        when(repository.findForAssignment(APPLICATION_ID, CASE_REFERENCE)).thenReturn(Optional.of(application));
        var data = selection(ALEX);
        AllocatedBailiff saved = service.assign(CASE_REFERENCE, data);
        assertThat(data.getBailiffDetails().getEmail()).isEqualTo(NOT_PROVIDED);
        assertThat(saved.email()).isNull();
        var savedAllocation = ArgumentCaptor.forClass(BailiffAllocationEntity.class);
        verify(allocations).save(savedAllocation.capture());
        assertThat(savedAllocation.getValue().getAllocatedBailiff()).isEqualTo(ALEX);
        assertThat(savedAllocation.getValue().getStartDate()).isEqualTo(NOW);
        assertThat(savedAllocation.getValue().getEndDate()).isNull();
    }

    @Test
    void submissionIgnoresClientEmailAndStoresTheAuthoritativeSnapshot() {
        when(staff.findByIdamId(ALEX)).thenReturn(Optional.of(profile(ALEX, " Alex ", " alex@example.test ")));
        when(repository.findForAssignment(APPLICATION_ID, CASE_REFERENCE)).thenReturn(Optional.of(application));
        var data = selection(ALEX);
        data.getBailiffDetails().setEmail("someone-else@example.test");
        AllocatedBailiff saved = service.assign(CASE_REFERENCE, data);
        assertThat(saved).isEqualTo(new AllocatedBailiff(ALEX, "Alex", "Smith", "alex@example.test"));
        assertThat(application.getState()).isEqualTo(EnforcementState.AWAITING_SCHEDULING);
        verify(allocations).save(org.mockito.ArgumentMatchers.argThat(row ->
            ALEX.equals(row.getAllocatedBailiff()) && row.getEnfWarrant() == application.getWarrantDetails()
                && "Alex Smith".equals(row.getBailiffName()) && "alex@example.test".equals(row.getBailiffEmail())
                && "bailiff-admin".equals(row.getBailiffRole())));
    }

    @Test
    void missingSelectionIsRejectedWithoutCallingRd() {
        var data = selection(null);
        assertThatThrownBy(() -> service.refresh(CASE_REFERENCE, data))
            .isInstanceOf(BailiffAssignmentException.class).hasMessage(SELECT_BAILIFF);
        verifyNoInteractions(staff, repository);
    }

    @Test
    void lookupFailureClearsThePreviousEmailAndDoesNotSave() {
        when(staff.findByIdamId(SAM)).thenThrow(new StaffLookupException("Lookup failed"));
        var data = selection(SAM);
        data.getBailiffDetails().setEmail("alex@example.test");
        assertThatThrownBy(() -> service.refresh(CASE_REFERENCE, data)).isInstanceOf(StaffLookupException.class);
        assertThat(data.getBailiffDetails().getEmail()).isNull();
        verifyNoInteractions(repository);
    }

    @Test
    void anUnknownStaffMemberIsRejectedAndTheirPreviousEmailIsCleared() {
        when(staff.findByIdamId(SAM)).thenReturn(Optional.empty());
        var data = selection(SAM);
        data.getBailiffDetails().setEmail("alex@example.test");
        assertThatThrownBy(() -> service.refresh(CASE_REFERENCE, data))
            .isInstanceOf(BailiffAssignmentException.class).hasMessage(UNAVAILABLE_STAFF);
        assertThat(data.getBailiffDetails().getEmail()).isNull();
        verifyNoInteractions(repository);
    }

    @Test
    void anIncompleteStaffNameIsRejected() {
        when(staff.findByIdamId(ALEX)).thenReturn(Optional.of(profile(ALEX, "", "alex@example.test")));
        assertThatThrownBy(() -> service.refresh(CASE_REFERENCE, selection(ALEX)))
            .isInstanceOf(BailiffAssignmentException.class).hasMessage(UNAVAILABLE_STAFF);
    }

    @Test
    void anApplicationFromAnotherCaseIsRejectedBeforeLookup() {
        var data = selection(ALEX);
        data.setBailiffAssignmentApplicationId(UUID.randomUUID());
        assertThatThrownBy(() -> service.assign(CASE_REFERENCE, data))
            .isInstanceOf(BailiffAssignmentException.class).hasMessage(UNAVAILABLE_APPLICATION);
        verifyNoInteractions(staff, repository);
    }

    @Test
    void doesNotChooseAnArbitraryApplicationWhenSeveralAreEligible() {
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(PcsCaseEntity.builder()
            .enforcementApplications(Set.of(application, eligible(UUID.randomUUID()))).build());
        assertThatThrownBy(() -> service.start(CASE_REFERENCE, PCSCase.builder().build()))
            .isInstanceOf(BailiffAssignmentException.class).hasMessage(UNAVAILABLE_APPLICATION);
        verifyNoInteractions(staff, repository);
    }

    @Test
    void rechecksApplicationEligibilityUnderTheLockBeforeSaving() {
        when(staff.findByIdamId(ALEX)).thenReturn(Optional.of(profile(ALEX, "Alex", "alex@example.test")));
        var changed = eligible(APPLICATION_ID);
        changed.setState(EnforcementState.CASE_PROGRESSION);
        when(repository.findForAssignment(APPLICATION_ID, CASE_REFERENCE)).thenReturn(Optional.of(changed));
        assertThatThrownBy(() -> service.assign(CASE_REFERENCE, selection(ALEX)))
            .isInstanceOf(BailiffAssignmentException.class).hasMessage(UNAVAILABLE_APPLICATION);
        verify(repository, never()).save(changed);
    }

    @Test
    void doesNotAllocateAWrit() {
        application.setWarrantDetails(null);
        application.setWritDetails(new WritEntity());
        assertThatThrownBy(() -> service.start(CASE_REFERENCE, PCSCase.builder().build()))
            .isInstanceOf(BailiffAssignmentException.class).hasMessage(UNAVAILABLE_APPLICATION);
        verifyNoInteractions(repository, staff);
    }

    @Test
    void firstAllocationCreatesAnActiveRecordWithoutSchedulingDetails() {
        when(staff.findByIdamId(ALEX)).thenReturn(Optional.of(profile(ALEX, "Alex", "alex@example.test")));
        when(repository.findForAssignment(APPLICATION_ID, CASE_REFERENCE)).thenReturn(Optional.of(application));
        service.assign(CASE_REFERENCE, selection(ALEX));
        verify(allocations).save(org.mockito.ArgumentMatchers.argThat(row ->
            ALEX.equals(row.getAllocatedBailiff()) && NOW.equals(row.getStartDate()) && row.getEndDate() == null));
    }

    @Test
    void selectingTheSameBailiffPreservesTheOriginalStartDate() {
        when(staff.findByIdamId(ALEX)).thenReturn(Optional.of(profile(ALEX, "Alex", "alex@example.test")));
        when(repository.findForAssignment(APPLICATION_ID, CASE_REFERENCE)).thenReturn(Optional.of(application));
        when(allocations.findByEnfWarrantIdAndEndDateIsNull(42)).thenReturn(Optional.of(allocation));
        service.assign(CASE_REFERENCE, selection(ALEX));
        assertThat(allocation.getStartDate()).isEqualTo(NOW.minusSeconds(3600));
        assertThat(allocation.getEndDate()).isNull();
        verify(allocations, never()).save(org.mockito.ArgumentMatchers.any());
        verify(allocations, never()).saveAndFlush(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void legacyNumericIdamIdsAreStoredAsText() {
        String legacyId = "1245";
        when(staff.findByIdamId(legacyId)).thenReturn(Optional.of(profile(legacyId, "Alex", "alex@example.test")));
        when(repository.findForAssignment(APPLICATION_ID, CASE_REFERENCE)).thenReturn(Optional.of(application));
        service.assign(CASE_REFERENCE, selection(legacyId));
        verify(allocations).save(org.mockito.ArgumentMatchers.argThat(
            row -> legacyId.equals(row.getAllocatedBailiff())));
    }

    @Test
    void disabledFeatureBlocksStartContinueAndSubmitBeforeReadingOrWritingCaseData() {
        when(flags.isEnabled(FeatureFlag.ALLOCATE_ENFORCEMENT_CASE)).thenReturn(false);
        var data = selection(ALEX);
        assertThatThrownBy(() -> service.start(CASE_REFERENCE, data))
            .isInstanceOf(BailiffAssignmentException.class).hasMessage(BailiffAssignmentService.NOT_AVAILABLE);
        assertThatThrownBy(() -> service.refresh(CASE_REFERENCE, data))
            .isInstanceOf(BailiffAssignmentException.class).hasMessage(BailiffAssignmentService.NOT_AVAILABLE);
        assertThatThrownBy(() -> service.assign(CASE_REFERENCE, data))
            .isInstanceOf(BailiffAssignmentException.class).hasMessage(BailiffAssignmentService.NOT_AVAILABLE);
        verifyNoInteractions(staff, bailiffRoles, repository, allocations, pcsCaseService, userRoleService);
    }

    @Test
    void reassignmentDoesNotMoveAnApplicationBackFromAPropertyVisit() {
        application.setState(EnforcementState.AWAITING_PROPERTY_VISIT);
        when(staff.findByIdamId(SAM)).thenReturn(Optional.of(profile(SAM, "Sam", "sam@example.test")));
        when(repository.findForAssignment(APPLICATION_ID, CASE_REFERENCE)).thenReturn(Optional.of(application));
        when(allocations.findByEnfWarrantIdAndEndDateIsNull(42))
            .thenReturn(Optional.of(allocation));
        service.assign(CASE_REFERENCE, selection(SAM));
        assertThat(application.getState()).isEqualTo(EnforcementState.AWAITING_PROPERTY_VISIT);
        verify(repository, never()).save(application);
        assertThat(allocation.getAllocatedBailiff()).isEqualTo(ALEX);
        assertThat(allocation.getEndDate()).isEqualTo(NOW);
        verify(allocations).saveAndFlush(allocation);
        verify(allocations).save(org.mockito.ArgumentMatchers.argThat(row ->
            SAM.equals(row.getAllocatedBailiff()) && NOW.equals(row.getStartDate()) && row.getEndDate() == null));
    }

    @Test
    void continueRejectsStaffWithoutAnEligibleRoleBeforeCya() {
        when(staff.findByIdamId(ALEX)).thenReturn(Optional.of(profile(ALEX, "Alex", "alex@example.test")));
        when(bailiffRoles.findRole(ALEX)).thenReturn(Optional.empty());
        var data = selection(ALEX);
        assertThatThrownBy(() -> service.refresh(CASE_REFERENCE, data))
            .isInstanceOf(BailiffAssignmentException.class).hasMessage(UNAVAILABLE_STAFF);
        assertThat(data.getBailiffDetails().getEmail()).isNull();
        verifyNoInteractions(repository, allocations);
    }

    @Test
    void continueHandlesRoleLookupFailureWithoutReturningAStaleEmail() {
        when(staff.findByIdamId(ALEX)).thenReturn(Optional.of(profile(ALEX, "Alex", "alex@example.test")));
        when(bailiffRoles.findRole(ALEX)).thenThrow(new StaffLookupException("Lookup failed"));
        var data = selection(ALEX);
        assertThatThrownBy(() -> service.refresh(CASE_REFERENCE, data)).isInstanceOf(StaffLookupException.class);
        assertThat(data.getBailiffDetails().getEmail()).isNull();
        verifyNoInteractions(repository, allocations);
    }

    @Test
    void unavailableSelectedRolePreventsAllocation() {
        when(staff.findByIdamId(ALEX)).thenReturn(Optional.of(profile(ALEX, "Alex", "alex@example.test")));
        when(bailiffRoles.findRole(ALEX)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.assign(CASE_REFERENCE, selection(ALEX)))
            .isInstanceOf(BailiffAssignmentException.class).hasMessage(UNAVAILABLE_STAFF);
        verifyNoInteractions(repository, allocations);
    }

    @Test
    void roleLookupFailureDoesNotChangeTheExistingAllocation() {
        when(staff.findByIdamId(SAM)).thenReturn(Optional.of(profile(SAM, "Sam", "sam@example.test")));
        when(bailiffRoles.findRole(SAM)).thenThrow(new StaffLookupException("Lookup failed"));
        assertThatThrownBy(() -> service.assign(CASE_REFERENCE, selection(SAM)))
            .isInstanceOf(StaffLookupException.class);
        assertThat(allocation.getEndDate()).isNull();
        verifyNoInteractions(repository, allocations);
    }

    @Test
    void disablingAllocationDuringLookupPreventsDatabaseChanges() {
        when(flags.isEnabled(FeatureFlag.ALLOCATE_ENFORCEMENT_CASE)).thenReturn(true, false);
        when(staff.findByIdamId(ALEX)).thenReturn(Optional.of(profile(ALEX, "Alex", "alex@example.test")));
        when(repository.findForAssignment(APPLICATION_ID, CASE_REFERENCE)).thenReturn(Optional.of(application));
        assertThatThrownBy(() -> service.assign(CASE_REFERENCE, selection(ALEX)))
            .isInstanceOf(BailiffAssignmentException.class).hasMessage(BailiffAssignmentService.NOT_AVAILABLE);
        assertThat(application.getState()).isEqualTo(EnforcementState.AWAITING_BAILIFF_ALLOCATION);
        verifyNoInteractions(allocations);
        verify(repository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    private static PCSCase selection(String id) {
        return PCSCase.builder().bailiffAssignmentApplicationId(APPLICATION_ID)
            .bailiffDetails(new BailiffDetails(new StaffUser(id), null)).build();
    }

    private static Profile profile(String id, String firstName, String email) {
        return new Profile(id, firstName, "Smith", email, "false", List.of(new WorkArea("AAA3")));
    }

    private static EnforcementApplicationEntity eligible(UUID id) {
        return EnforcementApplicationEntity.builder().id(id).state(EnforcementState.AWAITING_BAILIFF_ALLOCATION)
            .warrantDetails(WarrantEntity.builder().id(42).build()).build();
    }
}
