package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import uk.gov.hmcts.ccd.sdk.doctoolkit.PdfResult;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReferenceFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.BulkPrintLetterAssembler.LetterPart;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.PrintReadyBlankForms.BlankForm;
import uk.gov.hmcts.reform.pcs.ccd.service.coverletter.CoveringLetterProvider;
import uk.gov.hmcts.reform.pcs.ccd.service.coversheet.CoversheetProvider;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BulkPrintServiceTest {

    private static final UUID LETTER_ID = UUID.randomUUID();
    private static final byte[] COVERSHEET = "coversheet".getBytes();
    private static final Path LETTER_FILE = Path.of("/tmp/letter.pdf");

    @Mock
    private CoversheetProvider coversheetProvider;
    @Mock
    private CoveringLetterProvider coveringLetterProvider;
    @Mock
    private BulkPrintLetterAssembler letterAssembler;
    @Mock
    private SendLetterUploader sendLetterUploader;
    @Mock
    private CaseReferenceFormatter caseReferenceFormatter;
    @Mock
    private FeatureToggleService featureToggleService;

    private BulkPrintService underTest;
    private final AtomicBoolean letterDeleted = new AtomicBoolean();
    private final PcsCaseEntity pcsCase = PcsCaseEntity.builder().caseReference(1234567890123456L).build();
    private final PartyEntity recipient = PartyEntity.builder().id(UUID.randomUUID()).build();

    @BeforeEach
    void setUp() {
        underTest = new BulkPrintService(coversheetProvider, coveringLetterProvider, letterAssembler,
            sendLetterUploader, caseReferenceFormatter, featureToggleService);
        when(caseReferenceFormatter.formatCaseReferenceWithDashes(any())).thenReturn("1234-5678-9012-3456");
        when(coversheetProvider.render(any(), any(), any())).thenReturn(COVERSHEET);
        when(letterAssembler.assemble(any(), eq(COVERSHEET), any())).thenAnswer(call ->
            new PdfResult(LETTER_FILE, "letter.pdf", 2, List.of(), () -> letterDeleted.set(true)));
        when(sendLetterUploader.send(anyString(), eq(LETTER_FILE), any())).thenReturn(LETTER_ID);
    }

    @Test
    @DisplayName("Builds the coversheet and stored documents into one letter, posts it and deletes it")
    void shouldBuildOneLetterPostItAndDeleteIt() {
        DocumentEntity claimForm = stored("claim-form.docx");

        UUID letterId = underTest.sendPack(
            pcsCase, recipient, LetterType.CLAIMANT_CLAIM_PACK, "Jane Doe", address(), List.of(claimForm));

        assertThat(letterId).isEqualTo(LETTER_ID);
        verify(coversheetProvider).render("Jane Doe", address(), "1234-5678-9012-3456");
        verify(letterAssembler).assemble("CPC-01-IN0 1234-5678-9012-3456", COVERSHEET,
            List.of(new LetterPart.Stored(claimForm.getDocumentId(), "claim-form.docx")));
        verify(sendLetterUploader).send("CPC-01-IN0", LETTER_FILE, Map.of(
            "caseReference", "1234-5678-9012-3456",
            "recipients", List.of("Jane Doe", "1 High Street", "London", "W1 1AA")));
        assertThat(letterDeleted).isTrue();
    }

    @Test
    @DisplayName("Deletes the letter when Send Letter is unavailable")
    void shouldDeleteTheLetterWhenSendingFails() {
        when(sendLetterUploader.send(anyString(), any(), any()))
            .thenThrow(new SendLetterUnavailableException("down"));
        List<DocumentEntity> documents = List.of(stored("claim-form.pdf"));

        assertThatThrownBy(() -> underTest.sendPack(
            pcsCase, recipient, LetterType.CLAIMANT_CLAIM_PACK, "Jane Doe", address(), documents))
            .isInstanceOf(SendLetterUnavailableException.class);
        assertThat(letterDeleted).isTrue();
    }

    @Test
    @DisplayName("Puts the access code letter and claim form before the blank defence and counterclaim forms")
    void shouldAddTheBlankFormsToTheDefendantClaimPack() {
        DocumentEntity accessCode = stored("access-code.pdf");
        DocumentEntity claimForm = stored("claim-form.pdf");

        underTest.sendPack(pcsCase, recipient, LetterType.DEFENDANT_CLAIM_PACK, "John Doe", address(),
            List.of(accessCode, claimForm));

        verify(letterAssembler).assemble("CPD-01-IN1 1234-5678-9012-3456", COVERSHEET, List.of(
            new LetterPart.Stored(accessCode.getDocumentId(), "access-code.pdf"),
            new LetterPart.Stored(claimForm.getDocumentId(), "claim-form.pdf"),
            new LetterPart.Blank(BlankForm.DEFENCE),
            new LetterPart.Blank(BlankForm.COUNTERCLAIM)));
        verify(sendLetterUploader).send(eq("CPD-01-IN1"), eq(LETTER_FILE), any());
    }

    @Test
    @DisplayName("Puts each English blank form before its Welsh twin, after every pack document, in the Welsh pack")
    void shouldAssembleWelshDefendantClaimPackInOrder() {
        DocumentEntity englishPin = stored("access-code.pdf");
        DocumentEntity welshPin = stored(null);
        DocumentEntity claimForm = stored("claim-form.pdf");
        DocumentEntity evidence = stored("evidence.jpg");

        underTest.sendPack(pcsCase, recipient, LetterType.DEFENDANT_CLAIM_PACK_WELSH, "John Doe", address(),
            List.of(englishPin, welshPin, claimForm, evidence));

        verify(letterAssembler).assemble("CPD-01-IN4 1234-5678-9012-3456", COVERSHEET, List.of(
            new LetterPart.Stored(englishPin.getDocumentId(), "access-code.pdf"),
            new LetterPart.Stored(welshPin.getDocumentId(), null),
            new LetterPart.Stored(claimForm.getDocumentId(), "claim-form.pdf"),
            new LetterPart.Stored(evidence.getDocumentId(), "evidence.jpg"),
            new LetterPart.Blank(BlankForm.DEFENCE),
            new LetterPart.Blank(BlankForm.DEFENCE_WELSH),
            new LetterPart.Blank(BlankForm.COUNTERCLAIM),
            new LetterPart.Blank(BlankForm.COUNTERCLAIM_WELSH)));
        verify(sendLetterUploader).send(eq("CPD-01-IN4"), eq(LETTER_FILE), any());
    }

    @ParameterizedTest(name = "{0} sends letter type {1}")
    @CsvSource({
        "CLAIMANT_CLAIM_PACK, CPC-01-IN0",
        "DEFENCE_PACK, DEF-01-IN0",
        "DEFENCE_PACK_LEGAL_REP, DEF-01-IN1",
        "GEN_APP_PACK, GEN-00-IN0"
    })
    @DisplayName("Sends the letter type code, with no blank forms, for packs other than the defendant claim packs")
    void shouldSendTheLetterTypeCode(LetterType letterType, String expectedLetterType) {
        byte[] coveringLetter = "covering-letter".getBytes();
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(true);
        when(coveringLetterProvider.render(any(), any(), any(), any(), any())).thenReturn(coveringLetter);
        DocumentEntity document = stored("document.pdf");

        underTest.sendPack(pcsCase, recipient, letterType, "Jane Doe", address(), List.of(document));

        LetterPart storedPart = new LetterPart.Stored(document.getDocumentId(), "document.pdf");
        List<LetterPart> expected = letterType.includesCoveringLetter()
            ? List.of(new LetterPart.Generated("covering-letter.pdf", coveringLetter), storedPart)
            : List.of(storedPart);
        verify(letterAssembler).assemble(expectedLetterType + " 1234-5678-9012-3456", COVERSHEET, expected);
        verify(sendLetterUploader).send(eq(expectedLetterType), eq(LETTER_FILE), any());
    }

    @Test
    @DisplayName("Posts a defence pack without the covering letter when release 1.4 is off")
    void shouldOmitCoveringLetterWhenRelease14IsOff() {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(false);
        DocumentEntity document = stored("defence.pdf");

        underTest.sendPack(pcsCase, recipient, LetterType.DEFENCE_PACK, "Jane Doe", address(), List.of(document));

        verify(letterAssembler).assemble("DEF-01-IN0 1234-5678-9012-3456", COVERSHEET,
            List.of(new LetterPart.Stored(document.getDocumentId(), "defence.pdf")));
        verifyNoInteractions(coveringLetterProvider);
    }

    @Test
    @DisplayName("Throws and sends nothing when the postal address is missing")
    void shouldThrowAndSendNothingWhenPostalAddressMissing() {
        AddressUK blank = AddressUK.builder().addressLine1(" ").build();

        assertThatThrownBy(() -> underTest.sendPack(
            pcsCase, recipient, LetterType.DEFENDANT_CLAIM_PACK, "Jane Doe", blank, List.of()))
            .isInstanceOf(MissingPostalAddressException.class);

        verifyNoInteractions(coversheetProvider, coveringLetterProvider, letterAssembler, sendLetterUploader);
    }

    private static DocumentEntity stored(String fileName) {
        return DocumentEntity.builder().id(UUID.randomUUID()).documentId(UUID.randomUUID()).fileName(fileName)
            .build();
    }

    private static AddressUK address() {
        return AddressUK.builder().addressLine1("1 High Street").postTown("London").postCode("W1 1AA").build();
    }
}
