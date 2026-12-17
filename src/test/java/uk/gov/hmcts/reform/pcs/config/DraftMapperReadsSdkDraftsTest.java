package uk.gov.hmcts.reform.pcs.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The task list writes a draft with the primary mapper, and PCS reads the same row with the draft mapper, so the
 * draft mapper has to read everything the primary one writes.
 */
class DraftMapperReadsSdkDraftsTest {

    private final JacksonConfiguration configuration = new JacksonConfiguration();
    private final ObjectMapper primary = configuration.getMapper();
    private final ObjectMapper draft = configuration.draftCaseDataObjectMapper();

    @Test
    void shouldReadYesOrNoAsThePrimaryMapperWritesIt() throws Exception {
        String json = primary.writeValueAsString(PCSCase.builder().noticeServed(YesOrNo.YES)
            .claimDueToRentArrears(YesOrNo.NO).build());

        assertThat(json).contains("\"Yes\"");
        PCSCase read = draft.readValue(json, PCSCase.class);

        assertThat(read.getNoticeServed()).isEqualTo(YesOrNo.YES);
        assertThat(read.getClaimDueToRentArrears()).isEqualTo(YesOrNo.NO);
    }

    @Test
    void shouldStillReadYesOrNoAsTheDraftMapperWritesIt() throws Exception {
        String json = draft.writeValueAsString(PCSCase.builder().noticeServed(YesOrNo.YES).build());

        assertThat(json).contains("\"YES\"");
        assertThat(draft.readValue(json, PCSCase.class).getNoticeServed()).isEqualTo(YesOrNo.YES);
    }

    @Test
    void shouldReadEveryFieldOfACaseAsThePrimaryMapperWritesIt() throws Exception {
        PCSCase original = Instancio.create(PCSCase.class);
        String json = primary.writeValueAsString(original);

        PCSCase readByDraftMapper = draft.readValue(json, PCSCase.class);
        PCSCase readByPrimaryMapper = primary.readValue(json, PCSCase.class);

        assertThat(readByDraftMapper).usingRecursiveComparison()
            .ignoringFields("caseTitleMarkdown", "dashboardData", "draftUploads", "nextStepsMarkdown",
                            "showCrossBorderPage", "decentralised", "claimantName", "claimantContactEmail")
            .isEqualTo(readByPrimaryMapper);
    }
}
