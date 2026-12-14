package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;

import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CitizenPossessionClaimNoticeJsonTest {

    private final ObjectMapper objectMapper = new JacksonConfiguration().draftCaseDataObjectMapper();

    @Test
    void shouldReadTheFrontendShapedNoticeServedInTwoWays() throws Exception {
        CitizenClaimNotice notice = read("""
            {"citizenPossessionClaim": {"notice": {
              "noticeServed": "YES",
              "noticeType": "OTHER",
              "noticeTypeOther": "Section 8 notice",
              "noticeMethods": ["FIRST_CLASS_POST", "EMAIL"],
              "postedDate": "2026-10-01",
              "emailedTo": "tenant@example.com",
              "emailedDate": "2026-10-02",
              "noticeAvailable": "YES",
              "noticeDocuments": [{"id": "doc-1", "value": {
                "document_url": "http://dm-store/documents/1",
                "document_binary_url": "http://dm-store/documents/1/binary",
                "document_filename": "notice.pdf"}}]
            }}}
            """);

        assertThat(notice.getNoticeServed()).isEqualTo(VerticalYesNo.YES);
        assertThat(notice.getNoticeType()).isEqualTo(CitizenClaimNoticeType.OTHER);
        assertThat(notice.getNoticeTypeOther()).isEqualTo("Section 8 notice");
        assertThat(notice.getNoticeMethods())
            .isEqualTo(Set.of(CitizenClaimNoticeMethod.FIRST_CLASS_POST, CitizenClaimNoticeMethod.EMAIL));
        assertThat(notice.getPostedDate()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(notice.getEmailedTo()).isEqualTo("tenant@example.com");
        assertThat(notice.getEmailedDate()).isEqualTo(LocalDate.of(2026, 10, 2));
        assertThat(notice.getNoticeAvailable()).isEqualTo(VerticalYesNo.YES);
        assertThat(notice.getNoticeDocuments().getFirst().getValue().getFilename()).isEqualTo("notice.pdf");
    }

    @Test
    void shouldReadAWalesNoticeTypedInAndANoticeNotServed() throws Exception {
        CitizenClaimNotice wales = read("""
            {"citizenPossessionClaim": {"notice": {
              "noticeServed": "YES", "walesNoticeType": "Form RHW20",
              "noticeMethods": ["PERSONALLY_HANDED"], "handedToName": "A Tenant", "handedDate": "2026-09-30",
              "noticeAvailable": "NO", "noticeUnavailableReason": "Lost the copy"}}}
            """);
        CitizenClaimNotice notServed = read("""
            {"citizenPossessionClaim": {"notice": {"noticeServed": "NO", "noNoticeReason": "Not needed"}}}
            """);

        assertThat(wales.getWalesNoticeType()).isEqualTo("Form RHW20");
        assertThat(wales.getNoticeType()).isNull();
        assertThat(wales.getNoticeMethods()).containsExactly(CitizenClaimNoticeMethod.PERSONALLY_HANDED);
        assertThat(wales.getHandedToName()).isEqualTo("A Tenant");
        assertThat(wales.getHandedDate()).isEqualTo(LocalDate.of(2026, 9, 30));
        assertThat(wales.getNoticeUnavailableReason()).isEqualTo("Lost the copy");
        assertThat(notServed.getNoticeServed()).isEqualTo(VerticalYesNo.NO);
        assertThat(notServed.getNoNoticeReason()).isEqualTo("Not needed");
    }

    @Test
    void shouldWriteTheNoticeBackInTheShapeTheFrontendReads() throws Exception {
        CitizenPossessionClaim claim = CitizenPossessionClaim.builder()
            .notice(CitizenClaimNotice.builder()
                        .noticeServed(VerticalYesNo.YES)
                        .noticeType(CitizenClaimNoticeType.NOTICE_SEEKING_POSSESSION)
                        .noticeMethods(Set.of(CitizenClaimNoticeMethod.OTHER_ELECTRONIC))
                        .otherElectronicDetails("Text message")
                        .otherElectronicDate(LocalDate.of(2026, 10, 3))
                        .build())
            .build();

        JsonNode notice = objectMapper.valueToTree(PCSCase.builder().citizenPossessionClaim(claim).build())
            .path("citizenPossessionClaim").path("notice");

        assertThat(notice.path("noticeServed").asText()).isEqualTo("YES");
        assertThat(notice.path("noticeType").asText()).isEqualTo("NOTICE_SEEKING_POSSESSION");
        assertThat(notice.path("noticeMethods").get(0).asText()).isEqualTo("OTHER_ELECTRONIC");
        assertThat(notice.path("otherElectronicDetails").asText()).isEqualTo("Text message");
        assertThat(notice.path("otherElectronicDate").asText()).isEqualTo("2026-10-03");
    }

    private CitizenClaimNotice read(String json) throws Exception {
        return objectMapper.readValue(json, PCSCase.class).getCitizenPossessionClaim().getNotice();
    }
}
