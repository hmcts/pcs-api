package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeType;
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
        CitizenPossessionClaim claim = read("""
            {"citizenPossessionClaim": {
              "noticeServed": "YES",
              "notice_NoticeType": "OTHER",
              "notice_OtherNoticeTypeDetails": "Section 8 notice",
              "notice_ServiceMethods": ["FIRST_CLASS_POST", "EMAIL"],
              "notice_PostedDate": "2026-10-01",
              "notice_EmailAddress": "tenant@example.com",
              "notice_EmailSentDate": "2026-10-02",
              "notice_PrivateLandlordAbleToUploadDocument": "YES",
              "notice_Documents": [{"id": "doc-1", "value": {
                  "document_url": "http://dm-store/documents/1",
                  "document_binary_url": "http://dm-store/documents/1/binary",
                  "document_filename": "notice.pdf"}}]}}
            """);

        NoticeServedDetails notice = claim.getNoticeServedDetails();
        assertThat(claim.getNoticeServed()).isEqualTo(YesOrNo.YES);
        assertThat(notice.getNoticeType()).isEqualTo(NoticeType.OTHER);
        assertThat(notice.getOtherNoticeTypeDetails()).isEqualTo("Section 8 notice");
        assertThat(notice.getServiceMethods())
            .isEqualTo(Set.of(NoticeServiceMethod.FIRST_CLASS_POST, NoticeServiceMethod.EMAIL));
        assertThat(notice.getPostedDate()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(notice.getEmailAddress()).isEqualTo("tenant@example.com");
        assertThat(notice.getEmailSentDate()).isEqualTo(LocalDate.of(2026, 10, 2));
        assertThat(notice.getPrivateLandlordAbleToUploadDocument()).isEqualTo(VerticalYesNo.YES);
        assertThat(notice.getDocuments().getFirst().getValue().getFilename()).isEqualTo("notice.pdf");
    }

    @Test
    void shouldReadAWalesNoticeTypedInAndANoticeNotServed() throws Exception {
        CitizenPossessionClaim wales = read("""
            {"citizenPossessionClaim": {
              "walesNoticeServed": "YES", "walesTypeOfNoticeServed": "Form RHW20",
              "notice_ServiceMethods": ["PERSONALLY_HANDED"], "notice_PersonName": "A Tenant",
              "notice_HandedOverDate": "2026-09-30",
              "notice_PrivateLandlordAbleToUploadDocument": "NO", "notice_UnableToUploadReason": "Lost the copy"}}
            """);
        CitizenPossessionClaim notServed = read("""
            {"citizenPossessionClaim": {"noticeServed": "NO", "noticeNotServedReason": "Not needed"}}
            """);

        assertThat(wales.getWalesNoticeDetails().getNoticeServed()).isEqualTo(YesOrNo.YES);
        assertThat(wales.getWalesNoticeDetails().getTypeOfNoticeServed()).isEqualTo("Form RHW20");
        assertThat(wales.getNoticeServedDetails().getServiceMethods())
            .containsExactly(NoticeServiceMethod.PERSONALLY_HANDED);
        assertThat(wales.getNoticeServedDetails().getPersonName()).isEqualTo("A Tenant");
        assertThat(wales.getNoticeServedDetails().getHandedOverDate()).isEqualTo(LocalDate.of(2026, 9, 30));
        assertThat(wales.getNoticeServedDetails().getUnableToUploadReason()).isEqualTo("Lost the copy");
        assertThat(notServed.getNoticeServed()).isEqualTo(YesOrNo.NO);
        assertThat(notServed.getNoticeNotServedReason()).isEqualTo("Not needed");
    }

    @Test
    void shouldWriteTheNoticeBackInTheShapeTheFrontendReads() throws Exception {
        CitizenPossessionClaim claim = CitizenPossessionClaim.builder()
            .noticeServed(YesOrNo.YES)
            .noticeServedDetails(NoticeServedDetails.builder()
                                     .noticeType(NoticeType.NOTICE_SEEKING_POSSESSION)
                                     .serviceMethods(Set.of(NoticeServiceMethod.OTHER_ELECTRONIC))
                                     .otherElectronicExplanation("Text message")
                                     .otherElectronicDate(LocalDate.of(2026, 10, 3))
                                     .build())
            .build();

        JsonNode json = objectMapper.valueToTree(PCSCase.builder().citizenPossessionClaim(claim).build())
            .path("citizenPossessionClaim");

        assertThat(json.path("noticeServed").asText()).isEqualTo("YES");
        assertThat(json.path("notice_NoticeType").asText()).isEqualTo("NOTICE_SEEKING_POSSESSION");
        assertThat(json.path("notice_ServiceMethods").get(0).asText()).isEqualTo("OTHER_ELECTRONIC");
        assertThat(json.path("notice_OtherElectronicExplanation").asText()).isEqualTo("Text message");
        assertThat(json.path("notice_OtherElectronicDate").asText()).isEqualTo("2026-10-03");
    }

    private CitizenPossessionClaim read(String json) throws Exception {
        return objectMapper.readValue(json, PCSCase.class).getCitizenPossessionClaim();
    }
}
