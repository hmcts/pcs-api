package uk.gov.hmcts.reform.pcs.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyOrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyContactDetailsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.OrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.ClaimPartyContactDetailsRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.OrganisationRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.exception.LegalRepresentativeAlreadyLinkedToPartyException;
import uk.gov.hmcts.reform.pcs.exception.PartyNotFoundException;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;
import uk.gov.hmcts.reform.pcs.reference.dto.OrganisationDetailsResponse;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.util.RevokeAccessHelper;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LegalRepresentativePartyLinkServiceTest {

    private static final String LEGAL_REP_EMAIL = "solicitor@example.com";
    private static final String ORGANISATION_ID = "ORG-123";

    @InjectMocks
    private LegalRepresentativePartyLinkService legalRepresentativePartyLinkService;

    @Mock
    private PcsCaseService pcsCaseService;

    @Mock
    private OrganisationService organisationService;

    @Mock
    private OrganisationRepository organisationRepository;

    @Mock
    private ClaimPartyContactDetailsRepository claimPartyContactDetailsRepository;

    @Mock
    private RevokeAccessHelper revokeAccessHelper;

    @Mock
    private AddressMapper addressMapper;

    @Mock
    private NotificationService notificationService;

    @Mock
    private AddressUK addressUK;

    @Mock
    private AddressEntity addressEntity;

    private OrganisationDetailsResponse organisationDetails;

    @Captor
    private ArgumentCaptor<OrganisationEntity> legalRepresentativeOrganisationEntityCaptor;

    private static final String ORG_PROFILE_ID = "SOLICITOR_PROFILE";

    private static final Clock FIXED_UTC_CLOCK = Clock.fixed(
        Instant.parse("2026-04-22T21:00:00Z"), ZoneOffset.UTC);

    @BeforeEach
    void setUp() {
        legalRepresentativePartyLinkService = new LegalRepresentativePartyLinkService(
            pcsCaseService,
            organisationRepository,
            claimPartyContactDetailsRepository,
            organisationService,
            addressMapper,
            revokeAccessHelper,
            notificationService,
            FIXED_UTC_CLOCK
        );
        organisationDetails = OrganisationDetailsResponse.builder()
            .name("orgName")
            .organisationIdentifier(ORGANISATION_ID)
            .organisationProfileIds(List.of(ORG_PROFILE_ID))
            .build();
    }

    @Test
    void linkLegalRepresentativeToParty_WithPartyAndNonExistingLegalRepresentative_SavesNewLegalRepresentativeEntity() {
        // given
        long caseReference = 1L;
        UUID partyId = UUID.randomUUID();

        PartyEntity partyEntity = PartyEntity.builder()
            .id(partyId)
            .build();

        PartyEntity claimantPartyEntity = PartyEntity.builder()
            .id(UUID.randomUUID())
            .claimCreator(true)
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(caseReference)
            .parties(Set.of(claimantPartyEntity))
            .claims(List.of(ClaimEntity.builder()
                                .claimParties(
                                    List.of(ClaimPartyEntity.builder()
                                                .role(PartyRole.CLAIMANT)
                                                .party(claimantPartyEntity)
                                                .build(),
                                            ClaimPartyEntity.builder()
                                                .role(PartyRole.DEFENDANT)
                                                .party(partyEntity)
                                                .build()))
                                .build()
            )).build();

        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);
        when(organisationService.getOrganisationAddress(organisationDetails))
            .thenReturn(addressUK);
        when(addressMapper.toAddressEntityAndNormalise(addressUK)).thenReturn(addressEntity);
        givenOrganisationNotYetHeld();

        // when
        legalRepresentativePartyLinkService.linkLegalRepresentativeToParty(
            caseReference,
            partyId.toString(),
            LEGAL_REP_EMAIL,
            organisationDetails
        );

        // then
        verify(organisationRepository).save(legalRepresentativeOrganisationEntityCaptor.capture());
        verify(revokeAccessHelper).closeDefendantsSelfRepresentation(pcsCaseEntity, partyEntity);

        OrganisationEntity actual = legalRepresentativeOrganisationEntityCaptor.getValue();

        assertThat(pcsCaseEntity.getClaims().getFirst().getLastModified()).isNull();
        assertThat(actual.getCreatedDate()).isEqualTo(LocalDateTime.now(FIXED_UTC_CLOCK));

        ClaimPartyContactDetailsEntity actualContactDetails =
            actual.getClaimPartyContactDetails().getFirst();
        assertEquals(addressEntity, actualContactDetails.getAddress());
        assertEquals(LEGAL_REP_EMAIL, actualContactDetails.getEmailAddress());
        assertEquals(ORGANISATION_ID, actual.getOrganisationId());
        assertEquals("orgName", actual.getOrganisationName());
        assertEquals(ORG_PROFILE_ID, actual.getOrganisationProfileId());
        assertEquals(partyEntity, actual.getClaimPartyOrganisationList().getFirst().getParty());
        verify(notificationService).sendNoticeOfChangeCompletedEmailNotification(partyEntity);
        verify(notificationService).sendNoticeOfChangeCompleteLegalRepEmailNotification(actual,
            partyEntity, LEGAL_REP_EMAIL);
        verify(notificationService).sendNoticeOfChangeNonRepresentedPartiesEmailNotification(partyEntity);
    }

    @Test
    void linkLegalRepresentativeToParty_WithLinkedDefendant_RevokesDefendantRole() {
        // given
        String defendantIdamId = UUID.randomUUID().toString();
        long caseReference = 1L;
        UUID partyId = UUID.randomUUID();

        PartyEntity partyEntity = PartyEntity.builder()
            .id(partyId)
            .idamId(defendantIdamId)
            .build();

        PartyEntity claimantPartyEntity = PartyEntity.builder()
            .id(UUID.randomUUID())
            .claimCreator(true)
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(caseReference)
            .parties(Set.of(claimantPartyEntity))
            .claims(List.of(ClaimEntity.builder()
                                .claimParties(
                                    List.of(ClaimPartyEntity.builder()
                                                .role(PartyRole.CLAIMANT)
                                                .party(claimantPartyEntity)
                                                .build(),
                                            ClaimPartyEntity.builder()
                                                .role(PartyRole.DEFENDANT)
                                                .party(partyEntity)
                                                .build()))
                                .build()
            )).build();

        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);
        when(organisationService.getOrganisationAddress(organisationDetails))
            .thenReturn(addressUK);
        when(addressMapper.toAddressEntityAndNormalise(addressUK)).thenReturn(addressEntity);
        givenOrganisationNotYetHeld();

        // when
        legalRepresentativePartyLinkService.linkLegalRepresentativeToParty(
            caseReference,
            partyId.toString(),
            LEGAL_REP_EMAIL,
            organisationDetails
        );

        // then - access revocation is the helper's job (it schedules the role revoke task)
        verify(revokeAccessHelper).closeDefendantsSelfRepresentation(pcsCaseEntity, partyEntity);
    }

    @Test
    void linkLegalRepresentativeToParty_WithPartyAndExistingLegalRepresentative_SavesNewLegalRepresentativeEntity() {
        // given
        long caseReference = 1L;
        UUID partyId = UUID.randomUUID();

        PartyEntity partyEntity = PartyEntity.builder()
            .id(partyId)
            .pcsCase(PcsCaseEntity.builder()
                         .caseReference(caseReference)
                         .build())
            .build();

        PartyEntity claimantPartyEntity = PartyEntity.builder()
            .id(UUID.randomUUID())
            .claimCreator(true)
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(caseReference)
            .parties(Set.of(claimantPartyEntity))
            .claims(List.of(ClaimEntity.builder()
                                .claimParties(
                                    List.of(ClaimPartyEntity.builder()
                                                .role(PartyRole.CLAIMANT)
                                                .party(claimantPartyEntity)
                                                .build(),
                                            ClaimPartyEntity.builder()
                                                .role(PartyRole.DEFENDANT)
                                                .party(partyEntity)
                                                .build()))
                                .build()
            )).build();


        ClaimPartyOrganisationEntity partyLegalRepresentativeOrganisation =
            ClaimPartyOrganisationEntity
                .builder()
                .active(YesOrNo.YES)
                .party(partyEntity)
                .build();

        OrganisationEntity legalRepresentative = OrganisationEntity.builder()
            .claimPartyOrganisationList(List.of(partyLegalRepresentativeOrganisation))
            .build();

        ClaimPartyContactDetailsEntity contactDetails =
            ClaimPartyContactDetailsEntity.builder().build();

        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);
        when(organisationRepository
                 .findByOrganisationId(ORGANISATION_ID))
            .thenReturn(Optional.of(legalRepresentative));
        when(claimPartyContactDetailsRepository
                 .findByOrganisationIdAndCaseReference(ORGANISATION_ID, caseReference))
            .thenReturn(Optional.of(contactDetails));

        // when
        legalRepresentativePartyLinkService.linkLegalRepresentativeToParty(
            caseReference,
            partyId.toString(),
            LEGAL_REP_EMAIL,
            organisationDetails
        );

        // then
        verify(organisationRepository).save(legalRepresentativeOrganisationEntityCaptor.capture());

        OrganisationEntity actual = legalRepresentativeOrganisationEntityCaptor.getValue();

        assertEquals(ORGANISATION_ID, actual.getOrganisationId());
        assertEquals("orgName", actual.getOrganisationName());
        assertEquals(partyEntity, actual.getClaimPartyOrganisationList().getFirst().getParty());
    }

    @Test
    void linkLegalRepresentativeToParty_WithNewCaseAndExistingLegalRepresentative_SavesNewContactDetails() {
        // given
        long caseReference = 1L;
        UUID partyId = UUID.randomUUID();

        PartyEntity partyEntity = PartyEntity.builder()
            .id(partyId)
            .pcsCase(PcsCaseEntity.builder()
                         .caseReference(caseReference)
                         .build())
            .build();

        PartyEntity claimantPartyEntity = PartyEntity.builder()
            .id(UUID.randomUUID())
            .claimCreator(true)
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(caseReference)
            .parties(Set.of(claimantPartyEntity))
            .claims(List.of(ClaimEntity.builder()
                                .claimParties(
                                    List.of(ClaimPartyEntity.builder()
                                                .role(PartyRole.CLAIMANT)
                                                .party(claimantPartyEntity)
                                                .build(),
                                            ClaimPartyEntity.builder()
                                                .role(PartyRole.DEFENDANT)
                                                .party(partyEntity)
                                                .build()))
                                .build()
            )).build();

        ClaimPartyOrganisationEntity partyLegalRepresentativeOrganisation =
            ClaimPartyOrganisationEntity
                .builder()
                .active(YesOrNo.YES)
                .party(partyEntity)
                .build();

        OrganisationEntity legalRepresentative = OrganisationEntity.builder()
            .claimPartyOrganisationList(List.of(partyLegalRepresentativeOrganisation))
            .build();

        when(organisationService.getOrganisationAddress(organisationDetails))
            .thenReturn(addressUK);
        when(addressMapper.toAddressEntityAndNormalise(addressUK)).thenReturn(addressEntity);
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);
        when(organisationRepository
                 .findByOrganisationId(ORGANISATION_ID))
            .thenReturn(Optional.of(legalRepresentative));

        // when
        legalRepresentativePartyLinkService.linkLegalRepresentativeToParty(
            caseReference,
            partyId.toString(),
            LEGAL_REP_EMAIL,
            organisationDetails
        );

        // then
        verify(organisationRepository).save(legalRepresentativeOrganisationEntityCaptor.capture());

        verify(organisationService).getOrganisationAddress(organisationDetails);
        verify(addressMapper).toAddressEntityAndNormalise(addressUK);

        OrganisationEntity actual = legalRepresentativeOrganisationEntityCaptor.getValue();

        assertEquals(ORGANISATION_ID, actual.getOrganisationId());
        assertEquals("orgName", actual.getOrganisationName());
        assertEquals(partyEntity, actual.getClaimPartyOrganisationList().getFirst().getParty());

        ClaimPartyContactDetailsEntity actualContactDetails =
            actual.getClaimPartyContactDetails().getFirst();

        assertEquals(pcsCaseEntity, actualContactDetails.getPcsCase());
        assertEquals(addressEntity, actualContactDetails.getAddress());
        assertEquals(LEGAL_REP_EMAIL, actualContactDetails.getEmailAddress());
    }

    @Test
    void linkLegalRepresentativeToParty_WithExistingLegalRepresentativeWithOrgDetails_SavesNewEntity() {
        // given
        long caseReference = 1L;
        UUID partyId = UUID.randomUUID();
        PartyEntity partyEntity = PartyEntity.builder()
            .id(partyId)
            .pcsCase(PcsCaseEntity.builder().caseReference(caseReference).build())
            .build();

        PartyEntity claimantPartyEntity = PartyEntity.builder()
            .id(UUID.randomUUID())
            .claimCreator(true)
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(caseReference)
            .parties(Set.of(claimantPartyEntity))
            .claims(List.of(ClaimEntity.builder()
                                .claimParties(
                                    List.of(ClaimPartyEntity.builder()
                                                .role(PartyRole.CLAIMANT)
                                                .party(claimantPartyEntity)
                                                .build(),
                                            ClaimPartyEntity.builder()
                                                .role(PartyRole.DEFENDANT)
                                                .party(partyEntity)
                                                .build()
                                    )
                                )
                                .build()
            )).build();

        ClaimPartyOrganisationEntity partyLegalRepresentativeOrganisation =
            ClaimPartyOrganisationEntity
                .builder()
                .active(YesOrNo.YES)
                .party(partyEntity)
                .build();

        OrganisationEntity legalRepresentative = OrganisationEntity.builder()
            .organisationName("orgName")
            .organisationId(ORGANISATION_ID)
            .claimPartyOrganisationList(List.of(partyLegalRepresentativeOrganisation))
            .build();

        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);
        when(organisationRepository
                 .findByOrganisationId(ORGANISATION_ID))
            .thenReturn(Optional.of(legalRepresentative));

        // when
        legalRepresentativePartyLinkService.linkLegalRepresentativeToParty(
            caseReference,
            partyId.toString(),
            LEGAL_REP_EMAIL,
            organisationDetails
        );

        // then
        verify(organisationRepository).save(legalRepresentativeOrganisationEntityCaptor.capture());
        verify(addressMapper, never()).toAddressEntityAndNormalise(addressUK);

        OrganisationEntity actual = legalRepresentativeOrganisationEntityCaptor.getValue();

        assertEquals(ORGANISATION_ID, actual.getOrganisationId());
        assertEquals("orgName", actual.getOrganisationName());
        assertEquals(partyEntity, actual.getClaimPartyOrganisationList().getFirst().getParty());
    }

    @Test
    void linkLegalRepresentativeToParty_WithExistingLegalRepresentativeForOrg_SavesNewEntity() {
        // given
        long caseReference = 1L;
        UUID partyId = UUID.randomUUID();

        PartyEntity partyEntity = PartyEntity.builder()
            .id(partyId)
            .pcsCase(PcsCaseEntity.builder().caseReference(caseReference).build())
            .build();

        PartyEntity claimantPartyEntity = PartyEntity.builder()
            .id(UUID.randomUUID())
            .claimCreator(true)
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(caseReference)
            .parties(Set.of(claimantPartyEntity))
            .claims(List.of(ClaimEntity.builder()
                                .claimParties(
                                    List.of(ClaimPartyEntity.builder()
                                                .role(PartyRole.CLAIMANT)
                                                .party(claimantPartyEntity)
                                                .build(),
                                    ClaimPartyEntity.builder()
                                                .role(PartyRole.DEFENDANT)
                                                .party(partyEntity)
                                                .build()))
                                .build()
            )).build();

        ClaimPartyOrganisationEntity partyLegalRepresentativeOrganisation =
            ClaimPartyOrganisationEntity
                .builder()
                .active(YesOrNo.YES)
                .party(partyEntity)
                .build();

        OrganisationEntity legalRepresentativeOrganisation =
            OrganisationEntity.builder()
            .organisationName("orgName")
            .organisationId(ORGANISATION_ID)
            .claimPartyOrganisationList(List.of(partyLegalRepresentativeOrganisation))
            .build();

        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);
        when(organisationRepository
                 .findByOrganisationId(ORGANISATION_ID))
            .thenReturn(Optional.of(legalRepresentativeOrganisation));

        // when
        legalRepresentativePartyLinkService.linkLegalRepresentativeToParty(
            caseReference,
            partyId.toString(),
            LEGAL_REP_EMAIL,
            organisationDetails
        );

        // then
        verify(organisationRepository).save(legalRepresentativeOrganisationEntityCaptor.capture());
        verify(addressMapper, never()).toAddressEntityAndNormalise(addressUK);

        OrganisationEntity actual = legalRepresentativeOrganisationEntityCaptor.getValue();

        assertEquals(ORGANISATION_ID, actual.getOrganisationId());
        assertEquals("orgName", actual.getOrganisationName());
        assertEquals(partyEntity, actual.getClaimPartyOrganisationList().getFirst().getParty());
    }

    @Test
    void linkLegalRepresentativeToParty_WithNoPartyFound_ThrowsException() {
        // given
        long caseReference = 1L;
        UUID partyId = UUID.randomUUID();
        UUID partyId2 = UUID.randomUUID();
        PartyEntity partyEntity = PartyEntity.builder()
            .id(partyId2)
            .build();

        PartyEntity claimantPartyEntity = PartyEntity.builder()
            .id(UUID.randomUUID())
            .claimCreator(true)
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .parties(Set.of(claimantPartyEntity))
            .claims(List.of(ClaimEntity.builder()
                                .claimParties(
                                    List.of(ClaimPartyEntity.builder()
                                                .role(PartyRole.CLAIMANT)
                                                .party(claimantPartyEntity)
                                                .build(),
                                            ClaimPartyEntity.builder()
                                                .role(PartyRole.DEFENDANT)
                                                .party(partyEntity)
                                                .build()))
                                .build()
            )).build();
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);

        // when / then
        assertThatThrownBy(() -> legalRepresentativePartyLinkService.linkLegalRepresentativeToParty(
            caseReference,
            partyId.toString(),
            LEGAL_REP_EMAIL,
            organisationDetails
        )).isInstanceOf(PartyNotFoundException.class)
            .hasMessage("Unable to find Party with Id [" + partyId + "]");

        verify(addressMapper, never()).toAddressEntityAndNormalise(any(AddressUK.class));
        verify(organisationRepository, never()).save(any());

    }

    @Test
    void linkLegalRepresentativeToParty_WithNoDefendantPartyFound_ThrowsException() {
        // given
        long caseReference = 1L;
        UUID partyId = UUID.randomUUID();
        PartyEntity partyEntity = PartyEntity.builder()
            .id(partyId)
            .build();
        PartyEntity claimantPartyEntity = PartyEntity.builder()
            .id(UUID.randomUUID())
            .claimCreator(true)
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .parties(Set.of(claimantPartyEntity))
            .claims(List.of(ClaimEntity.builder()
                                .claimParties(
                                    List.of(ClaimPartyEntity.builder()
                                                .role(PartyRole.CLAIMANT)
                                                .party(claimantPartyEntity)
                                                .build(),
                                            ClaimPartyEntity.builder()
                                                .role(PartyRole.UNDERLESSEE_OR_MORTGAGEE)
                                                .party(partyEntity)
                                                .build()))
                                .build()
            ))
            .build();
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);

        // when / then
        assertThatThrownBy(() -> legalRepresentativePartyLinkService.linkLegalRepresentativeToParty(
            caseReference,
            partyId.toString(),
            LEGAL_REP_EMAIL,
            organisationDetails
        )).isInstanceOf(PartyNotFoundException.class)
            .hasMessage("Unable to find Party with Id [" + partyId + "]");

        verify(addressMapper, never()).toAddressEntityAndNormalise(any(AddressUK.class));
        verify(organisationRepository, never()).save(any());
    }

    @Test
    void linkLegalRepresentativeToParty_WithExistingLinkedLegalRepresentative_SendsNoLongerRepresentingNotification() {
        // given
        long caseReference = 1L;
        UUID partyId = UUID.randomUUID();

        PartyEntity partyEntity = PartyEntity.builder()
            .id(partyId)
            .build();

        PartyEntity claimantPartyEntity = PartyEntity.builder()
            .id(UUID.randomUUID())
            .claimCreator(true)
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(caseReference)
            .parties(Set.of(claimantPartyEntity))
            .claims(List.of(ClaimEntity.builder()
                                .claimParties(
                                    List.of(ClaimPartyEntity.builder()
                                                .role(PartyRole.CLAIMANT)
                                                .party(claimantPartyEntity)
                                                .build(),
                                            ClaimPartyEntity.builder()
                                                .role(PartyRole.DEFENDANT)
                                                .party(partyEntity)
                                                .build()))
                                .build()
            )).build();

        OrganisationEntity existingLinkedLegalRep = OrganisationEntity.builder().build();

        when(organisationRepository.findByPartyLinkedToOrganisationAndCaseAndActive(partyId, caseReference))
            .thenReturn(Optional.of(existingLinkedLegalRep));
        when(organisationService.getOrganisationAddress(organisationDetails))
            .thenReturn(addressUK);
        when(addressMapper.toAddressEntityAndNormalise(addressUK)).thenReturn(addressEntity);
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);
        givenOrganisationNotYetHeld();

        // when
        legalRepresentativePartyLinkService.linkLegalRepresentativeToParty(
            caseReference,
            partyId.toString(),
            LEGAL_REP_EMAIL,
            organisationDetails
        );

        // then
        verify(revokeAccessHelper).withdrawOutgoingOrganisationsAccessToRespondToClaim(
            pcsCaseEntity, existingLinkedLegalRep, partyEntity);
        verify(notificationService)
            .sendNoticeOfChangeNoLongerRepresentingEmailNotification(existingLinkedLegalRep, partyEntity);
        verify(organisationRepository).save(legalRepresentativeOrganisationEntityCaptor.capture());

        OrganisationEntity actual = legalRepresentativeOrganisationEntityCaptor.getValue();
        assertEquals(partyEntity, actual.getClaimPartyOrganisationList().getFirst().getParty());
    }

    @Test
    void linkLegalRepresentativeToParty_WithExistingLegalRepresentativeNotOnCase_SavesNewLegalRepresentativeEntity() {
        // given
        long caseReference = 1L;
        UUID partyId = UUID.randomUUID();

        PartyEntity partyEntity = PartyEntity.builder()
            .id(partyId)
            .build();

        PartyEntity claimantPartyEntity = PartyEntity.builder()
            .id(UUID.randomUUID())
            .claimCreator(true)
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(caseReference)
            .parties(Set.of(claimantPartyEntity))
            .claims(List.of(ClaimEntity.builder()
                                .claimParties(
                                    List.of(ClaimPartyEntity.builder()
                                                .role(PartyRole.CLAIMANT)
                                                .party(claimantPartyEntity)
                                                .build(),
                                            ClaimPartyEntity.builder()
                                                .role(PartyRole.DEFENDANT)
                                                .party(partyEntity)
                                                .build()))
                                .build()
            )).build();

        when(organisationRepository.findByPartyLinkedToOrganisationAndCaseAndActive(partyId, caseReference))
            .thenReturn(Optional.empty());
        when(organisationService.getOrganisationAddress(organisationDetails))
            .thenReturn(addressUK);
        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);
        when(addressMapper.toAddressEntityAndNormalise(addressUK)).thenReturn(addressEntity);
        givenOrganisationNotYetHeld();

        // when
        legalRepresentativePartyLinkService.linkLegalRepresentativeToParty(
            caseReference,
            partyId.toString(),
            LEGAL_REP_EMAIL,
            organisationDetails
        );

        // then
        verify(organisationRepository).save(legalRepresentativeOrganisationEntityCaptor.capture());

        OrganisationEntity actual = legalRepresentativeOrganisationEntityCaptor.getValue();
        ClaimPartyContactDetailsEntity actualContactDetails = actual.getClaimPartyContactDetails().getFirst();

        assertEquals("orgName", actual.getOrganisationName());
        assertEquals(ORG_PROFILE_ID, actual.getOrganisationProfileId());
        assertEquals(addressEntity, actualContactDetails.getAddress());
        assertEquals(partyEntity, actual.getClaimPartyOrganisationList().getFirst().getParty());
    }

    @Test
    void linkLegalRepresentativeToParty_WhenAlreadyLinked_ThrowsAndMakesNoChanges() {
        UUID partyId = UUID.randomUUID();
        when(organisationRepository.isOrganisationLinkedToPartyAndActive(ORGANISATION_ID, partyId))
            .thenReturn(true);

        assertThatThrownBy(() -> legalRepresentativePartyLinkService.linkLegalRepresentativeToParty(
            1L, partyId.toString(), LEGAL_REP_EMAIL, organisationDetails))
            .isInstanceOf(LegalRepresentativeAlreadyLinkedToPartyException.class);

        verify(organisationRepository, never()).save(any());
        verifyNoInteractions(pcsCaseService, revokeAccessHelper, notificationService);
    }

    @Test
    void linkLegalRepresentativeToParty_WithOutgoingRepresentative_SendsAllFourNotificationsAndRevokesOrgAccess() {
        long caseReference = 1L;
        UUID partyId = UUID.randomUUID();
        PartyEntity partyEntity = PartyEntity.builder().id(partyId).build();
        PcsCaseEntity pcsCaseEntity = caseWithDefendant(caseReference, partyEntity);
        OrganisationEntity outgoingOrg = OrganisationEntity.builder().organisationId("ORG-OLD").build();

        when(pcsCaseService.loadCase(caseReference)).thenReturn(pcsCaseEntity);
        when(organisationRepository.findByPartyLinkedToOrganisationAndCaseAndActive(partyId, caseReference))
            .thenReturn(Optional.of(outgoingOrg));
        when(organisationService.getOrganisationAddress(organisationDetails)).thenReturn(addressUK);
        when(addressMapper.toAddressEntityAndNormalise(addressUK)).thenReturn(addressEntity);
        givenOrganisationNotYetHeld();

        legalRepresentativePartyLinkService.linkLegalRepresentativeToParty(
            caseReference, partyId.toString(), LEGAL_REP_EMAIL, organisationDetails);

        verify(revokeAccessHelper)
            .withdrawOutgoingOrganisationsAccessToRespondToClaim(pcsCaseEntity, outgoingOrg, partyEntity);
        verify(revokeAccessHelper).closeDefendantsSelfRepresentation(pcsCaseEntity, partyEntity);
        verify(organisationRepository).save(legalRepresentativeOrganisationEntityCaptor.capture());
        OrganisationEntity newOrg = legalRepresentativeOrganisationEntityCaptor.getValue();
        verify(notificationService).sendNoticeOfChangeCompletedEmailNotification(partyEntity);
        verify(notificationService).sendNoticeOfChangeNoLongerRepresentingEmailNotification(outgoingOrg, partyEntity);
        verify(notificationService).sendNoticeOfChangeCompleteLegalRepEmailNotification(
            newOrg, partyEntity, LEGAL_REP_EMAIL);
        verify(notificationService).sendNoticeOfChangeNonRepresentedPartiesEmailNotification(partyEntity);
    }

    @Test
    void linkLegalRepresentativeToParty_WithoutOutgoingRepresentative_DoesNotSendNoLongerRepresentingNotification() {
        long caseReference = 1L;
        UUID partyId = UUID.randomUUID();
        PartyEntity partyEntity = PartyEntity.builder().id(partyId).build();

        when(pcsCaseService.loadCase(caseReference)).thenReturn(caseWithDefendant(caseReference, partyEntity));
        when(organisationRepository.findByPartyLinkedToOrganisationAndCaseAndActive(partyId, caseReference))
            .thenReturn(Optional.empty());
        when(organisationService.getOrganisationAddress(organisationDetails)).thenReturn(addressUK);
        when(addressMapper.toAddressEntityAndNormalise(addressUK)).thenReturn(addressEntity);
        givenOrganisationNotYetHeld();

        legalRepresentativePartyLinkService.linkLegalRepresentativeToParty(
            caseReference, partyId.toString(), LEGAL_REP_EMAIL, organisationDetails);

        verify(notificationService, never())
            .sendNoticeOfChangeNoLongerRepresentingEmailNotification(any(), any());
        verify(notificationService).sendNoticeOfChangeCompletedEmailNotification(partyEntity);
        verify(notificationService).sendNoticeOfChangeNonRepresentedPartiesEmailNotification(partyEntity);
    }

    @Test
    void linkLegalRepresentativeToParty_CompletesDatabaseWorkBeforeAnySideEffect() {
        long caseReference = 1L;
        UUID partyId = UUID.randomUUID();
        String defendantIdamId = UUID.randomUUID().toString();
        PartyEntity partyEntity = PartyEntity.builder().id(partyId).idamId(defendantIdamId).build();

        when(pcsCaseService.loadCase(caseReference)).thenReturn(caseWithDefendant(caseReference, partyEntity));
        when(organisationService.getOrganisationAddress(organisationDetails)).thenReturn(addressUK);
        when(addressMapper.toAddressEntityAndNormalise(addressUK)).thenReturn(addressEntity);
        givenOrganisationNotYetHeld();

        legalRepresentativePartyLinkService.linkLegalRepresentativeToParty(
            caseReference, partyId.toString(), LEGAL_REP_EMAIL, organisationDetails);

        InOrder inOrder = inOrder(organisationRepository, notificationService);
        inOrder.verify(organisationRepository).save(any(OrganisationEntity.class));
        inOrder.verify(notificationService).sendNoticeOfChangeCompletedEmailNotification(partyEntity);
        inOrder.verify(notificationService)
            .sendNoticeOfChangeCompleteLegalRepEmailNotification(any(), any(), any());
        inOrder.verify(notificationService).sendNoticeOfChangeNonRepresentedPartiesEmailNotification(partyEntity);
    }

    @Test
    void linkLegalRepresentativeToParty_WithBlankEmail_KeepsExistingContactEmailAddress() {
        ClaimPartyContactDetailsEntity existingContactDetails =
            linkToExistingOrganisationWithContactDetails("  ");

        assertThat(existingContactDetails.getEmailAddress()).isEqualTo("existing@example.com");
    }

    @Test
    void linkLegalRepresentativeToParty_WithNonBlankEmail_DoesNotOverwriteExistingContactEmailAddress() {
        // HDPI-8760: an existing org contact's email is preserved, not overwritten on re-link
        ClaimPartyContactDetailsEntity existingContactDetails =
            linkToExistingOrganisationWithContactDetails(LEGAL_REP_EMAIL);

        assertThat(existingContactDetails.getEmailAddress()).isEqualTo("existing@example.com");
    }

    @Test
    void linkLegalRepresentativeToParty_BackfillsMissingOrganisationMetadata() {
        OrganisationEntity existingOrg = OrganisationEntity.builder().build();

        linkToExistingOrganisation(existingOrg);

        assertThat(existingOrg.getOrganisationId()).isEqualTo(ORGANISATION_ID);
        assertThat(existingOrg.getOrganisationName()).isEqualTo("orgName");
        assertThat(existingOrg.getOrganisationProfileId()).isEqualTo(ORG_PROFILE_ID);
    }

    @Test
    void linkLegalRepresentativeToParty_DoesNotOverwriteExistingOrganisationMetadata() {
        OrganisationEntity existingOrg = OrganisationEntity.builder()
            .organisationId(ORGANISATION_ID)
            .organisationName("Existing Name")
            .organisationProfileId("OTHER_PROFILE")
            .build();

        linkToExistingOrganisation(existingOrg);

        assertThat(existingOrg.getOrganisationName()).isEqualTo("Existing Name");
        assertThat(existingOrg.getOrganisationProfileId()).isEqualTo("OTHER_PROFILE");
    }

    private ClaimPartyContactDetailsEntity linkToExistingOrganisationWithContactDetails(String legalRepEmail) {
        long caseReference = 1L;
        UUID partyId = UUID.randomUUID();
        PartyEntity partyEntity = PartyEntity.builder().id(partyId).build();
        OrganisationEntity existingOrg = OrganisationEntity.builder()
            .organisationId(ORGANISATION_ID)
            .organisationName("Existing Name")
            .organisationProfileId(ORG_PROFILE_ID)
            .build();
        ClaimPartyContactDetailsEntity existingContactDetails = ClaimPartyContactDetailsEntity.builder()
            .emailAddress("existing@example.com")
            .build();

        when(pcsCaseService.loadCase(caseReference)).thenReturn(caseWithDefendant(caseReference, partyEntity));
        when(organisationRepository.findByOrganisationId(ORGANISATION_ID)).thenReturn(Optional.of(existingOrg));
        when(claimPartyContactDetailsRepository.findByOrganisationIdAndCaseReference(ORGANISATION_ID, caseReference))
            .thenReturn(Optional.of(existingContactDetails));

        legalRepresentativePartyLinkService.linkLegalRepresentativeToParty(
            caseReference, partyId.toString(), legalRepEmail, organisationDetails);

        return existingContactDetails;
    }

    /** The organisation is not held yet, so the lookup finds the row the insert creates. */
    private void givenOrganisationNotYetHeld() {
        AtomicReference<OrganisationEntity> inserted = new AtomicReference<>();
        doAnswer(invocation -> {
            inserted.set(OrganisationEntity.builder()
                             .organisationId(invocation.getArgument(0))
                             .organisationName(invocation.getArgument(1))
                             .organisationProfileId(invocation.getArgument(2))
                             .createdDate(invocation.getArgument(3))
                             .build());
            return null;
        }).when(organisationRepository).insertIfAbsent(any(), any(), any(), any());
        when(organisationRepository.findByOrganisationId(ORGANISATION_ID))
            .thenAnswer(invocation -> Optional.ofNullable(inserted.get()));
    }

    private void linkToExistingOrganisation(OrganisationEntity existingOrg) {
        long caseReference = 1L;
        UUID partyId = UUID.randomUUID();
        PartyEntity partyEntity = PartyEntity.builder().id(partyId).build();
        ClaimPartyContactDetailsEntity existingContactDetails = ClaimPartyContactDetailsEntity.builder()
            .emailAddress("existing@example.com")
            .build();

        when(pcsCaseService.loadCase(caseReference)).thenReturn(caseWithDefendant(caseReference, partyEntity));
        when(organisationRepository.findByOrganisationId(ORGANISATION_ID)).thenReturn(Optional.of(existingOrg));
        when(claimPartyContactDetailsRepository.findByOrganisationIdAndCaseReference(ORGANISATION_ID, caseReference))
            .thenReturn(Optional.of(existingContactDetails));

        legalRepresentativePartyLinkService.linkLegalRepresentativeToParty(
            caseReference, partyId.toString(), LEGAL_REP_EMAIL, organisationDetails);
    }

    private PcsCaseEntity caseWithDefendant(long caseReference, PartyEntity defendantParty) {
        PartyEntity claimantPartyEntity = PartyEntity.builder()
            .id(UUID.randomUUID())
            .claimCreator(true)
            .build();

        return PcsCaseEntity.builder()
            .caseReference(caseReference)
            .parties(Set.of(claimantPartyEntity))
            .claims(List.of(ClaimEntity.builder()
                                .claimParties(
                                    List.of(ClaimPartyEntity.builder()
                                                .role(PartyRole.CLAIMANT)
                                                .party(claimantPartyEntity)
                                                .build(),
                                            ClaimPartyEntity.builder()
                                                .role(PartyRole.DEFENDANT)
                                                .party(defendantParty)
                                                .build()))
                                .build()
            )).build();
    }

}
