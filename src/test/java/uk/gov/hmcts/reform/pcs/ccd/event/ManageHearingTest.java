package uk.gov.hmcts.reform.pcs.ccd.event;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.CaseLocation;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.Hearing;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.HearingChange;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.ManageHearingOption;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.hearing.ConfirmationBodyRenderer;
import uk.gov.hmcts.reform.pcs.ccd.event.hearing.ManageHearing;
import uk.gov.hmcts.reform.pcs.ccd.page.managehearing.ManageHearingConfigurer;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingChangeNotice;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingNoticeScheduler;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingService;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingService.HearingUpdate;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicMultiSelectStringList;
import uk.gov.hmcts.reform.pcs.location.model.CourtVenue;
import uk.gov.hmcts.reform.pcs.location.service.LocationReferenceService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static java.time.Month.JULY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mock.Strictness.LENIENT;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class ManageHearingTest extends BaseEventTest {

    private static final int BASE_LOCATION_ID = 1;
    private static final LocalDateTime FIXED_TEST_TIME = LocalDate.of(2026, JULY, 10).atTime(10, 20);

    @Mock
    private ManageHearingConfigurer manageHearingConfigurer;
    @Mock
    private HearingService hearingService;
    @Mock
    private LocationReferenceService locationReferenceService;
    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private ConfirmationBodyRenderer confirmationBodyRenderer;
    @Mock
    private HearingNoticeScheduler hearingNoticeScheduler;
    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private PcsCaseEntity pcsCaseEntity;

    @InjectMocks
    private ManageHearing underTest;

    @BeforeEach
    void setUp() {
        underTest = new ManageHearing(manageHearingConfigurer, hearingService, locationReferenceService,
                                      pcsCaseService, confirmationBodyRenderer,
                                      hearingNoticeScheduler, featureToggleService);
        setEventUnderTest(underTest);
        lenient().when(hearingService.addHearing(anyLong(), any())).thenReturn(HearingEntity.builder().build());
        lenient().when(hearingService.updateHearing(anyLong(), any(), anyBoolean()))
            .thenReturn(new HearingUpdate(HearingEntity.builder().build(), null, List.of()));
        lenient().when(hearingService.cancelHearing(anyLong(), any(), anyBoolean())).thenReturn(Optional.empty());
    }

    @Test
    void shouldBeConfiguredForManageHearingStates() {
        assertConfiguredForStates(
            State.CASE_ISSUED,
            State.CASE_PROGRESSION,
            State.BREATHING_SPACE,
            State.JUDICIAL_REFERRAL,
            State.HEARING_READINESS,
            State.PREPARE_FOR_HEARING_CONDUCT_HEARING,
            State.DECISION_OUTCOME,
            State.ALL_FINAL_ORDERS_ISSUED
        );
    }

    @Test
    void shouldConfigurePages() {
        // Given
        PCSCase pcsCase = PCSCase.builder().build();

        // When
        callSubmitHandler(pcsCase);

        // Then
        verify(manageHearingConfigurer).configurePages(any(PageBuilder.class));
    }

    @Nested
    @DisplayName("Start Handler")
    class StartHandlerTests {

        @Mock(strictness = LENIENT)
        private CaseLocation caseLocation;

        @BeforeEach
        void setUp() {
            when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseEntity);
            when(hearingService.buildPartyList(pcsCaseEntity)).thenReturn(DynamicMultiSelectStringList.builder()
                .value(List.of())
                .listItems(List.of())
                .build());
            lenient().when(hearingService.buildHearingSelection(pcsCaseEntity))
                .thenReturn(DynamicStringList.builder().listItems(List.of()).build());
            when(caseLocation.getBaseLocation()).thenReturn(Integer.toString(BASE_LOCATION_ID));
        }

        @ParameterizedTest
        @MethodSource("hearingScenarios")
        void shouldSetShowManageHearingFlags(List<HearingEntity> hearingEntities,
                                             VerticalYesNo expectedShowManageHearingPage,
                                             ManageHearingOption expectedManageHearingOption) {
            // Given
            PCSCase pcsCase = PCSCase.builder()
                .caseManagementLocation(caseLocation)
                .featureFlags(FeatureFlags.builder().caseManagementR2Enabled(VerticalYesNo.YES).build())
                .hearing(new Hearing())
                .build();

            when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseEntity);
            when(hearingService.buildHearingSelection(pcsCaseEntity)).thenReturn(DynamicStringList.builder()
                .listItems(hearingEntities.stream().filter(hearing -> !Boolean.TRUE.equals(hearing.getCancelled()))
                    .map(hearing -> DynamicStringListElement.builder().code("1").label("Hearing").build()).toList())
                .build());

            // When
            PCSCase response = callStartHandler(pcsCase);

            // Then
            assertThat(response.getShowManageHearingPage()).isEqualTo(expectedShowManageHearingPage);
            assertThat(response.getManageHearingOption()).isEqualTo(expectedManageHearingOption);
        }

        private static Stream<Arguments> hearingScenarios() {
            return Stream.of(
                arguments(
                    List.of(),
                    VerticalYesNo.NO,
                    ManageHearingOption.ADD),
                arguments(
                    List.of(createHearing(FIXED_TEST_TIME.minusSeconds(1))),
                    VerticalYesNo.YES,
                    null
                ),
                arguments(
                    List.of(createCancelledHearing(FIXED_TEST_TIME.plusSeconds(1))),
                    VerticalYesNo.NO,
                    ManageHearingOption.ADD
                ),
                arguments(
                    List.of(createHearing(FIXED_TEST_TIME.plusSeconds(1))),
                    VerticalYesNo.YES,
                    null
                ),
                arguments(
                    List.of(
                        createCancelledHearing(FIXED_TEST_TIME.plusSeconds(1)),
                        createHearing(FIXED_TEST_TIME.plusSeconds(2))),
                    VerticalYesNo.YES,
                    null
                )
            );
        }

        @Test
        void shouldSetHearingLocation() {
            // Given
            String expectedHearingLocation = "Hearing location name";

            PCSCase pcsCase = PCSCase.builder()
                .caseManagementLocation(caseLocation)
                .build();

            stubHearingLocation(expectedHearingLocation);

            // When
            PCSCase response = callStartHandler(pcsCase);

            // Then
            assertThat(response.getHearingLocation()).isEqualTo(expectedHearingLocation);
        }

        @Test
        void shouldClearSelectedHearingIdOnStart() {
            PCSCase response = callStartHandler(PCSCase.builder().selectedHearingId("stale-selected-id").build());
            assertThat(response.getSelectedHearingId()).isNull();
        }

        @Test
        void shouldHandleNoCaseManagementLocation() {
            // Given
            PCSCase pcsCase = PCSCase.builder()
                .build();

            // When
            PCSCase response = callStartHandler(pcsCase);

            // Then
            assertThat(response.getHearingLocation()).isEqualTo("Unable to find hearing location");
        }

        @Test
        void shouldHandleExceptionGettingHearingVenue() {
            // Given
            PCSCase pcsCase = PCSCase.builder()
                .caseManagementLocation(caseLocation)
                .build();

            when(locationReferenceService.getCourtVenues(List.of(BASE_LOCATION_ID))).thenThrow(new RuntimeException());

            // When
            PCSCase response = callStartHandler(pcsCase);

            // Then
            assertThat(response.getHearingLocation()).isEqualTo("Unable to find hearing location");
        }

        @Test
        void shouldHandleNoResultGettingHearingVenue() {
            // Given
            PCSCase pcsCase = PCSCase.builder()
                .caseManagementLocation(caseLocation)
                .build();

            when(locationReferenceService.getCourtVenues(List.of(BASE_LOCATION_ID))).thenReturn(List.of());

            // When
            PCSCase response = callStartHandler(pcsCase);

            // Then
            assertThat(response.getHearingLocation()).isEqualTo("Unable to find hearing location");
        }

        private static HearingEntity createHearing(LocalDateTime hearingDate) {
            return HearingEntity.builder()
                .id(1)
                .hearingDate(hearingDate)
                .build();
        }

        private static HearingEntity createCancelledHearing(LocalDateTime hearingDate) {
            return HearingEntity.builder()
                .hearingDate(hearingDate)
                .cancelled(true)
                .build();
        }

        private void stubHearingLocation(String expectedHearingLocation) {
            CourtVenue courtVenue = mock(CourtVenue.class);
            when(locationReferenceService.getCourtVenues(List.of(BASE_LOCATION_ID))).thenReturn(List.of(courtVenue));
            when(courtVenue.courtName()).thenReturn(expectedHearingLocation);
        }

    }

    @Nested
    @DisplayName("Submit Handler")
    class SubmitHandlerTests {

        @Test
        void shouldAddHearingOnSubmit() {
            // Given
            AddressUK address = AddressUK.builder().build();

            PCSCase pcsCase = PCSCase.builder()
                .propertyAddress(address)
                .manageHearingOption(ManageHearingOption.ADD)
                .caseNameHmctsInternal("Claimant v Defendant")
                .build();

            String expectedConfirmationBody = "confirmation body";
            when(confirmationBodyRenderer.renderHearingAddedConfirmationBody(pcsCase, TEST_CASE_REFERENCE))
                .thenReturn(expectedConfirmationBody);

            // When
            SubmitResponse<State> submitResponse = callSubmitHandler(pcsCase);

            // Then
            verify(hearingService).addHearing(TEST_CASE_REFERENCE, pcsCase);
            assertThat(submitResponse.getConfirmationBody()).isEqualTo(expectedConfirmationBody);
        }

        @Test
        void shouldAddHearingOnSubmitWhenMangeHearingPageWasNotShown() {
            // Given
            AddressUK address = AddressUK.builder().build();

            PCSCase pcsCase = PCSCase.builder()
                .propertyAddress(address)
                .caseNameHmctsInternal("Claimant v Defendant")
                .showManageHearingPage(VerticalYesNo.NO)
                .build();

            String expectedConfirmationBody = "confirmation body";
            when(confirmationBodyRenderer.renderHearingAddedConfirmationBody(pcsCase, TEST_CASE_REFERENCE))
                .thenReturn(expectedConfirmationBody);

            // When
            SubmitResponse<State> submitResponse = callSubmitHandler(pcsCase);

            // Then
            verify(hearingService).addHearing(TEST_CASE_REFERENCE, pcsCase);
            assertThat(submitResponse.getConfirmationBody()).isEqualTo(expectedConfirmationBody);
        }

        @Test
        void shouldNotAddHearingWhenManageHearingOptionIsNotAdd() {
            // Given
            AddressUK address = AddressUK.builder().build();

            PCSCase pcsCase = PCSCase.builder()
                .propertyAddress(address)
                .manageHearingOption(ManageHearingOption.CANCEL)
                .showManageHearingPage(VerticalYesNo.YES)
                .caseNameHmctsInternal("Claimant v Defendant")
                .build();

            // When
            callSubmitHandler(pcsCase);

            // Then
            verify(hearingService, never()).addHearing(TEST_CASE_REFERENCE, pcsCase);
        }

        @Test
        void shouldUpdateHearingOnSubmitWhenManageHearingOptionIsEdit() {
            // Given
            PCSCase pcsCase = PCSCase.builder()
                .manageHearingOption(ManageHearingOption.EDIT)
                .showManageHearingPage(VerticalYesNo.YES)
                .build();

            String expectedConfirmationBody = "confirmation body";
            when(confirmationBodyRenderer.renderHearingEditedConfirmationBody(pcsCase, TEST_CASE_REFERENCE))
                .thenReturn(expectedConfirmationBody);

            // When
            SubmitResponse<State> submitResponse = callSubmitHandler(pcsCase);

            // Then
            verify(hearingService).updateHearing(TEST_CASE_REFERENCE, pcsCase, false);
            assertThat(submitResponse.getConfirmationBody()).isEqualTo(expectedConfirmationBody);
        }

        @Test
        void shouldCancelHearingOnSubmitWhenManageHearingOptionIsCancel() {
            // Given
            Hearing hearing = Hearing.builder().build();
            PCSCase pcsCase = PCSCase.builder()
                .hearing(hearing)
                .manageHearingOption(ManageHearingOption.CANCEL)
                .showManageHearingPage(VerticalYesNo.YES)
                .build();

            String expectedConfirmationBody = "confirmation body";
            when(confirmationBodyRenderer.renderHearingCancelledConfirmationBody(pcsCase, TEST_CASE_REFERENCE))
                .thenReturn(expectedConfirmationBody);

            // When
            SubmitResponse<State> submitResponse = callSubmitHandler(pcsCase);

            // Then
            verify(hearingService).cancelHearing(TEST_CASE_REFERENCE, pcsCase, false);
            assertThat(submitResponse.getConfirmationBody()).isEqualTo(expectedConfirmationBody);
            verifyNoInteractions(hearingNoticeScheduler);
        }

        @Test
        void shouldScheduleHearingNoticesForAddedHearing() {
            // Given
            PCSCase pcsCase = PCSCase.builder()
                .manageHearingOption(ManageHearingOption.ADD)
                .showManageHearingPage(VerticalYesNo.YES)
                .build();
            HearingEntity addedHearing = HearingEntity.builder().id(1).build();
            when(hearingService.addHearing(TEST_CASE_REFERENCE, pcsCase)).thenReturn(addedHearing);

            // When
            callSubmitHandler(pcsCase);

            // Then
            verify(hearingNoticeScheduler).scheduleHearingNoticeGeneration(TEST_CASE_REFERENCE, addedHearing, false);
        }

        @Test
        void shouldScheduleHearingNoticesForUpdatedHearing() {
            // Given
            PCSCase pcsCase = PCSCase.builder()
                .manageHearingOption(ManageHearingOption.EDIT)
                .showManageHearingPage(VerticalYesNo.YES)
                .build();
            HearingEntity updatedHearing = HearingEntity.builder().id(2).build();
            when(hearingService.updateHearing(TEST_CASE_REFERENCE, pcsCase, false))
                .thenReturn(new HearingUpdate(updatedHearing, null, List.of()));

            // When
            callSubmitHandler(pcsCase);

            // Then
            verify(hearingNoticeScheduler).scheduleHearingNoticeGeneration(TEST_CASE_REFERENCE, updatedHearing, false);
            verify(hearingNoticeScheduler, never()).scheduleHearingChangeNotice(anyLong(), any());
        }

        @Test
        void shouldScheduleHearingChangeNoticeInsteadOfNoticeOfHearingForAdjournedHearing() {
            // Given
            when(featureToggleService.isEnabled(FeatureFlag.CASE_MANAGEMENT_R2)).thenReturn(true);
            PCSCase pcsCase = PCSCase.builder()
                .manageHearingOption(ManageHearingOption.EDIT)
                .showManageHearingPage(VerticalYesNo.YES)
                .build();
            HearingChangeNotice adjournment = new HearingChangeNotice(2, HearingChange.ADJOURNED, 3,
                LocalDateTime.of(2030, 1, 2, 10, 0), null);
            when(hearingService.updateHearing(TEST_CASE_REFERENCE, pcsCase, true))
                .thenReturn(new HearingUpdate(HearingEntity.builder().id(2).build(), adjournment, List.of()));

            // When
            callSubmitHandler(pcsCase);

            // Then
            verify(hearingNoticeScheduler).scheduleHearingChangeNotice(TEST_CASE_REFERENCE, adjournment);
            verify(hearingNoticeScheduler, never()).scheduleHearingNoticeGeneration(anyLong(), any(), anyBoolean());
        }

        @Test
        void shouldScheduleHearingChangeNoticeForVacatedHearing() {
            // Given
            when(featureToggleService.isEnabled(FeatureFlag.CASE_MANAGEMENT_R2)).thenReturn(true);
            PCSCase pcsCase = PCSCase.builder()
                .hearing(Hearing.builder().build())
                .manageHearingOption(ManageHearingOption.CANCEL)
                .showManageHearingPage(VerticalYesNo.YES)
                .build();
            HearingChangeNotice vacation = new HearingChangeNotice(2, HearingChange.VACATED, 3,
                LocalDateTime.of(2030, 1, 2, 10, 0), null);
            when(hearingService.cancelHearing(TEST_CASE_REFERENCE, pcsCase, true)).thenReturn(Optional.of(vacation));

            // When
            callSubmitHandler(pcsCase);

            // Then
            verify(hearingNoticeScheduler).scheduleHearingChangeNotice(TEST_CASE_REFERENCE, vacation);
        }
    }

}
