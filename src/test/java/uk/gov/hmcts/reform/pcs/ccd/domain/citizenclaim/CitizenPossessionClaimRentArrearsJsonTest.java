package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CitizenPossessionClaimRentArrearsJsonTest {

    private final ObjectMapper objectMapper = new JacksonConfiguration().draftCaseDataObjectMapper();

    @Test
    void shouldReadTheFrontendShapedRentArrearsOfACreatedStatement() throws Exception {
        CitizenPossessionClaim claim = read("""
            {"citizenPossessionClaim": {
              "rentDetails_CurrentRent": "100000",
              "rentDetails_Frequency": "MONTHLY",
              "rentArrears_Total": "250050",
              "rentArrears_TotalDate": "2026-12-09",
              "rentArrears_ArrearsAtNoticeDate": "200000",
              "rentArrears_ProofType": "TABLE",
              "rentArrears_RecoveryAttemptDetails": "Sent two letters",
              "arrearsJudgmentWanted": "YES",
              "rentStatement": {
                "rentDueDay": 5,
                "rentHistoryTable": [
                  {"id": "a", "value": {"periodStart": "2026-10-05", "dateDue": "2026-10-05",
                    "amountDue": "100000", "datePaid": "2026-10-07", "amountPaid": "40000"}},
                  {"id": "b", "value": {"periodStart": "2026-11-05", "dateDue": "2026-11-05",
                    "amountDue": "100000"}}
                ]
              },
              "confirmedSections": ["arrears-cya"]
            }}
            """);

        RentDetails rent = claim.getRentDetails();
        RentArrearsSection arrears = claim.getRentArrears();
        CitizenClaimRentStatement statement = claim.getRentStatement();
        assertThat(rent.getCurrentRent()).isEqualByComparingTo(new BigDecimal("1000.00"));
        assertThat(rent.getFrequency()).isEqualTo(RentPaymentFrequency.MONTHLY);
        assertThat(arrears.getTotal()).isEqualByComparingTo(new BigDecimal("2500.50"));
        assertThat(arrears.getTotalDate()).isEqualTo(LocalDate.of(2026, 12, 9));
        assertThat(arrears.getArrearsAtNoticeDate()).isEqualByComparingTo(new BigDecimal("2000.00"));
        assertThat(arrears.getProofType()).isEqualTo(RentArrearsProofType.TABLE);
        assertThat(arrears.getRecoveryAttemptDetails()).isEqualTo("Sent two letters");
        assertThat(claim.getArrearsJudgmentWanted()).isEqualTo(VerticalYesNo.YES);
        assertThat(statement.getRentDueDay()).isEqualTo(5);
        assertThat(statement.getRentHistoryTable()).hasSize(2);
        CitizenClaimRentPeriodEntry paid = statement.getRentHistoryTable().getFirst().getValue();
        assertThat(paid.getPeriodStart()).isEqualTo(LocalDate.of(2026, 10, 5));
        assertThat(paid.getAmountPaid()).isEqualByComparingTo(new BigDecimal("400.00"));
        assertThat(statement.getRentHistoryTable().getLast().getValue().getDatePaid()).isNull();
    }

    @Test
    void shouldReadRentPaidAtFixedIntervalsAndAWeeklyDueWeekday() throws Exception {
        CitizenPossessionClaim fixed = read("""
            {"citizenPossessionClaim": {"rentDetails_Frequency": "OTHER", "rentArrears_ProofType": "TABLE",
              "rentStatement": {"rentPaymentPattern": "FIXED_INTERVALS", "rentIntervalCount": 3,
                "rentIntervalUnit": "MONTHS"}}}
            """);
        CitizenPossessionClaim weekly = read("""
            {"citizenPossessionClaim": {"rentDetails_Frequency": "WEEKLY",
              "rentStatement": {"rentDueWeekday": "FRIDAY"}}}
            """);

        assertThat(fixed.getRentStatement().getRentPaymentPattern())
            .isEqualTo(CitizenClaimRentPaymentPattern.FIXED_INTERVALS);
        assertThat(fixed.getRentStatement().getRentIntervalCount()).isEqualTo(3);
        assertThat(fixed.getRentStatement().getRentIntervalUnit()).isEqualTo(CitizenClaimRentIntervalUnit.MONTHS);
        assertThat(weekly.getRentStatement().getRentDueWeekday()).isEqualTo(CitizenClaimWeekday.FRIDAY);
    }

    @Test
    void shouldRoundTripTheUploadedRentStatementDocuments() throws Exception {
        Document statement = Document.builder()
            .url("http://dm-store/documents/1")
            .binaryUrl("http://dm-store/documents/1/binary")
            .filename("statement.pdf")
            .build();
        CitizenPossessionClaim claim = CitizenPossessionClaim.builder()
            .rentArrears(RentArrearsSection.builder()
                             .proofType(RentArrearsProofType.UPLOAD_STATEMENT)
                             .statementDocuments(List.of(ListValue.<Document>builder()
                                                             .id("doc-1").value(statement).build()))
                             .build())
            .build();

        String stored = objectMapper.writeValueAsString(PCSCase.builder().citizenPossessionClaim(claim).build());
        JsonNode json = objectMapper.readTree(stored).at("/citizenPossessionClaim");

        assertThat(json.at("/rentArrears_StatementDocuments/0/value/document_filename").asText())
            .isEqualTo("statement.pdf");
        assertThat(objectMapper.readValue(stored, PCSCase.class).getCitizenPossessionClaim()).isEqualTo(claim);
    }

    @Test
    void shouldRoundTripTheCreatedStatementAndKeepMoneyAsPence() throws Exception {
        CitizenPossessionClaim claim = CitizenPossessionClaim.builder()
            .rentDetails(RentDetails.builder()
                             .currentRent(new BigDecimal("1000.00"))
                             .frequency(RentPaymentFrequency.WEEKLY)
                             .build())
            .rentArrears(RentArrearsSection.builder().proofType(RentArrearsProofType.TABLE).build())
            .rentStatement(CitizenClaimRentStatement.builder()
                               .rentDueWeekday(CitizenClaimWeekday.MONDAY)
                               .rentHistoryTable(List.of(ListValue.<CitizenClaimRentPeriodEntry>builder()
                                   .id("row-1")
                                   .value(CitizenClaimRentPeriodEntry.builder()
                                              .periodStart(LocalDate.of(2026, 11, 2))
                                              .dateDue(LocalDate.of(2026, 11, 2))
                                              .amountDue(new BigDecimal("1000.00"))
                                              .build())
                                   .build()))
                               .build())
            .build();

        String stored = objectMapper.writeValueAsString(PCSCase.builder().citizenPossessionClaim(claim).build());
        JsonNode json = objectMapper.readTree(stored).at("/citizenPossessionClaim");

        assertThat(json.get("rentDetails_CurrentRent").asText()).isEqualTo("100000");
        assertThat(json.at("/rentStatement/rentHistoryTable/0/value/amountDue").asText()).isEqualTo("100000");
        assertThat(json.at("/rentStatement/rentHistoryTable/0/value/periodStart").asText()).isEqualTo("2026-11-02");
        assertThat(objectMapper.readValue(stored, PCSCase.class).getCitizenPossessionClaim()).isEqualTo(claim);
    }

    private CitizenPossessionClaim read(String json) throws Exception {
        return objectMapper.readValue(json, PCSCase.class).getCitizenPossessionClaim();
    }

}
