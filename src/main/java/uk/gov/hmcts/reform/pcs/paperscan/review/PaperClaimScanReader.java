package uk.gov.hmcts.reform.pcs.paperscan.review;

import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeType;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.AlternativesReading;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ArrearsScheduleReading;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.DocumentsContactReading;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExpressTermsReading;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.GroundReasonsReading;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.NoticeReading;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.UnderlesseeReading;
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
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Alternatives;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Arrears;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.ArrearsSchedule;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.GroundReason;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Information;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Notice;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Particulars;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Underlessee;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Claimant;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Contact;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Defendant;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Fees;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.PaperOnly;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.StatementOfTruth;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart.Refusal;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanSnapshot;

import java.math.BigDecimal;
import java.time.LocalDate;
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

    /**
     * Everything the N119's particulars of claim say that the review asks in its own answers. It is absent when none
     * of them was read.
     */
    static Particulars particulars(PaperScanSnapshot scan) {
        Particulars read = new Particulars(groundReasons(scan), information(scan, ScanField.ARREARS_RECOVERY),
                                           notice(scan), information(scan, ScanField.DEFENDANT_CIRCUMSTANCES),
                                           information(scan, ScanField.CLAIMANT_CIRCUMSTANCES), underlessee(scan),
                                           alternatives(scan), arrears(scan));
        return Stream.of(read.groundReasons(), read.arrearsRecovery(), read.notice(), read.defendantCircumstances(),
                         read.claimantCircumstances(), read.underlesseeOrMortgagee(), read.alternatives(),
                         read.arrears())
            .allMatch(Objects::isNull) ? null : read;
    }

    /**
     * The particulars the answers saved before they were read lack, filled in from the scan. A part that was saved,
     * even if the caseworker emptied it, is kept.
     */
    static Particulars withMissingParticulars(Particulars saved, PaperScanSnapshot scan) {
        if (saved == null) {
            return particulars(scan);
        }
        return new Particulars(
            saved.groundReasons() == null ? groundReasons(scan) : saved.groundReasons(),
            saved.arrearsRecovery() == null ? information(scan, ScanField.ARREARS_RECOVERY)
                : saved.arrearsRecovery(),
            saved.notice() == null ? notice(scan) : saved.notice(),
            saved.defendantCircumstances() == null ? information(scan, ScanField.DEFENDANT_CIRCUMSTANCES)
                : saved.defendantCircumstances(),
            saved.claimantCircumstances() == null ? information(scan, ScanField.CLAIMANT_CIRCUMSTANCES)
                : saved.claimantCircumstances(),
            saved.underlesseeOrMortgagee() == null ? underlessee(scan) : saved.underlesseeOrMortgagee(),
            saved.alternatives() == null ? alternatives(scan) : saved.alternatives(),
            saved.arrears() == null ? arrears(scan) : saved.arrears());
    }

    /**
     * The numbers of the grounds the N119's reasons for possession name.
     */
    static List<String> namedGrounds(PaperScanSnapshot scan) {
        return text(scan, ScanField.GROUND_REASONS).map(GroundReasonsReading::named).orElse(List.of());
    }

    private static List<GroundReason> groundReasons(PaperScanSnapshot scan) {
        List<GroundReason> reasons = text(scan, ScanField.GROUND_REASONS).map(GroundReasonsReading::split)
            .orElse(List.of()).stream()
            .map(entry -> new GroundReason(entry.ground(), entry.reason()))
            .toList();
        return reasons.isEmpty() ? null : reasons;
    }

    private static Information information(PaperScanSnapshot scan, ScanField field) {
        return text(scan, field).map(StringUtils::strip).filter(StringUtils::isNotBlank)
            .map(details -> new Information(true, details)).orElse(null);
    }

    private static Notice notice(PaperScanSnapshot scan) {
        return text(scan, ScanField.NOTICE).flatMap(NoticeReading::read).map(read -> {
            String date = read.dateServed() == null ? null : read.dateServed().toString();
            if (read.type() == null) {
                return new Notice(true, null, null, null, date);
            }
            return switch (read.type()) {
                case NOTICE_SEEKING_POSSESSION -> new Notice(true, NoticeType.NOTICE_SEEKING_POSSESSION.name(), null,
                                                             null, date);
                case NOTICE_TO_QUIT -> new Notice(true, NoticeType.NOTICE_TO_QUIT.name(), null, null, date);
                case OTHER -> new Notice(true, NoticeType.OTHER.name(), read.otherText(), null, date);
                case BREACH, DEMOTION, PROHIBITED_CONDUCT -> new Notice(
                    true, NoticeType.OTHER.name(), read.type().getDisplayName(), null, date);
            };
        }).orElse(null);
    }

    private static Underlessee underlessee(PaperScanSnapshot scan) {
        return text(scan, ScanField.UNDERLESSEE_OR_MORTGAGEE).flatMap(UnderlesseeReading::read)
            .filter(read -> read.present() != null)
            .map(read -> {
                if (!read.present()) {
                    return new Underlessee(false, null, null, null, null);
                }
                Address address = read.hasAddress()
                    ? Address.from(ScanValueParser.address(read.addressBoxes()).orElse(null)) : null;
                return new Underlessee(true, StringUtils.isNotBlank(read.name()), read.name(),
                                       address != null && !address.isBlank(), address);
            }).orElse(null);
    }

    /**
     * The claim in the alternative to possession, when one is made. A claim that the forms say is not made is not an
     * answer.
     */
    static Alternatives alternatives(PaperScanSnapshot scan) {
        Optional<AlternativesReading> reading = text(scan, ScanField.ALTERNATIVES_TO_POSSESSION)
            .flatMap(AlternativesReading::read);
        boolean demotion = reading.map(AlternativesReading::demotion).filter(Boolean::booleanValue).isPresent();
        boolean suspension = reading.map(AlternativesReading::suspension).filter(Boolean::booleanValue).isPresent();
        if (!demotion && !suspension) {
            return null;
        }
        Optional<ExpressTermsReading> terms = text(scan, ScanField.EXPRESS_TERMS).flatMap(ExpressTermsReading::read);
        String reason = text(scan, ScanField.ALTERNATIVES_REASON).map(StringUtils::strip).orElse(null);
        return new Alternatives(
            demotion, suspension, reading.map(AlternativesReading::demotionAct).orElse(null),
            reading.map(AlternativesReading::suspensionAct).orElse(null),
            demotion ? terms.map(ExpressTermsReading::served).orElse(null) : null,
            demotion ? terms.map(ExpressTermsReading::details).orElse(null) : null,
            demotion ? reason : null, suspension ? reason : null);
    }

    /**
     * The type of claimant that question 12 of the N119 gives, for a demotion or suspension claim.
     */
    static Optional<String> claimantTypeFromAlternatives(PaperScanSnapshot scan) {
        return alternatives(scan) == null ? Optional.empty()
            : text(scan, ScanField.ALTERNATIVES_TO_POSSESSION).flatMap(AlternativesReading::read)
                .map(AlternativesReading::claimantKind).map(AlternativesReading.ClaimantKind::getClaimantType);
    }

    private static Arrears arrears(PaperScanSnapshot scan) {
        return text(scan, ScanField.ARREARS_SCHEDULE).flatMap(ArrearsScheduleReading::read).map(schedule -> {
            Optional<LocalDate> served = text(scan, ScanField.NOTICE).flatMap(NoticeReading::read)
                .map(NoticeReading::dateServed);
            return new Arrears(
                schedule.lastDate().map(LocalDate::toString).orElse(null),
                served.flatMap(schedule::balanceOn).map(BigDecimal::toPlainString).orElse(null),
                new ArrearsSchedule(schedule.rows().size(), schedule.firstDate().map(LocalDate::toString).orElse(null),
                                    schedule.lastDate().map(LocalDate::toString).orElse(null),
                                    schedule.totalDue().toPlainString(), schedule.totalPaid().toPlainString(),
                                    schedule.closingBalance().map(BigDecimal::toPlainString).orElse(null),
                                    scheduleScanPage(scan)));
        }).orElse(null);
    }

    private static Integer scheduleScanPage(PaperScanSnapshot scan) {
        return scan.fields().stream().filter(read -> read.field() == ScanField.ARREARS_SCHEDULE)
            .map(ExtractedField::pageNumber).filter(Objects::nonNull).findFirst().orElse(null);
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
