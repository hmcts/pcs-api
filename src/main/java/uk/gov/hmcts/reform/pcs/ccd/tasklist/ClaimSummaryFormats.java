package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.tasklist.SummaryField;
import uk.gov.hmcts.ccd.sdk.tasklist.SummaryValues;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.FieldType;
import uk.gov.hmcts.reform.pcs.ccd.annotation.JacksonMoneyGBP;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;

import java.lang.reflect.AnnotatedElement;
import java.math.BigDecimal;
import java.util.Optional;

/**
 * How the claim summary writes money and addresses. Money is written as {@link MoneyFormatter} does, with no
 * thousands separator and no pence when there are none. An address has its first two lines, town and postcode,
 * joined by commas.
 */
@Component
public class ClaimSummaryFormats {

    private final ObjectMapper objectMapper;
    private final AddressFormatter addressFormatter;
    private final MoneyFormatter moneyFormatter;

    public ClaimSummaryFormats(@Qualifier("draftCaseDataObjectMapper") ObjectMapper objectMapper,
                               AddressFormatter addressFormatter,
                               MoneyFormatter moneyFormatter) {
        this.objectMapper = objectMapper;
        this.addressFormatter = addressFormatter;
        this.moneyFormatter = moneyFormatter;
    }

    /**
     * The answer as plain text, or empty to leave it to the SDK.
     */
    public Optional<String> format(SummaryField field, JsonNode value) {
        if (value == null) {
            return Optional.empty();
        }
        if (isMoney(field.member()) && value.isValueNode()) {
            return money(value.asText());
        }
        if (SummaryValues.isAddress(value)) {
            String address = addressFormatter.formatMediumAddress(
                objectMapper.convertValue(value, AddressUK.class), ", ");
            return Optional.ofNullable(address).filter(text -> !text.isBlank());
        }
        return Optional.empty();
    }

    private Optional<String> money(String pence) {
        try {
            return Optional.of(moneyFormatter.formatFee(new BigDecimal(pence).movePointLeft(2)));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static boolean isMoney(AnnotatedElement member) {
        if (member == null) {
            return false;
        }
        CCD ccd = member.getAnnotation(CCD.class);
        return member.isAnnotationPresent(JacksonMoneyGBP.class)
            || ccd != null && ccd.typeOverride() == FieldType.MoneyGBP;
    }
}
