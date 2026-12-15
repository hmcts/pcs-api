package uk.gov.hmcts.reform.pcs.ccd.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.CaseType;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.TaskListSection;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reads the definition written by {@code generateCCDConfig}, so a page ID the task list names that the event does
 * not have fails here rather than leaving a section that can never be Done. Runs from the {@code definitionTest} task.
 */
@Tag("ccd-definition")
class ClaimTaskListPageIdsTest {

    private static final Path EVENT_FIELDS = Path.of(
        "build/definitions", CaseType.getCaseType(), "CaseEventToFields", "resumePossessionClaim.json");

    @Test
    void shouldNameOnlyPagesTheMakeAClaimEventHas() throws IOException {
        assertThat(EVENT_FIELDS).as("run generateCCDConfig first").isRegularFile();
        Set<String> pageIds = new HashSet<>();
        for (JsonNode row : new ObjectMapper().readTree(EVENT_FIELDS.toFile())) {
            pageIds.add(row.get("PageID").asText());
        }

        List<TaskListSection<PCSCase>> sections = List.of(
            ClaimTaskListSections.aboutYou(), ClaimTaskListSections.aboutTheDefendants(),
            ClaimTaskListSections.aboutTheTenancy(), ClaimTaskListSections.aboutTheNotice(),
            ClaimTaskListSections.proofOfRentArrears(), ClaimTaskListSections.circumstances(),
            ClaimTaskListSections.uploadDocuments(), ClaimTaskListSections.checkYourAnswersAndSubmit());
        FeatureFlags flags = FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.YES)
            .release1dot2Enabled(VerticalYesNo.YES).walesMakeAClaimEnabled(VerticalYesNo.YES).build();

        List<String> named = new ArrayList<>();
        for (TaskListSection<PCSCase> section : sections) {
            named.addAll(section.getPossibleTerminalPages());
            for (LegislativeCountry country : LegislativeCountry.values()) {
                PCSCase data = PCSCase.builder().legislativeCountry(country).featureFlags(flags)
                    .noticeServed(YesOrNo.YES).build();
                named.addAll(entryPage(section, data));
                named.addAll(section.terminalPagesFor(data));
                named.addAll(section.terminalPagesFor(data.toBuilder().noticeServed(YesOrNo.NO).build()));
            }
        }

        assertThat(pageIds).containsAll(named);
    }

    /** A section with no entry rule enters at its first page, which is only known once pages are added. */
    private static List<String> entryPage(TaskListSection<PCSCase> section, PCSCase data) {
        try {
            return List.of(section.entryPageFor(data));
        } catch (IllegalStateException e) {
            return List.of();
        }
    }
}
