package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.CitizenClaimRentProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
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
        String json = """
            {"citizenPossessionClaim": {
              "rentArrears": {
                "rentAmount": "100000",
                "rentFrequency": "MONTHLY",
                "rentDueDay": 5,
                "currentArrears": "250050",
                "currentArrearsDate": "2026-12-09",
                "proofType": "TABLE",
                "rentHistoryTable": [
                  {"id": "a", "value": {"periodStart": "2026-10-05", "dateDue": "2026-10-05",
                    "amountDue": "100000", "datePaid": "2026-10-07", "amountPaid": "40000"}},
                  {"id": "b", "value": {"periodStart": "2026-11-05", "dateDue": "2026-11-05",
                    "amountDue": "100000"}}
                ],
                "moneyJudgmentWanted": "YES",
                "recoverySteps": "Sent two letters"
              },
              "confirmedSections": ["arrears-cya"]
            }}
            """;

        CitizenClaimRentArrears rentArrears = read(json);

        assertThat(rentArrears.getRentAmount()).isEqualByComparingTo(new BigDecimal("1000.00"));
        assertThat(rentArrears.getRentFrequency()).isEqualTo(RentPaymentFrequency.MONTHLY);
        assertThat(rentArrears.getRentDueDay()).isEqualTo(5);
        assertThat(rentArrears.getCurrentArrears()).isEqualByComparingTo(new BigDecimal("2500.50"));
        assertThat(rentArrears.getCurrentArrearsDate()).isEqualTo(LocalDate.of(2026, 12, 9));
        assertThat(rentArrears.getProofType()).isEqualTo(CitizenClaimRentProofType.TABLE);
        assertThat(rentArrears.getRentHistoryTable()).hasSize(2);
        CitizenClaimRentPeriodEntry paid = rentArrears.getRentHistoryTable().getFirst().getValue();
        assertThat(paid.getPeriodStart()).isEqualTo(LocalDate.of(2026, 10, 5));
        assertThat(paid.getAmountPaid()).isEqualByComparingTo(new BigDecimal("400.00"));
        assertThat(rentArrears.getRentHistoryTable().getLast().getValue().getDatePaid()).isNull();
        assertThat(rentArrears.getMoneyJudgmentWanted()).isEqualTo(VerticalYesNo.YES);
        assertThat(rentArrears.getRecoverySteps()).isEqualTo("Sent two letters");
    }

    @Test
    void shouldReadRentPaidAtFixedIntervalsAndAWeeklyDueWeekday() throws Exception {
        CitizenClaimRentArrears fixed = read("""
            {"citizenPossessionClaim": {"rentArrears": {
              "rentFrequency": "OTHER", "rentPaymentPattern": "FIXED_INTERVALS",
              "rentIntervalCount": 3, "rentIntervalUnit": "MONTHS", "proofType": "TABLE"}}}
            """);
        CitizenClaimRentArrears weekly = read("""
            {"citizenPossessionClaim": {"rentArrears": {"rentFrequency": "WEEKLY", "rentDueWeekday": "FRIDAY"}}}
            """);
        CitizenClaimRentArrears informal = read("""
            {"citizenPossessionClaim": {"rentArrears": {
              "rentFrequency": "OTHER", "rentPaymentPattern": "INFORMAL", "proofType": "UPLOAD_STATEMENT"}}}
            """);

        assertThat(fixed.getRentPaymentPattern()).isEqualTo(CitizenClaimRentPaymentPattern.FIXED_INTERVALS);
        assertThat(fixed.getRentIntervalCount()).isEqualTo(3);
        assertThat(fixed.getRentIntervalUnit()).isEqualTo(CitizenClaimRentIntervalUnit.MONTHS);
        assertThat(weekly.getRentDueWeekday()).isEqualTo(CitizenClaimWeekday.FRIDAY);
        assertThat(informal.getRentPaymentPattern()).isEqualTo(CitizenClaimRentPaymentPattern.INFORMAL);
        assertThat(informal.getProofType()).isEqualTo(CitizenClaimRentProofType.UPLOAD_STATEMENT);
    }

    @Test
    void shouldStillReadADraftSavedBeforeHowTheyPayWasAsked() throws Exception {
        CitizenClaimRentArrears rentArrears = read("""
            {"citizenPossessionClaim": {"rentArrears": {
              "rentFrequency": "FORTNIGHTLY", "otherFrequencyDetails": "Every 3 weeks"}}}
            """);

        assertThat(rentArrears.getRentFrequency()).isEqualTo(RentPaymentFrequency.FORTNIGHTLY);
        assertThat(rentArrears.getOtherFrequencyDetails()).isEqualTo("Every 3 weeks");
    }

    @Test
    void shouldRoundTripTheUploadedRentStatementDocuments() throws Exception {
        Document statement = Document.builder()
            .url("http://dm-store/documents/1")
            .binaryUrl("http://dm-store/documents/1/binary")
            .filename("statement.pdf")
            .build();
        CitizenPossessionClaim claim = CitizenPossessionClaim.builder()
            .rentArrears(CitizenClaimRentArrears.builder()
                             .proofType(CitizenClaimRentProofType.UPLOAD_STATEMENT)
                             .rentStatementDocuments(List.of(ListValue.<Document>builder()
                                                                 .id("doc-1").value(statement).build()))
                             .build())
            .build();

        String stored = objectMapper.writeValueAsString(PCSCase.builder().citizenPossessionClaim(claim).build());
        JsonNode json = objectMapper.readTree(stored).at("/citizenPossessionClaim/rentArrears");

        assertThat(json.at("/rentStatementDocuments/0/value/document_filename").asText())
            .isEqualTo("statement.pdf");
        assertThat(objectMapper.readValue(stored, PCSCase.class).getCitizenPossessionClaim()).isEqualTo(claim);
    }

    @Test
    void shouldRoundTripTheCreatedStatementAndKeepMoneyAsPence() throws Exception {
        CitizenPossessionClaim claim = CitizenPossessionClaim.builder()
            .rentArrears(CitizenClaimRentArrears.builder()
                             .rentAmount(new BigDecimal("1000.00"))
                             .rentFrequency(RentPaymentFrequency.WEEKLY)
                             .rentDueWeekday(CitizenClaimWeekday.MONDAY)
                             .proofType(CitizenClaimRentProofType.TABLE)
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
        JsonNode json = objectMapper.readTree(stored).at("/citizenPossessionClaim/rentArrears");

        assertThat(json.get("rentAmount").asText()).isEqualTo("100000");
        assertThat(json.at("/rentHistoryTable/0/value/amountDue").asText()).isEqualTo("100000");
        assertThat(json.at("/rentHistoryTable/0/value/periodStart").asText()).isEqualTo("2026-11-02");
        assertThat(objectMapper.readValue(stored, PCSCase.class).getCitizenPossessionClaim()).isEqualTo(claim);
    }

    private CitizenClaimRentArrears read(String json) throws Exception {
        return objectMapper.readValue(json, PCSCase.class).getCitizenPossessionClaim().getRentArrears();
    }

}
