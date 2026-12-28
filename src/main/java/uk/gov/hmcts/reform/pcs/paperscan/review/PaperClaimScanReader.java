package uk.gov.hmcts.reform.pcs.paperscan.review;

import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.DocumentsContactReading;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FeeAccountReading;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.N5FeeReason;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.N5Ground;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.N5PaymentMethod;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.N5Signer;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanFieldMapper;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanValueParser;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanValueParser.PersonName;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.StatementOfTruthReading;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Address;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Claimant;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Contact;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Defendant;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Fees;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.PaperOnly;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.StatementOfTruth;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart.Refusal;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanSnapshot;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The answers that what was read from the N5 and N119 pre-fills beyond the ones the case data carries: the claimants
 * and where each lives, where the defendants live, the details for documents, the court fee and the statement of
 * truth, and the answers that only the paper forms ask.
 */
final class PaperClaimScanReader {

    static final String LITIGATION_FRIEND_POSITION = "Litigation friend";
    static final String REFUSAL_CODE = "CANNOT_CREATE_FROM_PAPER";
    static final String REFUSAL_MESSAGE = "This claim cannot be created from paper yet. Process it as you do now.";

    private static final Set<N5Ground> CLAIMS_NOT_IN_THE_SERVICE = EnumSet.of(
        N5Ground.MORTGAGE_ARREARS, N5Ground.OTHER_BREACH_OF_MORTGAGE, N5Ground.TRESPASS,
        N5Ground.FORFEITURE_OF_LEASE);

    private PaperClaimScanReader() {
    }

    static Fees fees(PaperScanSnapshot scan) {
        Optional<N5FeeReason.Reading> reason = text(scan, ScanField.FEE_NOT_INCLUDED).flatMap(N5FeeReason::read);
        Optional<N5PaymentMethod> method = text(scan, ScanField.FEE_PAYMENT_METHOD)
            .flatMap(N5PaymentMethod::fromDisplayName);
        Optional<FeeAccountReading> account = text(scan, ScanField.FEE_ACCOUNT).flatMap(FeeAccountReading::read);
        if (reason.isEmpty() && method.isEmpty() && account.isEmpty()) {
            return null;
        }
        return new Fees(
            reason.map(read -> read.reason().name()).orElse(null),
            reason.filter(read -> read.reason() == N5FeeReason.HWF_ONLINE).map(N5FeeReason.Reading::detail)
                .orElse(null),
            reason.filter(read -> read.reason() == N5FeeReason.OTHER).map(N5FeeReason.Reading::detail).orElse(null),
            method.map(Enum::name).orElse(null),
            account.map(FeeAccountReading::accountNumber).orElse(null),
            account.map(FeeAccountReading::reference).orElse(null));
    }

    static StatementOfTruth statementOfTruth(PaperScanSnapshot scan) {
        return text(scan, ScanField.STATEMENT_OF_TRUTH).flatMap(StatementOfTruthReading::read)
            .map(read -> new StatementOfTruth(
                read.signer() == null ? null : read.signer().getCompletedBy().name(),
                read.statement() == null ? null : read.statement().name(),
                read.fullName(),
                read.position() == null && read.signer() == N5Signer.LITIGATION_FRIEND
                    ? LITIGATION_FRIEND_POSITION : read.position(),
                read.firmName(),
                read.dateSigned() == null ? null : read.dateSigned().toString()))
            .orElse(null);
    }

    /**
     * Why the claim cannot be made from paper, when the N5 ticks a claim that the online claim does not take.
     */
    static Optional<Refusal> refusal(PaperScanSnapshot scan) {
        List<String> reasons = text(scan, ScanField.POSSESSION_GROUNDS)
            .map(text -> Arrays.stream(text.split(ScanFieldMapper.GROUND_SEPARATOR))
                .map(N5Ground::fromDisplayName)
                .flatMap(Optional::stream)
                .filter(CLAIMS_NOT_IN_THE_SERVICE::contains)
                .map(ground -> "%s is ticked in section 3.1 of the N5.".formatted(ground.getDisplayName()))
                .toList())
            .orElse(List.of());
        return reasons.isEmpty() ? Optional.empty() : Optional.of(new Refusal(REFUSAL_CODE, REFUSAL_MESSAGE, reasons));
    }

    /**
     * The claimants as the N5 names them, each with the address written for them. A name in the first name box
     * alone, that reads as an organisation's, is an organisation: the N5 has no organisation box.
     */
    static List<Claimant> claimants(PaperScanSnapshot scan) {
        Map<Integer, AddressUK> addresses = addresses(scan, ScanField.CLAIMANT_ADDRESS);
        List<PersonName> names = text(scan, ScanField.CLAIMANT_NAME)
            .map(ScanValueParser::partyNames).orElse(List.of());
        List<Claimant> claimants = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            claimants.add(claimant(names.get(i)).withAddress(Address.from(addresses.get(i + 1))));
        }
        return claimants;
    }

    static Claimant claimant(PersonName name) {
        String first = StringUtils.trimToNull(name.firstName());
        String last = StringUtils.trimToNull(name.lastName());
        if (first == null && ScanValueParser.looksLikeOrganisation(last)) {
            return new Claimant(Claimant.ORGANISATION, null, null, last);
        }
        if (last == null && ScanValueParser.looksLikeOrganisation(first)) {
            return new Claimant(Claimant.ORGANISATION, null, null, first);
        }
        return new Claimant(Claimant.PERSON, first, last, null);
    }

    /**
     * Each defendant with where they live as the N5 gives it: the same as the property only when the address read
     * is the property's, and the address written otherwise. A defendant with no address read is left to be asked.
     */
    static List<Defendant> defendants(PaperScanSnapshot scan, List<Defendant> defendants, Address property) {
        Map<Integer, AddressUK> addresses = addresses(scan, ScanField.DEFENDANT_ADDRESS);
        List<Defendant> read = new ArrayList<>();
        for (int i = 0; i < defendants.size(); i++) {
            Defendant defendant = defendants.get(i);
            AddressUK address = addresses.get(i + 1);
            if (address == null) {
                read.add(defendant);
                continue;
            }
            boolean sameAsProperty = property != null
                && ScanValueParser.sameAddress(address, property.toAddressUK());
            read.add(new Defendant(defendant.nameKnown(), defendant.firstName(), defendant.lastName(), true,
                                   sameAsProperty, sameAsProperty ? null : Address.from(address)));
        }
        return read;
    }

    static Contact contact(PaperScanSnapshot scan) {
        return text(scan, ScanField.DOCUMENTS_CONTACT).flatMap(DocumentsContactReading::read)
            .map(read -> new Contact(read.hasAddress()
                                         ? Address.from(ScanValueParser.address(read.addressBoxes()).orElse(null))
                                         : null, read.email(), read.phoneNumber()))
            .filter(contact -> contact.address() != null || contact.email() != null
                || contact.phoneNumber() != null)
            .orElse(null);
    }

    static PaperOnly paperOnly(PaperScanSnapshot scan) {
        Optional<DocumentsContactReading> documents = text(scan, ScanField.DOCUMENTS_CONTACT)
            .flatMap(DocumentsContactReading::read);
        PaperOnly read = new PaperOnly(
            text(scan, ScanField.RESIDENTIAL_PROPERTY).map(text -> text.startsWith("Includes")).orElse(null),
            text(scan, ScanField.HUMAN_RIGHTS_ACT).map("Yes"::equals).orElse(null),
            text(scan, ScanField.PERSONS_IN_POSSESSION).orElse(null),
            amount(scan, ScanField.LEGAL_COSTS),
            amount(scan, ScanField.TOTAL_AMOUNT),
            documents.map(DocumentsContactReading::reference).orElse(null),
            documents.map(DocumentsContactReading::dxNumber).orElse(null));
        return Stream.of(read.includesResidentialProperty(), read.humanRightsAct(), read.personsInPossession(),
                         read.legalRepresentativeCosts(), read.totalAmount(), read.reference(), read.dxNumber())
            .allMatch(Objects::isNull) ? null : read;
    }

    private static String amount(PaperScanSnapshot scan, ScanField field) {
        return text(scan, field).flatMap(ScanValueParser::money).map(BigDecimal::toPlainString).orElse(null);
    }

    private static Map<Integer, AddressUK> addresses(PaperScanSnapshot scan, ScanField field) {
        return text(scan, field).map(ScanValueParser::partyAddresses).orElse(Map.of());
    }

    private static Optional<String> text(PaperScanSnapshot scan, ScanField field) {
        return scan.fields().stream()
            .filter(read -> read.field() == field && read.outcome().hasUsableValue())
            .map(ExtractedField::text)
            .findFirst();
    }
}
