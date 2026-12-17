package uk.gov.hmcts.reform.pcs.ccd.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.DisplayContext;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.ccd.sdk.api.FieldCollection;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseJsonMerger;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftChanges;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.TestClaimRoutingFlags;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.DraftProgressService;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.EventPages;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskList;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskListRegistry;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskListSummaryRenderer;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.resumePossessionClaim;

@ExtendWith(MockitoExtension.class)
@SuppressWarnings({"unchecked", "rawtypes"})
class RentSectionRoutingFromAnswersTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final String PAGE = "assuredNoArrearsGroundsForPossession";

    private final ObjectMapper objectMapper = new JacksonConfiguration().draftCaseDataObjectMapper();
    private final DraftCaseJsonMerger merger = new DraftCaseJsonMerger(objectMapper);
    private final AtomicReference<String> storedDraft = new AtomicReference<>();

    @Mock
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private SecurityContextService securityContextService;
    @Mock
    private FeatureFlagView featureFlagView;

    @Test
    void shouldWorkOutTheRentSectionFromTheAnswersWhenContinuingTheEnglandAssuredNoArrearsGroundsPage() {
        // Given: the page shows showRentSectionPage read-only and never shown, so Manage Case sends it back as nothing,
        // and the draft's flag is out of date
        FieldCollection fieldCollection = FieldCollection.builder()
            .fields(List.of(
                Field.builder().id("noRentArrears_Reasons").page(PAGE).context(DisplayContext.Optional),
                Field.builder().id("showRentSectionPage").page(PAGE).context(DisplayContext.ReadOnly)
                    .showCondition(ShowConditions.NEVER_SHOW)))
            .build();
        TaskListRegistry registry = new TaskListRegistry();
        TaskList<PCSCase> taskList = new TaskList<>("PCS", "PCS", resumePossessionClaim.name());
        taskList.setEventPages(() -> EventPages.from(fieldCollection));
        registry.register(resumePossessionClaim, taskList);

        storedDraft.set("{\"showRentSectionPage\":\"NO\",\"noRentArrears_Reasons\":\"old\","
                            + "\"tenancy_TypeOfTenancyLicence\":\"ASSURED_TENANCY\","
                            + "\"claimDueToRentArrears\":\"YES\"}");
        lenient().when(draftCaseDataService.getUnsubmittedCaseDataJson(CASE_REFERENCE, resumePossessionClaim))
            .thenAnswer(invocation -> Optional.ofNullable(storedDraft.get()));
        lenient().doAnswer(invocation -> {
            String patch = objectMapper.writeValueAsString(invocation.getArgument(1));
            DraftChanges changes = invocation.getArgument(3);
            String base = merger.removeKeys(storedDraft.get(), changes.replacedKeys());
            storedDraft.set(merger.applyChanges(merger.mergeJson(base, patch), changes));
            return null;
        }).when(draftCaseDataService).patchUnsubmittedEventData(anyLong(), any(), any(), any(DraftChanges.class));

        DraftProgressService service = new DraftProgressService(
            draftCaseDataService, merger, objectMapper, registry, securityContextService, featureFlagView,
            new TaskListSummaryRenderer(objectMapper, new AddressFormatter(), new MoneyFormatter()),
            TestClaimRoutingFlags.create());

        // When: the user continues the page, emptying the optional reasons
        PCSCase payload = PCSCase.builder().build();
        service.mergeSavedAnswers(CASE_REFERENCE, resumePossessionClaim, PAGE, payload);
        service.saveAnswers(CASE_REFERENCE, resumePossessionClaim, PAGE, true, payload, service.snapshot(payload),
                            null);

        // Then: the rent section applies, whatever the draft's flag says
        assertThat(payload.getShowRentSectionPage()).isEqualTo(YesOrNo.YES);
        PCSCase submitPayload = PCSCase.builder().build();
        service.mergeSavedAnswersForSubmit(CASE_REFERENCE, resumePossessionClaim, submitPayload);
        assertThat(submitPayload.getShowRentSectionPage()).isEqualTo(YesOrNo.YES);
        assertThat(ClaimTaskListSections.proofOfRentArrears(TestClaimRoutingFlags.create()::claimsRentArrears)
            .appliesTo(submitPayload)).isTrue();
        assertThat(readTree(storedDraft.get()).has("noRentArrears_Reasons")).as("the cleared answer").isFalse();
    }

    private com.fasterxml.jackson.databind.JsonNode readTree(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
