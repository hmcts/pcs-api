package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import java.util.Set;

/**
 * Text the forms print beside or inside their boxes. Document Intelligence sometimes returns it as the value of a
 * box that is empty, so a value that is only printed text is never taken as an answer.
 */
final class PrintedText {

    private static final Set<String> LABELS = Set.of(
        "pba", "hwf", "h wf", "day", "month", "year", "date", "full name", "first name", "last name",
        "first line of address", "second line of address", "building and street", "town or city", "county",
        "county optional", "postcode", "reference number", "dx number", "email", "phone number",
        "your reference if applicable", "your account number", "if applicable", "signature", "other",
        "please specify", "yes", "no");

    private PrintedText() {
    }

    static boolean isPrinted(String value) {
        return value != null && LABELS.contains(ScanFieldMapper.normalise(value));
    }
}
