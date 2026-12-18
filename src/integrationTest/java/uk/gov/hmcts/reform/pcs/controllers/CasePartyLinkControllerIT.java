package uk.gov.hmcts.reform.pcs.controllers;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.reform.ccd.client.CaseAssignmentApi;
import uk.gov.hmcts.reform.ccd.client.model.CaseAssignmentUserRolesRequest;
import uk.gov.hmcts.reform.ccd.client.model.CaseAssignmentUserRolesResponse;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.idam.IdamUserInfoApi;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PartyAccessCodeEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyAccessCodeRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.ccd.sdk.type.FlagDetail;
import uk.gov.hmcts.ccd.sdk.type.FlagVisibility;
import uk.gov.hmcts.ccd.sdk.type.Flags;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.PartySupport;
import uk.gov.hmcts.reform.pcs.ccd.entity.CasePartyFlagEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.FlagRefDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.FlagRefDataRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import java.util.ArrayList;
import uk.gov.hmcts.reform.pcs.model.ValidateAccessCodeRequest;
import uk.gov.hmcts.reform.pcs.service.PartyAccessCodeHashingService;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.reform.pcs.controllers.CaseCreationHelper.ACCESS_CODE;

@PcsCcdEventTest
@DisplayName("CasePartyLinkController Integration Tests")
class CasePartyLinkControllerIT extends AbstractPostgresContainerIT {

    private static final String AUTH_HEADER = "Bearer test-token";
    private static final String SERVICE_AUTH_HEADER = "ServiceAuthToken";
    private static final String SERVICE_AUTHORIZATION = "ServiceAuthorization";
    private static final String USER_ID = "123e4567-e89b-12d3-a456-426614174001";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CaseCreationHelper caseCreationHelper;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PcsCaseRepository pcsCaseRepository;

    @Autowired
    private PartyAccessCodeRepository partyAccessCodeRepository;


    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private IdamUserInfoApi idamUserInfoApi;

    @Autowired
    private CaseAssignmentApi caseAssignmentApi;

    @Autowired
    private PartyAccessCodeHashingService partyAccessCodeHashingService;

    @Autowired
    private PcsCaseService pcsCaseService;

    @Autowired
    private FlagRefDataRepository flagRefDataRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        // Every test links as USER_ID, so start each one with no rejected attempts counted.
        jdbcTemplate.update("DELETE FROM access_code_attempt");

        UserInfo userInfo = UserInfo.builder().uid(USER_ID.toString()).build();
        doReturn(userInfo).when(idamUserInfoApi).getUserInfo(anyString());

        // Mock CaseAssignmentApi for all tests
        CaseAssignmentUserRolesResponse mockedResponse = CaseAssignmentUserRolesResponse.builder()
            .statusMessage("Case-User-Role assignments created successfully").build();
        doReturn(mockedResponse).when(caseAssignmentApi).addCaseUserRoles(
            anyString(),
            anyString(),
            any(CaseAssignmentUserRolesRequest.class)
        );
    }

    @Test
    @DisplayName("Review support request should persist the decision against the requested flag only")
    @Transactional
    void shouldPersistReviewedSupportDecisionAgainstRequestedFlagOnly() {
        long caseReference = 98765L;
        PcsCaseEntity caseEntity =
            caseCreationHelper.createTestCaseWithParty(
                caseReference, UUID.randomUUID().toString(), PartyRole.DEFENDANT);
        PartyEntity party = caseEntity.getParties().iterator().next();

        FlagRefDataEntity refData = flagRefDataRepository.save(FlagRefDataEntity.builder()
            .flagCode("RA0042")
            .flagName("Sign Language Interpreter")
            .build());

        party.setDefendantFlags(new ArrayList<>(List.of(
            supportFlag("Requested", FlagVisibility.EXTERNAL, refData, party),
            supportFlag("Active", FlagVisibility.EXTERNAL, refData, party),
            supportFlag("Requested", FlagVisibility.INTERNAL, refData, party))));
        pcsCaseRepository.saveAndFlush(caseEntity);

        List<CasePartyFlagEntity> saved = persistedFlags(caseReference);
        final UUID requestedId = flagByStatusAndVisibility(saved, "Requested", FlagVisibility.EXTERNAL);
        final UUID activeId = flagByStatusAndVisibility(saved, "Active", FlagVisibility.EXTERNAL);
        final UUID internalId = flagByStatusAndVisibility(saved, "Requested", FlagVisibility.INTERNAL);

        pcsCaseService.patchReviewedSupportFlags(
            caseReference,
            reviewedSupport(party.getId(), requestedId, "Not approved", "Cannot be accommodated"));
        pcsCaseRepository.flush();

        List<CasePartyFlagEntity> persisted = persistedFlags(caseReference);

        assertThat(persisted).hasSize(3);
        assertThat(flagById(persisted, requestedId).getDefaultStatus()).isEqualTo("Not approved");
        assertThat(flagById(persisted, requestedId).getFlagUpdateComment())
            .isEqualTo("Cannot be accommodated");
        assertThat(flagById(persisted, activeId).getDefaultStatus()).isEqualTo("Active");
        assertThat(flagById(persisted, internalId).getDefaultStatus()).isEqualTo("Requested");
    }

    @Test
    @DisplayName("Review support request should not let an already active flag be changed")
    @Transactional
    void shouldNotAllowAnActiveFlagToBeChangedThroughTheReviewEvent() {
        long caseReference = 98766L;
        PcsCaseEntity caseEntity =
            caseCreationHelper.createTestCaseWithParty(
                caseReference, UUID.randomUUID().toString(), PartyRole.DEFENDANT);
        PartyEntity party = caseEntity.getParties().iterator().next();

        FlagRefDataEntity refData = flagRefDataRepository.save(FlagRefDataEntity.builder()
            .flagCode("RA0013")
            .flagName("Assistance dog")
            .build());

        party.setDefendantFlags(new ArrayList<>(List.of(
            supportFlag("Active", FlagVisibility.EXTERNAL, refData, party))));
        pcsCaseRepository.saveAndFlush(caseEntity);

        UUID activeId = flagByStatusAndVisibility(persistedFlags(caseReference), "Active", FlagVisibility.EXTERNAL);

        pcsCaseService.patchReviewedSupportFlags(
            caseReference,
            reviewedSupport(party.getId(), activeId, "Inactive", "Attempted change"));
        pcsCaseRepository.flush();

        assertThat(flagById(persistedFlags(caseReference), activeId).getDefaultStatus()).isEqualTo("Active");
    }

    private List<CasePartyFlagEntity> persistedFlags(long caseReference) {
        return pcsCaseRepository.findByCaseReference(caseReference).orElseThrow()
            .getParties().iterator().next().getDefendantFlags();
    }

    private UUID flagByStatusAndVisibility(List<CasePartyFlagEntity> flags, String status,
                                           FlagVisibility visibility) {
        return flags.stream()
            .filter(flag -> status.equals(flag.getDefaultStatus())
                && visibility.getValue().equals(flag.getVisibility()))
            .map(CasePartyFlagEntity::getId)
            .findFirst()
            .orElseThrow();
    }

    private CasePartyFlagEntity flagById(List<CasePartyFlagEntity> flags, UUID flagId) {
        return flags.stream()
            .filter(flag -> flagId.equals(flag.getId()))
            .findFirst()
            .orElseThrow();
    }

    private List<ListValue<PartySupport>> reviewedSupport(UUID partyId, UUID flagId,
                                                          String status, String reason) {
        return List.of(ListValue.<PartySupport>builder()
            .id(partyId.toString())
            .value(PartySupport.builder()
                .supportFlags(Flags.builder()
                    .details(List.of(ListValue.<FlagDetail>builder()
                        .id(flagId.toString())
                        .value(FlagDetail.builder()
                            .status(status)
                            .flagUpdateComment(reason)
                            .build())
                        .build()))
                    .build())
                .build())
            .build());
    }

    private CasePartyFlagEntity supportFlag(String status, FlagVisibility visibility,
                                            FlagRefDataEntity refData, PartyEntity party) {
        CasePartyFlagEntity flag = new CasePartyFlagEntity();
        flag.setDefaultStatus(status);
        flag.setVisibility(visibility.getValue());
        flag.setFlagRefData(refData);
        flag.setPaths("1:Party");
        flag.setParty(party);
        return flag;
    }

    @Test
    @DisplayName("Should successfully validate and link party with valid access code")
    void shouldSuccessfullyValidateAndLinkPartyWithValidAccessCode() throws Exception {
        // Given
        long caseReference = 12345L;
        seedCcdCase(caseReference);
        PcsCaseEntity caseEntity = caseCreationHelper.createTestCaseWithParty(
            caseReference, null,
            PartyRole.DEFENDANT
        );
        String accessCode = caseCreationHelper.createPartyAccessCode(
            caseEntity,
            caseCreationHelper.getDefendants(caseEntity).getFirst().getId()
        );

        ValidateAccessCodeRequest request = new ValidateAccessCodeRequest(accessCode);

        // When/Then
        mockMvc.perform(post("/cases/{caseReference}/validate-access-code", caseReference)
                            .header(AUTHORIZATION, AUTH_HEADER)
                            .header(SERVICE_AUTHORIZATION, SERVICE_AUTH_HEADER)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(content().string(""));

        // Verify defendant is linked in database
        PcsCaseEntity updatedCase = loadCase(caseReference);
        assertThat(caseCreationHelper.getDefendants(updatedCase).getFirst().getIdamId()).isEqualTo(USER_ID);
        assertThat(events.history(caseReference).getLast().eventId()).isEqualTo("defendantLinkedToCase");
    }

    @Test
    @DisplayName("Should call IdamUserInfoApi with the exact Authorization header value")
    void shouldCallIdamUserInfoApiWithExactAuthHeader() throws Exception {
        // Given
        long caseReference = 12355L;
        seedCcdCase(caseReference);
        PcsCaseEntity caseEntity = caseCreationHelper
            .createTestCaseWithParty(caseReference, null, PartyRole.DEFENDANT);
        String accessCode = caseCreationHelper.createPartyAccessCode(
            caseEntity,
            caseCreationHelper.getDefendants(caseEntity).getFirst().getId()
        );

        ValidateAccessCodeRequest request = new ValidateAccessCodeRequest(accessCode);

        // When
        mockMvc.perform(post("/cases/{caseReference}/validate-access-code", caseReference)
                            .header(AUTHORIZATION, AUTH_HEADER)
                            .header(SERVICE_AUTHORIZATION, SERVICE_AUTH_HEADER)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk());

        verify(idamUserInfoApi).getUserInfo(eq(AUTH_HEADER));
    }

    @Test
    @DisplayName("Should return 404 when case not found")
    void shouldReturn404WhenCaseNotFound() throws Exception {
        // Given
        long nonExistentCaseReference = 99999L;
        ValidateAccessCodeRequest request = new ValidateAccessCodeRequest(ACCESS_CODE);

        // When/Then
        mockMvc.perform(post("/cases/{caseReference}/validate-access-code", nonExistentCaseReference)
                            .header(AUTHORIZATION, AUTH_HEADER)
                            .header(SERVICE_AUTHORIZATION, SERVICE_AUTH_HEADER)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Should return 404 when party is not a defendant")
    void shouldReturn404WhenPartyIsNotDefendant() throws Exception {
        // Given
        long caseReference = 12354L;
        seedCcdCase(caseReference);
        PcsCaseEntity caseEntity = caseCreationHelper.createTestCaseWithParty(caseReference, null,
                                                                              PartyRole.CLAIMANT);

        PartyEntity party = caseEntity.getClaims()
            .getFirst()
            .getClaimParties()
            .stream()
            .filter(claimPartyEntity -> claimPartyEntity.getRole() == PartyRole.CLAIMANT)
            .map(ClaimPartyEntity::getParty)
            .toList().getFirst();

        String accessCode = caseCreationHelper.createPartyAccessCode(caseEntity, party.getId());

        ValidateAccessCodeRequest request = new ValidateAccessCodeRequest(accessCode);

        // When/Then
        mockMvc.perform(post("/cases/{caseReference}/validate-access-code", caseReference)
                            .header(AUTHORIZATION, AUTH_HEADER)
                            .header(SERVICE_AUTHORIZATION, SERVICE_AUTH_HEADER)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message", is("Party not found")));
    }

    @Test
    @DisplayName("Should return 400 when access code not found")
    void shouldReturn400WhenAccessCodeNotFound() throws Exception {
        // Given
        long caseReference = 12346L;
        seedCcdCase(caseReference);
        caseCreationHelper.createTestCaseWithParty(caseReference, null, PartyRole.DEFENDANT);
        String invalidAccessCode = "INVALIDCODE12";

        ValidateAccessCodeRequest request = new ValidateAccessCodeRequest(invalidAccessCode);

        // When/Then - Updated to expect 400 (BAD_REQUEST) instead of 404
        mockMvc.perform(post("/cases/{caseReference}/validate-access-code", caseReference)
                            .header(AUTHORIZATION, AUTH_HEADER)
                            .header(SERVICE_AUTHORIZATION, SERVICE_AUTH_HEADER)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Should return 429 after five rejected access codes, even for the right code")
    void shouldReturn429AfterFiveRejectedAccessCodes() throws Exception {
        // Given
        long caseReference = 12360L;
        seedCcdCase(caseReference);
        PcsCaseEntity caseEntity = caseCreationHelper.createTestCaseWithParty(
            caseReference, null,
            PartyRole.DEFENDANT
        );
        String accessCode = caseCreationHelper.createPartyAccessCode(
            caseEntity,
            caseCreationHelper.getDefendants(caseEntity).getFirst().getId()
        );

        ValidateAccessCodeRequest wrongCode = new ValidateAccessCodeRequest("WRONGCODE123");
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/cases/{caseReference}/validate-access-code", caseReference)
                                .header(AUTHORIZATION, AUTH_HEADER)
                                .header(SERVICE_AUTHORIZATION, SERVICE_AUTH_HEADER)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(wrongCode)))
                .andExpect(status().isBadRequest());
        }

        // When/Then
        mockMvc.perform(post("/cases/{caseReference}/validate-access-code", caseReference)
                            .header(AUTHORIZATION, AUTH_HEADER)
                            .header(SERVICE_AUTHORIZATION, SERVICE_AUTH_HEADER)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new ValidateAccessCodeRequest(accessCode))))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
            .andExpect(jsonPath("$.message", is("Too many access code attempts")));

        assertThat(caseCreationHelper.getDefendants(loadCase(caseReference)).getFirst().getIdamId()).isNull();
    }

    @Test
    @DisplayName("Should return 429 after five unknown case references")
    void shouldReturn429AfterFiveUnknownCaseReferences() throws Exception {
        // Given
        ValidateAccessCodeRequest request = new ValidateAccessCodeRequest(ACCESS_CODE);
        for (long caseReference = 99990L; caseReference < 99995L; caseReference++) {
            mockMvc.perform(post("/cases/{caseReference}/validate-access-code", caseReference)
                                .header(AUTHORIZATION, AUTH_HEADER)
                                .header(SERVICE_AUTHORIZATION, SERVICE_AUTH_HEADER)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound());
        }

        // When/Then
        mockMvc.perform(post("/cases/{caseReference}/validate-access-code", 99995L)
                            .header(AUTHORIZATION, AUTH_HEADER)
                            .header(SERVICE_AUTHORIZATION, SERVICE_AUTH_HEADER)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
    }

    @Test
    @DisplayName("Should return 409 when access code already used")
    void shouldReturn409WhenAccessCodeAlreadyUsed() throws Exception {
        // Given
        long caseReference = 12347L;
        seedCcdCase(caseReference);
        PcsCaseEntity caseEntity = caseCreationHelper.createTestCaseWithParty(
            caseReference,
            USER_ID,
            PartyRole.DEFENDANT
        );
        String accessCode = caseCreationHelper.createPartyAccessCode(
            caseEntity,
            caseCreationHelper.getDefendants(caseEntity).getFirst().getId()
        );

        ValidateAccessCodeRequest request = new ValidateAccessCodeRequest(accessCode);

        // When/Then - Updated message to match new exception
        mockMvc.perform(post("/cases/{caseReference}/validate-access-code", caseReference)
                            .header(AUTHORIZATION, AUTH_HEADER)
                            .header(SERVICE_AUTHORIZATION, SERVICE_AUTH_HEADER)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message", is("Access code already used")));
    }

    @Test
    @DisplayName("Should return 409 when user ID already linked to another defendant")
    void shouldReturn409WhenUserIdAlreadyLinkedToAnotherDefendant() throws Exception {
        // Given
        long caseReference = 12348L;
        seedCcdCase(caseReference);
        PcsCaseEntity caseEntity = caseCreationHelper
            .createTestCaseWithMultipleDefendants(caseReference, USER_ID, null);
        // Get access code for the second defendant (not yet linked)
        UUID secondDefendantPartyId = caseCreationHelper.getDefendants(caseEntity).get(1).getId();
        String accessCode = caseCreationHelper.createPartyAccessCode(caseEntity, secondDefendantPartyId);

        ValidateAccessCodeRequest request = new ValidateAccessCodeRequest(accessCode);

        // When/Then - Should fail because USER_ID is already linked to first defendant
        mockMvc.perform(post("/cases/{caseReference}/validate-access-code", caseReference)
                            .header(AUTHORIZATION, AUTH_HEADER)
                            .header(SERVICE_AUTHORIZATION, SERVICE_AUTH_HEADER)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message", is("Access code already used")));
    }

    @Test
    @DisplayName("Should return 400 when access code is missing")
    void shouldReturn400WhenAccessCodeIsMissing() throws Exception {
        // Given
        long caseReference = 12349L;
        ValidateAccessCodeRequest request = new ValidateAccessCodeRequest(null);

        // When/Then
        mockMvc.perform(post("/cases/{caseReference}/validate-access-code", caseReference)
                            .header(AUTHORIZATION, AUTH_HEADER)
                            .header(SERVICE_AUTHORIZATION, SERVICE_AUTH_HEADER)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Should return 400 when access code is blank")
    void shouldReturn400WhenAccessCodeIsBlank() throws Exception {
        // Given
        long caseReference = 12350L;
        ValidateAccessCodeRequest request = new ValidateAccessCodeRequest("");

        // When/Then
        mockMvc.perform(post("/cases/{caseReference}/validate-access-code", caseReference)
                            .header(AUTHORIZATION, AUTH_HEADER)
                            .header(SERVICE_AUTHORIZATION, SERVICE_AUTH_HEADER)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Should return 400 when authorization header is missing")
    void shouldReturn400WhenAuthorizationHeaderIsMissing() throws Exception {
        // Given
        long caseReference = 12351L;
        ValidateAccessCodeRequest request = new ValidateAccessCodeRequest(ACCESS_CODE);

        // When/Then - Spring returns 400 for missing required headers
        mockMvc.perform(post("/cases/{caseReference}/validate-access-code", caseReference)
                            .header(SERVICE_AUTHORIZATION, SERVICE_AUTH_HEADER)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Should rollback transaction when exception occurs - no partial data saved")
    void shouldRollbackTransactionWhenExceptionOccurs() throws Exception {
        // Given - Create a case with a defendant that's already linked
        // This will cause an exception when trying to link again
        long caseReference = 12352L;
        seedCcdCase(caseReference);
        PcsCaseEntity caseEntity = caseCreationHelper.createTestCaseWithParty(
            caseReference, USER_ID,
            PartyRole.DEFENDANT
        );
        String accessCode = caseCreationHelper.createPartyAccessCode(
            caseEntity,
            caseCreationHelper.getDefendants(caseEntity).getFirst().getId()
        );

        // Capture the initial state before the failed operation
        PcsCaseEntity caseBefore = loadCase(caseReference);
        String initialIdamUserId = caseCreationHelper.getDefendants(caseBefore).getFirst().getIdamId();

        ValidateAccessCodeRequest request = new ValidateAccessCodeRequest(accessCode);

        // When - Attempt to link (should fail with 409)
        mockMvc.perform(post("/cases/{caseReference}/validate-access-code", caseReference)
                            .header(AUTHORIZATION, AUTH_HEADER)
                            .header(SERVICE_AUTHORIZATION, SERVICE_AUTH_HEADER)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message", is("Access code already used")));

        // Then - Verify transaction rolled back: database state unchanged
        PcsCaseEntity caseAfter = loadCase(caseReference);
        String finalIdamUserId = caseCreationHelper.getDefendants(caseAfter).getFirst().getIdamId();

        // The idamUserId should remain unchanged (transaction rolled back)
        assertThat(finalIdamUserId).isEqualTo(initialIdamUserId);
        assertThat(finalIdamUserId).isEqualTo(USER_ID);
    }

    @Test
    @DisplayName("Should commit transaction when operation succeeds - data persisted correctly")
    void shouldCommitTransactionWhenOperationSucceeds() throws Exception {
        // Given
        long caseReference = 12353L;
        seedCcdCase(caseReference);
        PcsCaseEntity caseEntity = caseCreationHelper.createTestCaseWithParty(caseReference, null,
                                                                              PartyRole.DEFENDANT);
        String accessCode = caseCreationHelper.createPartyAccessCode(
            caseEntity,
            caseCreationHelper.getDefendants(caseEntity).getFirst().getId()
        );

        // Verify initial state - defendant not linked
        PcsCaseEntity caseBefore = loadCase(caseReference);
        assertThat(caseCreationHelper.getDefendants(caseBefore).getFirst().getIdamId()).isNull();

        ValidateAccessCodeRequest request = new ValidateAccessCodeRequest(accessCode);

        // When - Successful linking
        mockMvc.perform(post("/cases/{caseReference}/validate-access-code", caseReference)
                            .header(AUTHORIZATION, AUTH_HEADER)
                            .header(SERVICE_AUTHORIZATION, SERVICE_AUTH_HEADER)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(content().string(""));

        // Then - Verify transaction committed: data persisted
        PcsCaseEntity caseAfter = loadCase(caseReference);
        assertThat(getDefendants(caseAfter).getFirst().getIdamId()).isEqualTo(USER_ID);
    }

    // Helper methods

    /** The CCD case the link's system event is recorded against. */
    private void seedCcdCase(long caseReference) {
        events.caseType().seed(caseReference, State.CASE_ISSUED, PCSCase.builder().build());
    }

    /** The case with its claim parties loaded, as the system event commits outside the test's transaction. */
    private PcsCaseEntity loadCase(long caseReference) {
        return transactionTemplate.execute(status -> {
            PcsCaseEntity pcsCase = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow();
            getDefendants(pcsCase);
            return pcsCase;
        });
    }

    private PcsCaseEntity createTestCaseWithParty(long caseReference, String idamUserId, PartyRole partyRole) {
        PcsCaseEntity caseEntity = new PcsCaseEntity();
        caseEntity.setCaseReference(caseReference);

        ClaimEntity claimEntity = ClaimEntity.builder()
            .build();

        caseEntity.addClaim(claimEntity);

        PartyEntity defendant = new PartyEntity();
        defendant.setIdamId(idamUserId);
        defendant.setFirstName("John");
        defendant.setLastName("Doe");

        caseEntity.addParty(defendant);
        claimEntity.addParty(defendant, partyRole);

        return pcsCaseRepository.save(caseEntity);
    }

    private PcsCaseEntity createTestCaseWithMultipleDefendants(
            long caseReference, String firstIdamUserId, String secondIdamUserId) {
        PcsCaseEntity caseEntity = new PcsCaseEntity();
        caseEntity.setCaseReference(caseReference);

        ClaimEntity claimEntity = ClaimEntity.builder().build();

        caseEntity.addClaim(claimEntity);

        PartyEntity defendant1 = new PartyEntity();
        defendant1.setIdamId(firstIdamUserId);
        defendant1.setFirstName("John");
        defendant1.setLastName("Doe");

        PartyEntity defendant2 = new PartyEntity();
        defendant2.setIdamId(secondIdamUserId);
        defendant2.setFirstName("Jane");
        defendant2.setLastName("Smith");

        caseEntity.addParty(defendant1);
        caseEntity.addParty(defendant2);

        claimEntity.addParty(defendant1, PartyRole.DEFENDANT);
        claimEntity.addParty(defendant2, PartyRole.DEFENDANT);

        return pcsCaseRepository.save(caseEntity);
    }

    private String createPartyAccessCode(PcsCaseEntity caseEntity, UUID partyId) {
        String storedCode = partyAccessCodeHashingService.encodeForStorage(ACCESS_CODE);
        PartyAccessCodeEntity pac = PartyAccessCodeEntity.builder()
            .party(PartyEntity.builder()
                    .id(partyId)
                    .build())
                .pcsCase(caseEntity)
                .code(storedCode)
                .role(PartyRole.DEFENDANT)
                .build();

        partyAccessCodeRepository.save(pac);
        return ACCESS_CODE;
    }

    private List<PartyEntity> getDefendants(PcsCaseEntity pcsCaseEntity) {
        return pcsCaseEntity.getClaims()
            .getFirst()
            .getClaimParties()
            .stream()
            .filter(claimPartyEntity -> claimPartyEntity.getRole() == PartyRole.DEFENDANT)
            .map(ClaimPartyEntity::getParty)
            .toList();
    }

}
