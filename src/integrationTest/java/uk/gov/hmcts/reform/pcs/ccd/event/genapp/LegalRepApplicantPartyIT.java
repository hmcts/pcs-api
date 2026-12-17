package uk.gov.hmcts.reform.pcs.ccd.event.genapp;

import com.google.common.collect.ImmutableSet;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.ConfigBuilderImpl;
import uk.gov.hmcts.ccd.sdk.ResolvedCCDConfig;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.Event;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.AddPartyDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.PartyType;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppType;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.AgreementClaimantLegalRep;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.AgreementDefendantLegalRep;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.XuiGenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.OrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.OrganisationRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.caseworker.manageparty.AddPartyService;
import uk.gov.hmcts.reform.pcs.ccd.service.genapp.GenAppDocumentGenerator;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static uk.gov.hmcts.reform.pcs.ccd.event.genapp.SubmitEventHandler.NOT_REPRESENTING_APPLICANT;

/**
 * A legal representative may name, as a general application's applicant, only a party their organisation represents.
 * A claimant solicitor's organisation is the claimant party's own; a defendant's solicitors are linked
 * to the defendant. The solicitor's organisation comes from Professional Reference Data, which the test answers.
 */
@PcsCcdEventTest
@Transactional
@DisplayName("A legal representative names the applicant of a general application")
class LegalRepApplicantPartyIT extends AbstractPostgresContainerIT {

    @Autowired
    private IssuedCases cases;
    @Autowired
    private OrganisationRepository organisations;
    @Autowired
    private PcsCaseRepository pcsCaseRepository;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private ClaimantMakeAnApplication claimantMakeAnApplication;
    @Autowired
    private MakeAnApplication makeAnApplication;
    @Autowired
    private OrganisationService organisationService;
    @Autowired
    private SecurityContextService securityContextService;
    @Autowired
    private GenAppDocumentGenerator genAppDocumentGenerator;
    @Autowired
    private GenAppWaTaskService genAppWaTaskService;
    @Autowired
    private AddPartyService addPartyService;

    private long caseReference;
    private UUID claimant;
    private UUID defendant;

    @BeforeEach
    void setUp() {
        caseReference = cases.issue();
        Map<String, UUID> parties = linkOrganisations();
        claimant = parties.get(IssuedCases.CLAIMANT);
        defendant = parties.get(IssuedCases.DEFENDANT);

        doReturn(UserInfo.builder().uid(UUID.randomUUID().toString()).name("Sam Solicitor")
                     .roles(List.of("caseworker-pcs-solicitor")).build())
            .when(securityContextService).getCurrentUserDetails();
        doReturn(UUID.randomUUID().toString()).when(securityContextService).getCurrentUserId();
        doNothing().when(genAppDocumentGenerator).createSubmissionDocument(anyLong(), any());
        doNothing().when(genAppWaTaskService).createReviewGenAppTask(anyLong(), any());
        doNothing().when(genAppWaTaskService).createTranslationTaskForGenApp(any());
    }

    @Test
    @DisplayName("a claimant's solicitor makes an application for the claimant")
    void claimantSolicitorAppliesForTheClaimant() {
        solicitorOf(claimantOrganisation());

        SubmitResponse<State> response = submit(claimantMakeAnApplication, EventId.claimantMakeAnApplication,
                                                claimant);

        assertThat(response.getErrors()).isNullOrEmpty();
        assertThat(applicants()).containsExactly(claimant);
    }

    @Test
    @DisplayName("a claimant's solicitor cannot name the defendant as the applicant")
    void claimantSolicitorCannotNameTheDefendant() {
        solicitorOf(claimantOrganisation());

        SubmitResponse<State> response = submit(claimantMakeAnApplication, EventId.claimantMakeAnApplication,
                                                defendant);

        assertThat(response.getErrors()).containsExactly(NOT_REPRESENTING_APPLICANT);
        assertThat(applicants()).isEmpty();
    }

    @Test
    @DisplayName("a claimant's solicitor applies for a claimant a caseworker added, once the first claimant is removed")
    void claimantSolicitorAppliesForAClaimantACaseworkerAdded() {
        solicitorOf(claimantOrganisation());
        cases.update(caseReference, pcsCase -> {
            AddPartyDetails addedClaimant = AddPartyDetails.builder()
                .addPartyType(PartyType.CLAIMANT)
                .claimantFirstName("Added")
                .claimantLastName("Claimant")
                .build();
            addPartyService.addParty(addedClaimant, pcsCase, pcsCase.getClaims().getFirst(), null);
            pcsCase.getParties().stream()
                .filter(party -> claimant.equals(party.getId()))
                .forEach(party -> party.setRemoved(true));
        });
        UUID addedClaimant = partyWithFirstName("Added");

        SubmitResponse<State> response = submit(claimantMakeAnApplication, EventId.claimantMakeAnApplication,
                                                addedClaimant);

        assertThat(response.getErrors()).isNullOrEmpty();
        assertThat(applicants()).containsExactly(addedClaimant);
    }

    // Manage Case's makeAnApplication journey never sets applicantPartyId (it uses currentRepresentedPartyId),
    // so the defendant cases here stand for a request sent outside that journey
    @Test
    @DisplayName("a defendant's solicitor makes an application for the defendant they represent")
    void defendantSolicitorAppliesForTheDefendant() {
        solicitorOf(defendantOrganisation());

        SubmitResponse<State> response = submit(makeAnApplication, EventId.makeAnApplication, defendant);

        assertThat(response.getErrors()).isNullOrEmpty();
        assertThat(applicants()).containsExactly(defendant);
    }

    @Test
    @DisplayName("a defendant's solicitor cannot name the claimant as the applicant")
    void defendantSolicitorCannotNameTheClaimant() {
        solicitorOf(defendantOrganisation());

        SubmitResponse<State> response = submit(makeAnApplication, EventId.makeAnApplication, claimant);

        assertThat(response.getErrors()).containsExactly(NOT_REPRESENTING_APPLICANT);
        assertThat(applicants()).isEmpty();
    }

    private String claimantOrganisation() {
        return "CLAIMANT-ORG-" + caseReference;
    }

    private String defendantOrganisation() {
        return "DEFENDANT-ORG-" + caseReference;
    }

    private void solicitorOf(String organisationId) {
        doReturn(organisationId).when(organisationService).requireOrganisationIdForCurrentUser();
    }

    // The claimant's organisation is set on the claimant party; the defendant's solicitors are linked to the
    // defendant, as notice of change does.
    private Map<String, UUID> linkOrganisations() {
        Map<String, UUID> ids = new HashMap<>();
        cases.update(caseReference, pcsCase -> {
            OrganisationEntity defendantSolicitors = OrganisationEntity.builder()
                .organisationId(defendantOrganisation())
                .organisationName("Defence Solicitors LLP")
                .organisationProfileId("SOLICITOR_PROFILE")
                .createdDate(LocalDateTime.now())
                .lastModifiedDate(LocalDateTime.now())
                .build();
            for (PartyEntity party : pcsCase.getParties()) {
                if (IssuedCases.CLAIMANT.equals(party.getOrgName())) {
                    party.setOrganisationId(claimantOrganisation());
                    ids.put(IssuedCases.CLAIMANT, party.getId());
                } else {
                    defendantSolicitors.addParty(party);
                    ids.put(IssuedCases.DEFENDANT, party.getId());
                }
            }
            organisations.save(defendantSolicitors);
        });
        return ids;
    }

    private SubmitResponse<State> submit(CCDConfig<PCSCase, State, UserRole> config, EventId eventId,
                                         UUID applicant) {
        XuiGenAppRequest request = XuiGenAppRequest.builder()
            .applicationType(GenAppType.ADJOURN)
            .within14Days(VerticalYesNo.NO)
            .otherPartiesAgreed(VerticalYesNo.YES)
            .withoutNotice(VerticalYesNo.NO)
            .whatOrderWanted("Adjourn the hearing to the first open date.")
            .sotFullName("Sam Solicitor")
            .sotFirmName("Solicitors LLP")
            .sotPositionHeld("Partner")
            .applicantPartyId(applicant.toString())
            .build();
        // The solicitor accepts their side's statement of truth
        if (eventId == EventId.claimantMakeAnApplication) {
            request.setAgreementClaimantLegalRep(List.of(AgreementClaimantLegalRep.AGREED));
        } else {
            request.setAgreementDefendantLegalRep(List.of(AgreementDefendantLegalRep.AGREED));
        }
        SubmitResponse<State> response = configuredEvent(config, eventId).getSubmitHandler().submit(
            new EventPayload<>(caseReference, PCSCase.builder().xuiGenAppRequest(request).build(), null));
        entityManager.flush();
        entityManager.clear();
        return response;
    }

    private UUID partyWithFirstName(String firstName) {
        PcsCaseEntity pcsCase = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow();
        return pcsCase.getParties().stream()
            .filter(party -> firstName.equals(party.getFirstName()))
            .map(PartyEntity::getId)
            .findFirst()
            .orElseThrow();
    }

    private List<UUID> applicants() {
        PcsCaseEntity pcsCase = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow();
        return pcsCase.getGenApps().stream().map(GenAppEntity::getParty).map(PartyEntity::getId).toList();
    }

    private static Event<PCSCase, UserRole, State> configuredEvent(CCDConfig<PCSCase, State, UserRole> config,
                                                                   EventId eventId) {
        ConfigBuilderImpl<PCSCase, State, UserRole> configBuilder = new ConfigBuilderImpl<>(
            new ResolvedCCDConfig<>(PCSCase.class, State.class, UserRole.class, Map.of(), ImmutableSet.of()));
        config.configureDecentralised(configBuilder);
        return configBuilder.build().getEvents().get(eventId.name());
    }
}
