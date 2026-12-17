package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.BailiffDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.AllocatedBailiff;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.BailiffAllocationEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.BailiffAllocationRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoleService;
import uk.gov.hmcts.reform.pcs.ccd.type.StaffUser;
import uk.gov.hmcts.reform.pcs.exception.BailiffAssignmentException;
import uk.gov.hmcts.reform.pcs.reference.service.StaffProfileService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Clock;
import java.util.Set;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.AWAITING_BAILIFF_ALLOCATION;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.AWAITING_SCHEDULING;

@Service
@RequiredArgsConstructor
public class BailiffAssignmentService {

    public static final String NOT_AVAILABLE = "Assigning cases is not available.";
    public static final String NOT_PROVIDED = "Not provided";
    public static final String SELECT_BAILIFF = "Select a bailiff";
    public static final String UNAVAILABLE_STAFF =
        "The selected bailiff is unavailable. Search for and select a bailiff again.";
    public static final String UNAVAILABLE_APPLICATION =
        "The enforcement application is no longer available for assignment. Cancel and return to the case summary.";

    public static final String NOT_AUTHORISED = "You do not have permission to assign this case.";
    private static final Set<String> ASSIGNMENT_ROLES = Set.of(UserRole.BAILIFF_ADMIN.getRole(),
        UserRole.HEARING_CENTRE_ADMIN.getRole(), UserRole.HEARING_CENTRE_TEAM_LEADER.getRole());

    private final EntityManager entityManager;
    private final FeatureToggleService featureToggleService;
    private final UserRoleService userRoleService;
    private final PcsCaseService pcsCaseService;
    private final EnforcementOrderRepository enforcementOrderRepository;
    private final BailiffAllocationRepository bailiffAllocationRepository;
    private final Clock utcClock;
    private final StaffProfileService staffProfileService;
    private final BailiffRoleService bailiffRoleService;

    @Transactional(readOnly = true)
    public PCSCase start(long caseReference, PCSCase caseData) {
        EnforcementApplicationEntity application = applicationFor(caseReference);
        caseData.setBailiffAssignmentApplicationId(application.getId());
        String allocatedId = bailiffAllocationRepository
            .findByEnfWarrantIdAndEndDateIsNull(application.getWarrantDetails().getId())
            .map(BailiffAllocationEntity::getAllocatedBailiff).orElse(null);
        // Pre-select the current bailiff. Name and email are looked up from RD on Continue.
        caseData.setBailiffDetails(StringUtils.hasText(allocatedId)
            ? new BailiffDetails(new StaffUser(allocatedId), null) : new BailiffDetails());
        return caseData;
    }

    @Transactional(readOnly = true)
    public AllocatedBailiff refresh(long caseReference, PCSCase caseData) {
        checkApplication(caseReference, caseData.getBailiffAssignmentApplicationId());
        AllocatedBailiff allocated = resolveSelection(caseData);
        try {
            resolveRole(allocated.idamId());
            checkEnabled();
        } catch (RuntimeException ex) {
            // Clear the email so an old one is not shown when the check fails.
            caseData.getBailiffDetails().setEmail(null);
            throw ex;
        }
        return allocated;
    }

    @Transactional
    public AllocatedBailiff assign(long caseReference, PCSCase caseData) {
        UUID applicationId = caseData.getBailiffAssignmentApplicationId();
        checkApplication(caseReference, applicationId);
        AllocatedBailiff allocated = resolveSelection(caseData);
        final String role = resolveRole(allocated.idamId());
        // Lock the application and check it again, as it may have changed during the RD/RAS calls.
        EnforcementApplicationEntity application = enforcementOrderRepository
            .findForAssignment(applicationId, caseReference)
            .orElseThrow(() -> new BailiffAssignmentException(UNAVAILABLE_APPLICATION));
        // Refresh so we check the locked row, not the copy loaded earlier.
        entityManager.refresh(application);
        if (!BailiffAssignmentPolicy.isEligible(application)) {
            throw new BailiffAssignmentException(UNAVAILABLE_APPLICATION);
        }
        checkEnabled();
        recordAllocation(application, allocated, role);
        if (application.getState() == AWAITING_BAILIFF_ALLOCATION) {
            application.setState(AWAITING_SCHEDULING);
            enforcementOrderRepository.save(application);
        }
        return allocated;
    }

    private void recordAllocation(EnforcementApplicationEntity application, AllocatedBailiff allocated, String role) {
        var warrant = application.getWarrantDetails();
        var current = bailiffAllocationRepository.findByEnfWarrantIdAndEndDateIsNull(warrant.getId());
        if (current.filter(allocation -> allocated.idamId().equals(allocation.getAllocatedBailiff())).isPresent()) {
            return;
        }
        var now = utcClock.instant();
        current.ifPresent(allocation -> {
            allocation.setEndDate(now);
            // Save the end date first, or the one-active-allocation index rejects the new row.
            bailiffAllocationRepository.saveAndFlush(allocation);
        });
        bailiffAllocationRepository.save(BailiffAllocationEntity.builder()
            .enfWarrant(warrant).allocatedBailiff(allocated.idamId())
            .bailiffName(allocated.fullName()).bailiffEmail(allocated.email()).bailiffRole(role)
            .startDate(now).build());
    }

    private AllocatedBailiff resolveSelection(PCSCase caseData) {
        BailiffDetails details = caseData.getBailiffDetails();
        StaffUser selection = details == null ? null : details.getName();
        if (details != null) {
            details.setEmail(null);
        }
        if (selection == null || !StringUtils.hasText(selection.getIdamId())) {
            throw new BailiffAssignmentException(SELECT_BAILIFF);
        }
        var profile = staffProfileService.findByIdamId(selection.getIdamId())
            .filter(staff -> StringUtils.hasText(staff.firstName()) && StringUtils.hasText(staff.lastName()))
            .orElseThrow(() -> new BailiffAssignmentException(UNAVAILABLE_STAFF));
        String email = StringUtils.hasText(profile.email()) ? profile.email().strip() : null;
        AllocatedBailiff allocated = new AllocatedBailiff(profile.id(), profile.firstName().strip(),
            profile.lastName().strip(), email);
        details.setName(new StaffUser(allocated.idamId()));
        details.setEmail(displayEmail(email));
        return allocated;
    }

    private String resolveRole(String idamId) {
        return bailiffRoleService.findRole(idamId)
            .orElseThrow(() -> new BailiffAssignmentException(UNAVAILABLE_STAFF));
    }

    private void checkApplication(long caseReference, UUID expectedId) {
        if (expectedId == null || !expectedId.equals(applicationFor(caseReference).getId())) {
            throw new BailiffAssignmentException(UNAVAILABLE_APPLICATION);
        }
    }

    private void checkEnabled() {
        if (!featureToggleService.isEnabled(FeatureFlag.ALLOCATE_ENFORCEMENT_CASE)) {
            throw new BailiffAssignmentException(NOT_AVAILABLE);
        }
    }

    private EnforcementApplicationEntity applicationFor(long caseReference) {
        checkEnabled();
        if (userRoleService.getCurrentUserCaseRoles(caseReference).roles().stream()
            .noneMatch(ASSIGNMENT_ROLES::contains)) {
            throw new BailiffAssignmentException(NOT_AUTHORISED);
        }
        var applications = BailiffAssignmentPolicy.eligibleApplications(pcsCaseService.loadCase(caseReference));
        if (applications.size() != 1) {
            throw new BailiffAssignmentException(UNAVAILABLE_APPLICATION);
        }
        return applications.getFirst();
    }

    private static String displayEmail(String email) {
        return StringUtils.hasText(email) ? email : NOT_PROVIDED;
    }
}
