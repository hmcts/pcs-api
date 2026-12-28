package uk.gov.hmcts.reform.pcs.ccd.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListSection;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.CaseType;
import uk.gov.hmcts.reform.pcs.ccd.common.TaskListSectionDeclaration;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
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
 * not have fails here rather than leaving a section that can never be Done. The SDK checks the pages a section
 * names outright when it generates the definition; these are the ones its rules choose from the answers. Runs from
 * the {@code definitionTest} task.
 */
@Tag("ccd-definition")
class ClaimTaskListPageIdsTest {

    private static final Path EVENT_FIELDS = Path.of(
        "build/definitions", CaseType.getCaseType(), "CaseEventToFields", "resumePossessionClaim.json");

    /** A page no rule names, which a section enters at when its entry rule names a page it does not have. */
    private static final String FALLBACK = "page-no-rule-names";

    /** Sections that enter at their first page, so have no entry rule to check. */
    private static final Set<String> ENTERED_AT_FIRST_PAGE = Set.of("defendants", "check-and-submit");

    /** The section only submitting the claim completes, so no page does. */
    private static final Set<String> COMPLETED_BY_SUBMITTING = Set.of("check-and-submit");

    @Test
    void shouldNameOnlyPagesTheMakeAClaimEventHas() throws IOException {
        assertThat(EVENT_FIELDS).as("run generateCCDConfig first").isRegularFile();
        Set<String> pageIds = new HashSet<>();
        for (JsonNode row : new ObjectMapper().readTree(EVENT_FIELDS.toFile())) {
            pageIds.add(row.get("PageID").asText());
        }

        List<TaskListSectionDeclaration> declarations = List.of(
            ClaimTaskListSections.aboutYou(), ClaimTaskListSections.aboutTheDefendants(),
            ClaimTaskListSections.aboutTheTenancy(), ClaimTaskListSections.aboutTheNotice(),
            ClaimTaskListSections.proofOfRentArrears(data -> true), ClaimTaskListSections.circumstances(),
            ClaimTaskListSections.uploadDocuments(), ClaimTaskListSections.checkYourAnswersAndSubmit());
        FeatureFlags flags = FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.YES).build();

        List<String> named = new ArrayList<>();
        for (TaskListSectionDeclaration declaration : declarations) {
            TaskListSection<PCSCase> section = sectionWithEveryPage(declaration, pageIds);
            for (LegislativeCountry country : LegislativeCountry.values()) {
                for (YesOrNo noticeServed : List.of(YesOrNo.YES, YesOrNo.NO)) {
                    PCSCase data = PCSCase.builder().legislativeCountry(country).featureFlags(flags)
                        .noticeServed(noticeServed).build();
                    if (!ENTERED_AT_FIRST_PAGE.contains(declaration.id())) {
                        String entry = section.entryPageFor(data);
                        assertThat(entry).as("%s entry page for %s", declaration.id(), country)
                            .isNotEqualTo(FALLBACK);
                        named.add(entry);
                    }
                    if (!COMPLETED_BY_SUBMITTING.contains(declaration.id())) {
                        assertThat(section.completedByFor(data))
                            .as("%s completing pages for %s", declaration.id(), country).isNotEmpty();
                    }
                    named.addAll(section.allCompletedByFor(data, Set.of()));
                }
            }
        }

        assertThat(pageIds).containsAll(named);
    }

    private static TaskListSection<PCSCase> sectionWithEveryPage(TaskListSectionDeclaration declaration,
                                                                 Set<String> pageIds) {
        TaskListSection.Builder<PCSCase> builder = TaskListSection.builder(declaration.id(), declaration.title());
        declaration.rules().accept(builder);
        TaskListSection<PCSCase> section = builder.build();
        section.addPage(FALLBACK);
        pageIds.forEach(section::addPage);
        return section;
    }
}
