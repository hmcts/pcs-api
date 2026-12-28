package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import lombok.Getter;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * How the N5's page 6 says the court fee is paid. The names of the card and fee account methods are those of the
 * online claim's {@code PaymentType}.
 */
@Getter
public enum N5PaymentMethod {
    CARD("Debit or credit card", "A debit or credit card payment"),
    PHONE("Phone", "I will pay over the phone, please call me on this number"),
    EMAIL("Email", "please email me details on how to pay, my email address is"),
    CHEQUE("Cheque or postal order", "I attached a cheque or postal order, made payable to 'HMCTS'"),
    IN_PERSON("In person at the court or office counter",
        "In person at the court/office counter - for urgent applications"),
    PBA("Fee account (PBA)", "Fee account details - for use by legal professionals Your account number",
        "Fee account details - for use by legal professionals");

    private final String displayName;
    private final List<String> labels;

    N5PaymentMethod(String displayName, String... labels) {
        this.displayName = displayName;
        this.labels = List.of(labels);
    }

    public static Optional<N5PaymentMethod> fromDisplayName(String displayName) {
        return Arrays.stream(values()).filter(method -> method.displayName.equals(displayName)).findFirst();
    }
}
