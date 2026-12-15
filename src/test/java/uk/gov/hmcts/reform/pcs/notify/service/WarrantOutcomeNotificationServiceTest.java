package uk.gov.hmcts.reform.pcs.notify.service;


import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.bailiff.WarrantReturn;
import uk.gov.hmcts.reform.pcs.ccd.domain.bailiff.WarrantReturnName;
import uk.gov.hmcts.reform.pcs.ccd.domain.bailiff.WarrantReturnType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseNameFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReferenceFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.notify.PebbleEmailTemplate;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationClaimType;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationRecipient;
import uk.gov.hmcts.reform.pcs.notify.template.EmailTemplateLanguage;
import uk.gov.hmcts.reform.pcs.notify.template.WarrantOutcomeEmailTemplate;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.TemplatePersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.enforcement.WarrantOutcomePersonalisation;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.junit.jupiter.params.provider.EnumSource.Mode.EXCLUDE;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mock.Strictness.LENIENT;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WarrantOutcomeNotificationServiceTest {

    private static final String MANAGE_CASE_BASE_URL = "https://manage.case";
    private static final long CASE_REFERENCE = 1234L;

    @Mock
    private NotificationService notificationService;
    @Mock
    private EmailService emailService;
    @Mock
    private CaseNameFormatter caseNameFormatter;
    @Mock(strictness = LENIENT)
    private PartyService partyService;
    @Mock(strictness = LENIENT)
    private PcsCaseService pcsCaseService;
    @Mock
    private CaseReferenceFormatter caseReferenceFormatter;
    @Mock(strictness = LENIENT)
    private PcsCaseEntity pcsCaseEntity;
    @Mock(strictness = LENIENT)
    private ClaimEntity claimEntity;
    @Mock
    private PartyEntity claimantParty;

    @Captor
    private ArgumentCaptor<TemplatePersonalisation> personalisationCaptor;

    private WarrantOutcomeNotificationService underTest;

    @BeforeEach
    void setUp() {

        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(pcsCaseEntity.getCaseReference()).thenReturn(CASE_REFERENCE);
        when(pcsCaseEntity.getMainClaim()).thenReturn(claimEntity);
        when(partyService.getPrimaryClaimantPartyEntity(pcsCaseEntity)).thenReturn(claimantParty);

        underTest = new WarrantOutcomeNotificationService(
            notificationService,
            emailService,
            partyService,
            caseNameFormatter,
            caseReferenceFormatter,
            MANAGE_CASE_BASE_URL
        );
    }

    @ParameterizedTest
    @MethodSource("finalReturnTypeEmailScenarios")
    void shouldSendEmailForFinalReturnType(WarrantReturnName warrantReturnName,
                                           WarrantOutcomeEmailTemplate expectedEmailTemplate,
                                           boolean expectBailiffComments) {

        // Given
        String bailiffComments = "Some bailiff comments";

        WarrantReturn warrantReturn = WarrantReturn.builder()
            .returnType(WarrantReturnType.FINAL)
            .returnName(warrantReturnName)
            .additionalDetails(bailiffComments)
            .build();

        NotificationRecipient claimantRecipient = stubClaimantRecipient();

        // When
        underTest.sendWarrantOutcomeEmail(warrantReturn, pcsCaseEntity);

        // Then
        verify(emailService).sendEmail(eq(claimantRecipient),
                                       eq(expectedEmailTemplate),
                                       eq(EmailTemplateLanguage.ENGLISH),
                                       personalisationCaptor.capture(),
                                       eq(NotificationClaimType.ENFORCEMENT)
        );

        WarrantOutcomePersonalisation warrantOutcomePersonalisation
            = (WarrantOutcomePersonalisation) personalisationCaptor.getValue();

        assertThat(warrantOutcomePersonalisation.getCaseOverviewUrl())
            .isEqualTo("%s/cases/case-details/PCS/PCS/%d", MANAGE_CASE_BASE_URL, CASE_REFERENCE);

        if (expectBailiffComments) {
            assertThat(warrantOutcomePersonalisation.getBailiffComments()).isEqualTo(bailiffComments);
        } else {
            assertThat(warrantOutcomePersonalisation.getBailiffComments()).isNull();
        }
    }

    @ParameterizedTest
    @EnumSource(value = WarrantReturnName.class, names = {"POSSESSION_ORDER_SET_ASIDE", "EVICTION_SUCCESSFUL"})
    void shouldNotSendEmailForSpecificFinalReturnNames(WarrantReturnName warrantReturnName) {
        // Given
        WarrantReturn warrantReturn = WarrantReturn.builder()
            .returnType(WarrantReturnType.FINAL)
            .returnName(warrantReturnName)
            .additionalDetails("Some bailiff comments")
            .build();

        // When
        underTest.sendWarrantOutcomeEmail(warrantReturn, pcsCaseEntity);

        // Then
        verify(notificationService, never()).sendEmail(any(), any(), any(), any());
    }

    @ParameterizedTest
    @EnumSource(value = WarrantReturnName.class,
        mode = EXCLUDE,
        names = {"WARRANT_WITHDRAWN", "WARRANT_SUSPENDED", "NO_REPLY_TO_ADDITIONAL_INFORMATION_REQUEST",
            "EVICTION_UNSUCCESSFUL_OTHER", "NO_CLAIMANT_OR_AGENT", "WARRANT_ISSUED_IN_ERROR", "WARRANT_EXPIRED",
            "UNABLE_TO_GAIN_ACCESS", "EVICTION_NOT_CONFIRMED", "NO_LOCKSMITH", "NO_ANIMAL_HANDLER"})
    void shouldNotSendEmailForUnexpectedFinalReturnName(WarrantReturnName warrantReturnName) {
        // Given
        WarrantReturn warrantReturn = WarrantReturn.builder()
            .returnType(WarrantReturnType.FINAL)
            .returnName(warrantReturnName)
            .additionalDetails("Some bailiff comments")
            .build();

        // When
        underTest.sendWarrantOutcomeEmail(warrantReturn, pcsCaseEntity);

        // Then
        verify(notificationService, never()).sendEmail(any(), any(), any(), any());
    }

    @ParameterizedTest
    @MethodSource("interimReturnTypeEmailScenarios")
    void shouldSendEmailForInterimReturnType(WarrantReturnName warrantReturnName,
                                             WarrantOutcomeEmailTemplate expectedEmailTemplate) {

        // Given
        WarrantReturn warrantReturn = WarrantReturn.builder()
            .returnType(WarrantReturnType.INTERIM)
            .returnName(warrantReturnName)
            .additionalDetails("Some bailiff comments")
            .build();

        NotificationRecipient claimantRecipient = stubClaimantRecipient();

        // When
        underTest.sendWarrantOutcomeEmail(warrantReturn, pcsCaseEntity);

        // Then
        verify(emailService).sendEmail(eq(claimantRecipient),
                                       eq(expectedEmailTemplate),
                                       eq(EmailTemplateLanguage.ENGLISH),
                                       personalisationCaptor.capture(),
                                       eq(NotificationClaimType.ENFORCEMENT)
        );

        WarrantOutcomePersonalisation warrantOutcomePersonalisation
            = (WarrantOutcomePersonalisation) personalisationCaptor.getValue();

        assertThat(warrantOutcomePersonalisation.getCaseOverviewUrl())
            .isEqualTo("%s/cases/case-details/PCS/PCS/%d", MANAGE_CASE_BASE_URL, CASE_REFERENCE);
        assertThat(warrantOutcomePersonalisation.getBailiffComments()).isNull();
    }

    @ParameterizedTest
    @EnumSource(value = WarrantReturnName.class,
        mode = EXCLUDE,
        names = {"REOPEN_WARRANT", "CLAIMANT_ADVISED_DEFENDANT_BREATHING_SPACE", "APPLICATION_UNSUCCESSFUL",
            "ADDITIONAL_INFORMATION_REQUEST", "OTHER_INTERIM_RETURN", "DEFENDANT_STATES_IN_BREATHING_SPACE",
            "NO_ANIMAL_HANDLER", "NO_POLICE_PRESENCE", "CHILDREN_UNATTENDED", "CROWDS_OR_PROTESTS",
            "OBSTRUCTION_BY_DEFENDANTS", "SAFEGUARDING_OR_VULNERABILITY_CONCERNS"})
    void shouldNotSendEmailForUnexpectedInterimReturnName(WarrantReturnName warrantReturnName) {
        // Given
        WarrantReturn warrantReturn = WarrantReturn.builder()
            .returnType(WarrantReturnType.INTERIM)
            .returnName(warrantReturnName)
            .additionalDetails("Some bailiff comments")
            .build();

        // When
        underTest.sendWarrantOutcomeEmail(warrantReturn, pcsCaseEntity);

        // Then
        verifyNoInteractions(emailService);
    }

    @Test
    void shouldNotSendEmailForNullReturnType() {
        // Given
        WarrantReturn warrantReturn = WarrantReturn.builder()
            .returnType(null)
            .returnName(WarrantReturnName.WARRANT_WITHDRAWN)
            .additionalDetails("Some bailiff comments")
            .build();

        // When
        underTest.sendWarrantOutcomeEmail(warrantReturn, pcsCaseEntity);

        // Then
        verifyNoInteractions(emailService);
    }

    @ParameterizedTest
    @MethodSource("languageScenarios")
    void shouldSetLanguageBasedOnLegislativeCountry(LegislativeCountry legislativeCountry,
                                                    EmailTemplateLanguage expectedTemplateLanguage) {
        // Given
        when(pcsCaseEntity.getLegislativeCountry()).thenReturn(legislativeCountry);


        WarrantReturn warrantReturn = WarrantReturn.builder()
            .returnType(WarrantReturnType.FINAL)
            .returnName(WarrantReturnName.WARRANT_EXPIRED)
            .build();

        NotificationRecipient claimantRecipient = stubClaimantRecipient();

        // When
        underTest.sendWarrantOutcomeEmail(warrantReturn, pcsCaseEntity);

        // Then
        verify(emailService).sendEmail(eq(claimantRecipient),
                                       any(PebbleEmailTemplate.class),
                                       eq(expectedTemplateLanguage),
                                       any(TemplatePersonalisation.class),
                                       any(NotificationClaimType.class)
        );

    }

    @Test
    void shouldPopulatePersonalisationFields() {
        // Given
        String expectedPartyName = "Some party name";
        String expectedComments = "Some bailiff comments";
        String expectedFormattedCaseReference = "Some formatted case reference";
        String expectedCaseName = "Some case name";

        when(partyService.getPartyName(claimantParty)).thenReturn(expectedPartyName);
        when(caseReferenceFormatter.formatCaseReferenceWithDashes(CASE_REFERENCE))
            .thenReturn(expectedFormattedCaseReference);
        when(caseNameFormatter.formatCaseName(pcsCaseEntity)).thenReturn(expectedCaseName);

        NotificationRecipient claimantRecipient = stubClaimantRecipient();

        WarrantReturn warrantReturn = WarrantReturn.builder()
            .returnType(WarrantReturnType.FINAL)
            .returnName(WarrantReturnName.EVICTION_UNSUCCESSFUL_OTHER)
            .additionalDetails(expectedComments)
            .build();

        // When
        underTest.sendWarrantOutcomeEmail(warrantReturn, pcsCaseEntity);

        // Then
        verify(emailService).sendEmail(eq(claimantRecipient),
                                       any(),
                                       eq(EmailTemplateLanguage.ENGLISH),
                                       personalisationCaptor.capture(),
                                       eq(NotificationClaimType.ENFORCEMENT)
        );


        WarrantOutcomePersonalisation warrantOutcomePersonalisation
            = (WarrantOutcomePersonalisation) personalisationCaptor.getValue();

        assertThat(warrantOutcomePersonalisation.getSalutationName()).isEqualTo(expectedPartyName);
        assertThat(warrantOutcomePersonalisation.getCaseNumber()).isEqualTo(expectedFormattedCaseReference);
        assertThat(warrantOutcomePersonalisation.getCaseName()).isEqualTo(expectedCaseName);
        assertThat(warrantOutcomePersonalisation.getCaseOverviewUrl())
            .isEqualTo("%s/cases/case-details/PCS/PCS/%d", MANAGE_CASE_BASE_URL, CASE_REFERENCE);
        assertThat(warrantOutcomePersonalisation.getBailiffComments()).isEqualTo(expectedComments);
    }

    private static Stream<Arguments> finalReturnTypeEmailScenarios() {
        return Stream.of(
            arguments(
                WarrantReturnName.WARRANT_WITHDRAWN,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_WITHDRAWN,
                false // expectBailiffComments
            ),
            arguments(
                WarrantReturnName.WARRANT_SUSPENDED,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_SUSPENDED,
                false
            ),
            arguments(
                WarrantReturnName.NO_REPLY_TO_ADDITIONAL_INFORMATION_REQUEST,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_NO_REPLY_ADDITIONAL_INFO,
                false
            ),
            arguments(
                WarrantReturnName.EVICTION_UNSUCCESSFUL_OTHER,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_EVICTION_UNSUCCESSFUL_OTHER,
                true
            ),
            arguments(
                WarrantReturnName.NO_CLAIMANT_OR_AGENT,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_NO_CLAIMANT_OR_AGENT,
                false
            ),
            arguments(
                WarrantReturnName.WARRANT_ISSUED_IN_ERROR,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_ISSUED_IN_ERROR,
                false
            ),
            arguments(
                WarrantReturnName.WARRANT_EXPIRED,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_EXPIRED,
                false
            ),
            arguments(
                WarrantReturnName.UNABLE_TO_GAIN_ACCESS,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_UNABLE_TO_GAIN_ACCESS,
                false
            ),
            arguments(
                WarrantReturnName.EVICTION_NOT_CONFIRMED,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_EVICTION_NOT_CONFIRMED,
                false
            ),
            arguments(
                WarrantReturnName.NO_LOCKSMITH,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_NO_LOCKSMITH_ARRANGED,
                false
            ),
            arguments(
                WarrantReturnName.NO_ANIMAL_HANDLER,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_NO_ANIMAL_HANDLER_ARRANGED,
                false
            )
        );
    }

    private static Stream<Arguments> interimReturnTypeEmailScenarios() {
        return Stream.of(
            arguments(
                WarrantReturnName.REOPEN_WARRANT,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_REOPENED
            ),
            arguments(
                WarrantReturnName.CLAIMANT_ADVISED_DEFENDANT_BREATHING_SPACE,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_CLAIMANT_ADVISED_BREATHING_SPACE
            ),
            arguments(
                WarrantReturnName.APPLICATION_UNSUCCESSFUL,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_APPLICATION_UNSUCCESSFUL
            ),
            arguments(
                WarrantReturnName.ADDITIONAL_INFORMATION_REQUEST,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_ADDITIONAL_INFORMATION_REQUEST
            ),
            arguments(
                WarrantReturnName.OTHER_INTERIM_RETURN,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_OTHER_INTERIM_RETURN
            ),
            arguments(
                WarrantReturnName.DEFENDANT_STATES_IN_BREATHING_SPACE,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_DEFENDANT_STATES_IN_BREATHING_SPACE
            ),
            arguments(
                WarrantReturnName.NO_ANIMAL_HANDLER,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_NO_ANIMAL_HANDLER_BECAUSE_UNAWARE
            ),
            arguments(
                WarrantReturnName.NO_POLICE_PRESENCE,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_POLICE_DID_NOT_ATTEND
            ),
            arguments(
                WarrantReturnName.CHILDREN_UNATTENDED,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_CHILDREN_UNATTENDED
            ),
            arguments(
                WarrantReturnName.CROWDS_OR_PROTESTS,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_CROWDS_OR_PROTESTS
            ),
            arguments(
                WarrantReturnName.OBSTRUCTION_BY_DEFENDANTS,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_OBSTRUCTION_BY_DEFENDANTS
            ),
            arguments(
                WarrantReturnName.SAFEGUARDING_OR_VULNERABILITY_CONCERNS,
                WarrantOutcomeEmailTemplate.WARRANT_OUTCOME_SAFEGUARDING_OR_VULNERABILITY
            )
        );
    }

    private NotificationRecipient stubClaimantRecipient() {
        NotificationRecipient claimantRecipient = mock(NotificationRecipient.class);
        when(notificationService.claimantRecipient(claimEntity, claimantParty)).thenReturn(claimantRecipient);
        return claimantRecipient;
    }

    private static Stream<Arguments> languageScenarios() {
        return Stream.of(
            arguments(LegislativeCountry.ENGLAND, EmailTemplateLanguage.ENGLISH),
            arguments(LegislativeCountry.WALES, EmailTemplateLanguage.WELSH),
            arguments(LegislativeCountry.SCOTLAND, EmailTemplateLanguage.ENGLISH),
            arguments(LegislativeCountry.ISLE_OF_MAN, EmailTemplateLanguage.ENGLISH),
            arguments(LegislativeCountry.CHANNEL_ISLANDS, EmailTemplateLanguage.ENGLISH),
            arguments(LegislativeCountry.NORTHERN_IRELAND, EmailTemplateLanguage.ENGLISH)
        );
    }

}
