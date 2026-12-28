package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What was read from the address for documents and the contact details on page 8 of the N5, and the text they are
 * shown as: one "Label: value" line for each part that was read. The address is the five boxes of the form, made by
 * {@link ScanValueParser#addressBoxes}.
 */
public record DocumentsContactReading(String addressBoxes, String reference, String dxNumber, String email,
                                      String phoneNumber) {

    private static final String ADDRESS = "Address: ";
    private static final String REFERENCE = "Reference number: ";
    private static final String DX = "DX number: ";
    private static final String EMAIL = "Email: ";
    private static final String PHONE = "Phone number: ";

    public String text() {
        List<String> lines = new ArrayList<>();
        add(lines, ADDRESS, hasAddress() ? addressBoxes : null);
        add(lines, REFERENCE, reference);
        add(lines, DX, dxNumber);
        add(lines, EMAIL, email);
        add(lines, PHONE, phoneNumber);
        return String.join("\n", lines);
    }

    public boolean hasAddress() {
        return addressBoxes != null && !addressBoxes.replace("\t", "").isBlank();
    }

    public static Optional<DocumentsContactReading> read(String text) {
        if (StringUtils.isBlank(text)) {
            return Optional.empty();
        }
        return Optional.of(new DocumentsContactReading(line(text, ADDRESS), line(text, REFERENCE), line(text, DX),
                                                       line(text, EMAIL), line(text, PHONE)));
    }

    private static void add(List<String> lines, String label, String value) {
        if (StringUtils.isNotBlank(value)) {
            lines.add(label + (ADDRESS.equals(label) ? value : collapse(value)));
        }
    }

    private static String collapse(String value) {
        return value.replaceAll("\\s+", " ").strip();
    }

    private static String line(String text, String label) {
        return text.lines()
            .filter(line -> line.startsWith(label))
            .map(line -> line.substring(label.length()))
            .map(value -> ADDRESS.equals(label) ? value : StringUtils.trimToNull(value))
            .filter(value -> value != null && !value.isBlank())
            .findFirst()
            .orElse(null);
    }
}
