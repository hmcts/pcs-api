package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.doctoolkit.DocToolkitException;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.service.coverletter.CoveringLetterProvider;
import uk.gov.hmcts.reform.pcs.ccd.service.coversheet.CoversheetProvider;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReferenceFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentIdExtractor;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;
import uk.gov.hmcts.reform.sendletter.api.SendLetterApi;
import uk.gov.hmcts.reform.sendletter.api.SendLetterResponse;
import uk.gov.hmcts.reform.sendletter.api.model.v3.LetterV3;

import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.InstanceOfAssertFactories.list;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BulkPrintServiceTest {

    private static final UUID LETTER_ID = UUID.randomUUID();

    @Mock
    private CoversheetProvider coversheetProvider;
    @Mock
    private CoveringLetterProvider coveringLetterProvider;
    @Mock
    private LetterDocumentFetcher letterDocumentFetcher;
    @Mock
    private BulkPrintLetterAssembler letterAssembler;
    @Mock
    private SendLetterApi sendLetterApi;
    @Mock
    private AuthTokenGenerator authTokenGenerator;
    @Mock
    private CaseReferenceFormatter caseReferenceFormatter;
    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private BlankClaimPackFormsProvider blankClaimPackFormsProvider;
    @Spy
    private DocumentIdExtractor documentIdExtractor = new DocumentIdExtractor();
    @Mock
    private PdfMerger pdfMerger;

    @InjectMocks
    private BulkPrintService underTest;

    @BeforeEach
    void bulkPrint2On() {
        // The print-ready letter is built only with bulk print 2 on; the tests that turn it off say so.
        lenient().when(featureToggleService.isEnabled(FeatureFlag.BULK_PRINT_2)).thenReturn(true);
    }

    @Captor
    private ArgumentCaptor<LetterV3> letterCaptor;
    @Captor
    private ArgumentCaptor<List<byte[]>> pdfsCaptor;
    @Captor
    private ArgumentCaptor<List<BulkPrintLetterAssembler.LetterDocument>> documentsCaptor;

    private final PcsCaseEntity pcsCase = PcsCaseEntity.builder().caseReference(1234567890123456L).build();
    private final PartyEntity recipient = PartyEntity.builder().id(UUID.randomUUID()).build();

    @Test
    @DisplayName("Assembles the coversheet and documents into one letter and returns the letter id")
    void shouldMergeCoversheetPlusDocumentsAndReturnLetterId() {
        byte[] coversheetBytes = "coversheet".getBytes();
        byte[] claimFormBytes = "claim-form".getBytes();
        byte[] mergedBytes = "merged-pdf".getBytes();
        when(authTokenGenerator.generate()).thenReturn("s2s");
        when(caseReferenceFormatter.formatCaseReferenceWithDashes(any())).thenReturn("1234-5678-9012-3456");
        when(coversheetProvider.render(any(), any(), any())).thenReturn(coversheetBytes);
        when(letterDocumentFetcher.fetchBytes(any())).thenReturn(claimFormBytes);
        when(letterAssembler.assembleLetter(eq("CPC-01-IN0 1234-5678-9012-3456"), eq(coversheetBytes), any()))
            .thenReturn(new BulkPrintLetterAssembler.AssembledLetter(mergedBytes, 0));
        when(sendLetterApi.sendLetter(any(), any(LetterV3.class))).thenReturn(new SendLetterResponse(LETTER_ID));

        DocumentEntity claimForm = DocumentEntity.builder().id(UUID.randomUUID()).documentId(UUID.randomUUID())
            .fileName("claim-form.docx").contentType("application/msword").build();
        AddressUK address = AddressUK.builder()
            .addressLine1("1 High Street").postTown("London").postCode("W1 1AA").build();

        SentLetter sent = underTest.sendPack(
            pcsCase, recipient, LetterType.CLAIMANT_CLAIM_PACK, "Jane Doe", address, List.of(claimForm));

        assertThat(sent).isEqualTo(new SentLetter(LETTER_ID, "Jane Doe", List.of("1 High Street", "London", "W1 1AA")));
        verify(coversheetProvider).render("Jane Doe", address, "1234-5678-9012-3456");
        verify(letterDocumentFetcher).fetchBytes(claimForm.getDocumentId());
        verify(letterAssembler).assembleLetter(any(), any(), documentsCaptor.capture());
        assertThat(documentsCaptor.getValue()).singleElement().satisfies(document -> {
            assertThat(document.fileName()).isEqualTo("claim-form.docx");
            assertThat(document.contentType()).isEqualTo("application/msword");
            assertThat(document.content()).isEqualTo(claimFormBytes);
        });
        verify(sendLetterApi).sendLetter(eq("s2s"), letterCaptor.capture());
        LetterV3 letter = letterCaptor.getValue();
        assertThat(letter.documents).singleElement()
            .extracting(document -> document.content)
            .isEqualTo(Base64.getEncoder().encodeToString(mergedBytes));
        assertThat(letter.additionalData).containsEntry("caseReference", "1234-5678-9012-3456");
        assertThat(letter.additionalData.get("recipients"))
            .asInstanceOf(list(String.class))
            .containsExactly("Jane Doe", "1 High Street", "London", "W1 1AA");
        verifyNoInteractions(blankClaimPackFormsProvider);
    }

    @Test
    @DisplayName("Assembles coversheet, access code, claim form, blank response form, and blank counterclaim form"
        + " for defendant claim pack")
    void shouldMergeAllFiveDocumentsForDefendantClaimPack() {
        byte[] coversheetBytes = "coversheet".getBytes();
        byte[] accessCodeBytes = "access-code".getBytes();
        byte[] claimFormBytes = "claim-form".getBytes();
        byte[] blankResponseBytes = "blank-response".getBytes();
        byte[] blankCounterclaimBytes = "blank-counterclaim".getBytes();
        byte[] mergedBytes = "merged-pdf".getBytes();
        UUID accessCodeDocId = UUID.randomUUID();
        UUID claimFormDocId = UUID.randomUUID();

        when(authTokenGenerator.generate()).thenReturn("s2s");
        when(caseReferenceFormatter.formatCaseReferenceWithDashes(any())).thenReturn("1234-5678-9012-3456");
        when(coversheetProvider.render(any(), any(), any())).thenReturn(coversheetBytes);
        when(letterDocumentFetcher.fetchBytes(accessCodeDocId)).thenReturn(accessCodeBytes);
        when(letterDocumentFetcher.fetchBytes(claimFormDocId)).thenReturn(claimFormBytes);
        when(blankClaimPackFormsProvider.getBlankResponseForm()).thenReturn(blankResponseBytes);
        when(blankClaimPackFormsProvider.getBlankCounterclaimForm()).thenReturn(blankCounterclaimBytes);
        when(letterAssembler.assembleLetter(eq("CPD-01-IN1 1234-5678-9012-3456"), eq(coversheetBytes), any()))
            .thenReturn(new BulkPrintLetterAssembler.AssembledLetter(mergedBytes, 0));
        when(sendLetterApi.sendLetter(any(), any(LetterV3.class))).thenReturn(new SendLetterResponse(LETTER_ID));

        DocumentEntity accessCode = DocumentEntity.builder().id(UUID.randomUUID())
            .documentId(accessCodeDocId).fileName("access-code.pdf").contentType("application/pdf").build();
        DocumentEntity claimForm = DocumentEntity.builder().id(UUID.randomUUID())
            .documentId(claimFormDocId).fileName("claim-form.pdf").contentType("application/pdf").build();
        AddressUK address = AddressUK.builder()
            .addressLine1("2 High Street").postTown("London").postCode("W1 2BB").build();

        UUID letterId = underTest.sendPack(
            pcsCase, recipient, LetterType.DEFENDANT_CLAIM_PACK, "John Doe", address,
            List.of(accessCode, claimForm)).letterId();

        assertThat(letterId).isEqualTo(LETTER_ID);
        verify(coversheetProvider).render("John Doe", address, "1234-5678-9012-3456");
        verify(letterDocumentFetcher).fetchBytes(accessCodeDocId);
        verify(letterDocumentFetcher).fetchBytes(claimFormDocId);
        verify(blankClaimPackFormsProvider).getBlankResponseForm();
        verify(blankClaimPackFormsProvider).getBlankCounterclaimForm();
        verify(letterAssembler).assembleLetter(any(), any(), documentsCaptor.capture());
        assertThat(documentsCaptor.getValue()).satisfiesExactly(
            document -> {
                assertThat(document.fileName()).isEqualTo("access-code.pdf");
                assertThat(document.content()).isEqualTo(accessCodeBytes);
            },
            document -> {
                assertThat(document.fileName()).isEqualTo("claim-form.pdf");
                assertThat(document.content()).isEqualTo(claimFormBytes);
            },
            document -> {
                assertThat(document.fileName()).isEqualTo("ONC-002R-defence-form.pdf");
                assertThat(document.contentType()).isEqualTo("application/pdf");
                assertThat(document.content()).isEqualTo(blankResponseBytes);
            },
            document -> {
                assertThat(document.fileName()).isEqualTo("ONC-003-counterclaim.pdf");
                assertThat(document.contentType()).isEqualTo("application/pdf");
                assertThat(document.content()).isEqualTo(blankCounterclaimBytes);
            }
        );
        verify(sendLetterApi).sendLetter(eq("s2s"), letterCaptor.capture());
        assertThat(letterCaptor.getValue().type).isEqualTo("CPD-01-IN1");
    }

    @Test
    @DisplayName("Assembles both access-code letters, the claim form, then each English blank form followed by"
        + " its Welsh twin for the Welsh defendant claim pack")
    void shouldAssembleWelshDefendantClaimPackInOrder() {
        final byte[] coversheetBytes = "coversheet".getBytes();
        final byte[] englishPinBytes = "english-pin".getBytes();
        final byte[] welshPinBytes = "welsh-pin".getBytes();
        final byte[] claimFormBytes = "claim-form".getBytes();
        final byte[] defenceEnglishBytes = "defence-english".getBytes();
        final byte[] defenceWelshBytes = "defence-welsh".getBytes();
        final byte[] counterclaimEnglishBytes = "counterclaim-english".getBytes();
        final byte[] counterclaimWelshBytes = "counterclaim-welsh".getBytes();
        final byte[] mergedBytes = "merged-pdf".getBytes();
        final DocumentEntity englishPin = document();
        final DocumentEntity welshPin = document();
        final DocumentEntity claimForm = document();
        stubSend(coversheetBytes);
        when(letterDocumentFetcher.fetchBytes(englishPin.getDocumentId())).thenReturn(englishPinBytes);
        when(letterDocumentFetcher.fetchBytes(welshPin.getDocumentId())).thenReturn(welshPinBytes);
        when(letterDocumentFetcher.fetchBytes(claimForm.getDocumentId())).thenReturn(claimFormBytes);
        stubBlankForms(defenceEnglishBytes, defenceWelshBytes, counterclaimEnglishBytes, counterclaimWelshBytes);
        when(letterAssembler.assembleLetter(eq("CPD-01-IN4 1234-5678-9012-3456"), eq(coversheetBytes), any()))
            .thenReturn(new BulkPrintLetterAssembler.AssembledLetter(mergedBytes, 0));

        UUID letterId = underTest.sendPack(pcsCase, recipient, LetterType.DEFENDANT_CLAIM_PACK_WELSH, "John Doe",
            address(), List.of(englishPin, welshPin, claimForm)).letterId();

        assertThat(letterId).isEqualTo(LETTER_ID);
        verify(letterAssembler).assembleLetter(any(), eq(coversheetBytes), documentsCaptor.capture());
        assertThat(documentsCaptor.getValue()).satisfiesExactly(
            document -> assertThat(document.content()).isEqualTo(englishPinBytes),
            document -> assertThat(document.content()).isEqualTo(welshPinBytes),
            document -> assertThat(document.content()).isEqualTo(claimFormBytes),
            document -> {
                assertThat(document.fileName()).isEqualTo("ONC-002R-defence-form.pdf");
                assertThat(document.content()).isEqualTo(defenceEnglishBytes);
            },
            document -> {
                assertThat(document.fileName()).isEqualTo("ONC-002RW-defence-form-welsh.pdf");
                assertThat(document.content()).isEqualTo(defenceWelshBytes);
            },
            document -> {
                assertThat(document.fileName()).isEqualTo("ONC-003-counterclaim.pdf");
                assertThat(document.content()).isEqualTo(counterclaimEnglishBytes);
            },
            document -> {
                assertThat(document.fileName()).isEqualTo("ONC-003-counterclaim-welsh.pdf");
                assertThat(document.content()).isEqualTo(counterclaimWelshBytes);
            }
        );
        verify(sendLetterApi).sendLetter(eq("s2s"), letterCaptor.capture());
        assertThat(letterCaptor.getValue().type).isEqualTo("CPD-01-IN4");
        assertThat(letterCaptor.getValue().documents).singleElement()
            .extracting(document -> document.content)
            .isEqualTo(Base64.getEncoder().encodeToString(mergedBytes));
    }

    @Test
    @DisplayName("Puts the Welsh pack's blank forms after every pack document, however many there are")
    void shouldPutTheWelshBlankFormsAfterEveryPackDocument() {
        final byte[] coversheetBytes = "coversheet".getBytes();
        final byte[] englishPinBytes = "english-pin".getBytes();
        final byte[] welshPinBytes = "welsh-pin".getBytes();
        final byte[] claimFormBytes = "claim-form".getBytes();
        final byte[] evidenceBytes = "evidence".getBytes();
        final byte[] defenceEnglishBytes = "defence-english".getBytes();
        final byte[] defenceWelshBytes = "defence-welsh".getBytes();
        final byte[] counterclaimEnglishBytes = "counterclaim-english".getBytes();
        final byte[] counterclaimWelshBytes = "counterclaim-welsh".getBytes();
        final DocumentEntity englishPin = document();
        final DocumentEntity welshPin = document();
        final DocumentEntity claimForm = document();
        final DocumentEntity evidence = document();
        stubSend(coversheetBytes);
        when(letterDocumentFetcher.fetchBytes(englishPin.getDocumentId())).thenReturn(englishPinBytes);
        when(letterDocumentFetcher.fetchBytes(welshPin.getDocumentId())).thenReturn(welshPinBytes);
        when(letterDocumentFetcher.fetchBytes(claimForm.getDocumentId())).thenReturn(claimFormBytes);
        when(letterDocumentFetcher.fetchBytes(evidence.getDocumentId())).thenReturn(evidenceBytes);
        stubBlankForms(defenceEnglishBytes, defenceWelshBytes, counterclaimEnglishBytes, counterclaimWelshBytes);
        when(letterAssembler.assembleLetter(any(), eq(coversheetBytes), any()))
            .thenReturn(new BulkPrintLetterAssembler.AssembledLetter("merged-pdf".getBytes(), 0));

        underTest.sendPack(pcsCase, recipient, LetterType.DEFENDANT_CLAIM_PACK_WELSH, "John Doe", address(),
            List.of(englishPin, welshPin, claimForm, evidence));

        verify(letterAssembler).assembleLetter(any(), eq(coversheetBytes), documentsCaptor.capture());
        assertThat(documentsCaptor.getValue()).satisfiesExactly(
            document -> assertThat(document.content()).isEqualTo(englishPinBytes),
            document -> assertThat(document.content()).isEqualTo(welshPinBytes),
            document -> assertThat(document.content()).isEqualTo(claimFormBytes),
            document -> assertThat(document.content()).isEqualTo(evidenceBytes),
            document -> assertThat(document.content()).isEqualTo(defenceEnglishBytes),
            document -> assertThat(document.content()).isEqualTo(defenceWelshBytes),
            document -> assertThat(document.content()).isEqualTo(counterclaimEnglishBytes),
            document -> assertThat(document.content()).isEqualTo(counterclaimWelshBytes)
        );
    }

    @ParameterizedTest(name = "{0} sends letter type {1}")
    @CsvSource({
        "CLAIMANT_CLAIM_PACK, CPC-01-IN0",
        "DEFENCE_PACK, DEF-01-IN0",
        "DEFENCE_PACK_LEGAL_REP, DEF-01-IN1",
        "GEN_APP_PACK, GEN-00-IN0"
    })
    @DisplayName("Sends the letter type code, with no blank forms, for packs other than the defendant claim packs")
    void shouldSendRenamedLetterTypeCode(LetterType letterType, String expectedLetterType) {
        when(authTokenGenerator.generate()).thenReturn("s2s");
        when(caseReferenceFormatter.formatCaseReferenceWithDashes(any())).thenReturn("1234-5678-9012-3456");
        byte[] coversheetBytes = "coversheet".getBytes();
        when(coversheetProvider.render(any(), any(), any())).thenReturn(coversheetBytes);
        byte[] letterBytes = "covering-letter".getBytes();
        if (letterType.includesCoveringLetter()) {
            when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(true);
            when(coveringLetterProvider.render(any(), any(), any(), any(), any())).thenReturn(letterBytes);
        }
        byte[] documentBytes = "document".getBytes();
        when(letterDocumentFetcher.fetchBytes(any())).thenReturn(documentBytes);
        byte[] mergedBytes = "merged-pdf".getBytes();
        when(letterAssembler.assembleLetter(any(), eq(coversheetBytes), any()))
            .thenReturn(new BulkPrintLetterAssembler.AssembledLetter(mergedBytes, 0));
        when(sendLetterApi.sendLetter(any(), any(LetterV3.class))).thenReturn(new SendLetterResponse(LETTER_ID));

        DocumentEntity document = DocumentEntity.builder().id(UUID.randomUUID()).documentId(UUID.randomUUID()).build();
        AddressUK address = AddressUK.builder()
            .addressLine1("1 High Street").postTown("London").postCode("W1 1AA").build();

        underTest.sendPack(pcsCase, recipient, letterType, "Jane Doe", address, List.of(document));

        verify(sendLetterApi).sendLetter(eq("s2s"), letterCaptor.capture());
        assertThat(letterCaptor.getValue().type).isEqualTo(expectedLetterType);
        verify(letterAssembler).assembleLetter(any(), eq(coversheetBytes), documentsCaptor.capture());
        if (letterType.includesCoveringLetter()) {
            assertThat(documentsCaptor.getValue()).satisfiesExactly(
                coveringLetter -> {
                    assertThat(coveringLetter.fileName()).isEqualTo("covering-letter.pdf");
                    assertThat(coveringLetter.content()).isEqualTo(letterBytes);
                },
                packDocument -> assertThat(packDocument.content()).isEqualTo(documentBytes)
            );
        } else {
            assertThat(documentsCaptor.getValue()).singleElement()
                .satisfies(packDocument -> assertThat(packDocument.content()).isEqualTo(documentBytes));
        }
        verifyNoInteractions(blankClaimPackFormsProvider);
    }

    @Test
    @DisplayName("Posts a defence pack without the covering letter when release 1.4 is off")
    void shouldOmitCoveringLetterWhenRelease14IsOff() {
        when(authTokenGenerator.generate()).thenReturn("s2s");
        when(caseReferenceFormatter.formatCaseReferenceWithDashes(any())).thenReturn("1234-5678-9012-3456");
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(false);
        byte[] coversheetBytes = "coversheet".getBytes();
        when(coversheetProvider.render(any(), any(), any())).thenReturn(coversheetBytes);
        byte[] documentBytes = "document".getBytes();
        when(letterDocumentFetcher.fetchBytes(any())).thenReturn(documentBytes);
        byte[] mergedBytes = "merged-pdf".getBytes();
        when(letterAssembler.assembleLetter(any(), eq(coversheetBytes), any()))
            .thenReturn(new BulkPrintLetterAssembler.AssembledLetter(mergedBytes, 0));
        when(sendLetterApi.sendLetter(any(), any(LetterV3.class))).thenReturn(new SendLetterResponse(LETTER_ID));

        DocumentEntity document = DocumentEntity.builder().id(UUID.randomUUID()).documentId(UUID.randomUUID()).build();
        AddressUK address = AddressUK.builder()
            .addressLine1("1 High Street").postTown("London").postCode("W1 1AA").build();

        underTest.sendPack(pcsCase, recipient, LetterType.DEFENCE_PACK, "Jane Doe", address, List.of(document));

        verify(letterAssembler).assembleLetter(any(), eq(coversheetBytes), documentsCaptor.capture());
        assertThat(documentsCaptor.getValue()).singleElement()
            .satisfies(packDocument -> assertThat(packDocument.content()).isEqualTo(documentBytes));
        verifyNoInteractions(coveringLetterProvider);
    }

    @Test
    @DisplayName("Throws and sends nothing when the postal address is missing")
    void shouldThrowAndSendNothingWhenPostalAddressMissing() {
        AddressUK blank = AddressUK.builder().build();

        assertThatThrownBy(() -> underTest.sendPack(
            pcsCase, recipient, LetterType.DEFENDANT_CLAIM_PACK, "Jane Doe", blank, List.of()))
            .isInstanceOf(MissingPostalAddressException.class);

        verifyNoInteractions(coversheetProvider, coveringLetterProvider, letterDocumentFetcher, letterAssembler,
            pdfMerger, sendLetterApi);
    }

    @Test
    @DisplayName("With bulk print 2 off, merges the coversheet, documents and blank forms as uploaded, as before")
    void shouldMergeAsUploadedWhenBulkPrint2IsOff() {
        when(featureToggleService.isEnabled(FeatureFlag.BULK_PRINT_2)).thenReturn(false);
        byte[] coversheetBytes = "coversheet".getBytes();
        byte[] accessCodeBytes = "access-code".getBytes();
        byte[] claimFormBytes = "claim-form".getBytes();
        byte[] blankResponseBytes = "blank-response".getBytes();
        byte[] blankCounterclaimBytes = "blank-counterclaim".getBytes();
        byte[] mergedBytes = "merged-pdf".getBytes();
        UUID accessCodeDocId = UUID.randomUUID();
        UUID claimFormDocId = UUID.randomUUID();
        when(authTokenGenerator.generate()).thenReturn("s2s");
        when(caseReferenceFormatter.formatCaseReferenceWithDashes(any())).thenReturn("1234-5678-9012-3456");
        when(coversheetProvider.render(any(), any(), any())).thenReturn(coversheetBytes);
        when(letterDocumentFetcher.fetchBytes(accessCodeDocId)).thenReturn(accessCodeBytes);
        when(letterDocumentFetcher.fetchBytes(claimFormDocId)).thenReturn(claimFormBytes);
        when(blankClaimPackFormsProvider.getBlankResponseForm()).thenReturn(blankResponseBytes);
        when(blankClaimPackFormsProvider.getBlankCounterclaimForm()).thenReturn(blankCounterclaimBytes);
        when(pdfMerger.merge(any())).thenReturn(mergedBytes);
        when(sendLetterApi.sendLetter(any(), any(LetterV3.class))).thenReturn(new SendLetterResponse(LETTER_ID));
        DocumentEntity accessCode = DocumentEntity.builder().id(UUID.randomUUID()).documentId(accessCodeDocId)
            .fileName("access-code.pdf").build();
        DocumentEntity claimForm = DocumentEntity.builder().id(UUID.randomUUID()).documentId(claimFormDocId)
            .fileName("claim-form.pdf").build();
        AddressUK address = AddressUK.builder()
            .addressLine1("2 High Street").postTown("London").postCode("W1 2BB").build();

        UUID letterId = underTest.sendPack(pcsCase, recipient, LetterType.DEFENDANT_CLAIM_PACK, "John Doe", address,
            List.of(accessCode, claimForm)).letterId();

        assertThat(letterId).isEqualTo(LETTER_ID);
        verify(pdfMerger).merge(pdfsCaptor.capture());
        assertThat(pdfsCaptor.getValue()).containsExactly(coversheetBytes, accessCodeBytes, claimFormBytes,
            blankResponseBytes, blankCounterclaimBytes);
        verifyNoInteractions(letterAssembler);
        verify(sendLetterApi).sendLetter(eq("s2s"), letterCaptor.capture());
        assertThat(letterCaptor.getValue().documents).singleElement()
            .extracting(document -> document.content)
            .isEqualTo(Base64.getEncoder().encodeToString(mergedBytes));
    }

    @Test
    @DisplayName("With bulk print 2 off, merges the covering letter after the coversheet, as before")
    void shouldMergeTheCoveringLetterAsUploadedWhenBulkPrint2IsOff() {
        when(featureToggleService.isEnabled(FeatureFlag.BULK_PRINT_2)).thenReturn(false);
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(true);
        byte[] coversheetBytes = "coversheet".getBytes();
        byte[] letterBytes = "covering-letter".getBytes();
        byte[] defenceBytes = "defence".getBytes();
        when(authTokenGenerator.generate()).thenReturn("s2s");
        when(caseReferenceFormatter.formatCaseReferenceWithDashes(any())).thenReturn("1234-5678-9012-3456");
        when(coversheetProvider.render(any(), any(), any())).thenReturn(coversheetBytes);
        when(coveringLetterProvider.render(any(), any(), any(), any(), any())).thenReturn(letterBytes);
        when(letterDocumentFetcher.fetchBytes(any())).thenReturn(defenceBytes);
        when(pdfMerger.merge(any())).thenReturn("merged".getBytes());
        when(sendLetterApi.sendLetter(any(), any(LetterV3.class))).thenReturn(new SendLetterResponse(LETTER_ID));
        DocumentEntity defence = DocumentEntity.builder().id(UUID.randomUUID()).documentId(UUID.randomUUID()).build();
        AddressUK address = AddressUK.builder()
            .addressLine1("1 High Street").postTown("London").postCode("W1 1AA").build();

        underTest.sendPack(pcsCase, recipient, LetterType.DEFENCE_PACK, "Jane Doe", address, List.of(defence));

        verify(pdfMerger).merge(pdfsCaptor.capture());
        assertThat(pdfsCaptor.getValue()).containsExactly(coversheetBytes, letterBytes, defenceBytes);
        verifyNoInteractions(letterAssembler);
    }

    @Test
    @DisplayName("Fetches a document by the ID at the end of its URL when no store ID was recorded")
    void shouldFallBackToUrlWhenDocumentIdMissing() {
        when(featureToggleService.isEnabled(FeatureFlag.BULK_PRINT_2)).thenReturn(true);
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(false);
        byte[] coversheetBytes = "coversheet".getBytes();
        stubSend(coversheetBytes);
        UUID storeId = UUID.randomUUID();
        byte[] uploadBytes = "upload".getBytes();
        when(letterDocumentFetcher.fetchBytes(storeId)).thenReturn(uploadBytes);
        when(letterAssembler.assembleLetter(any(), eq(coversheetBytes), any()))
            .thenReturn(new BulkPrintLetterAssembler.AssembledLetter("merged-pdf".getBytes(), 0));
        DocumentEntity upload = DocumentEntity.builder().id(UUID.randomUUID())
            .url("http://dm-store/documents/" + storeId).fileName("photo.jpg").contentType("image/jpeg").build();

        underTest.sendPack(pcsCase, recipient, LetterType.DEFENCE_PACK, "Jane Doe", address(), List.of(upload));

        verify(letterDocumentFetcher).fetchBytes(storeId);
        verify(letterAssembler).assembleLetter(any(), eq(coversheetBytes), documentsCaptor.capture());
        assertThat(documentsCaptor.getValue()).singleElement()
            .satisfies(packDocument -> assertThat(packDocument.content()).isEqualTo(uploadBytes));
    }

    @Test
    @DisplayName("Throws and sends nothing when a document has neither a store ID nor a URL")
    void shouldThrowWhenDocumentHasNoIdOrUrl() {
        when(featureToggleService.isEnabled(FeatureFlag.BULK_PRINT_2)).thenReturn(true);
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(false);
        DocumentEntity upload = DocumentEntity.builder().id(UUID.randomUUID()).build();
        AddressUK recipientAddress = address();
        List<DocumentEntity> documents = List.of(upload);

        assertThatThrownBy(() -> underTest.sendPack(
            pcsCase, recipient, LetterType.DEFENCE_PACK, "Jane Doe", recipientAddress, documents))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining(upload.getId().toString());

        verifyNoInteractions(letterDocumentFetcher, letterAssembler, sendLetterApi);
    }

    @Test
    @DisplayName("Fetches by the recorded store ID only, not the URL, when bulk print 2 is off")
    void shouldNotFallBackToUrlWhenBulkPrint2IsOff() {
        when(featureToggleService.isEnabled(FeatureFlag.BULK_PRINT_2)).thenReturn(false);
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(false);
        byte[] coversheetBytes = "coversheet".getBytes();
        stubSend(coversheetBytes);
        when(pdfMerger.merge(any())).thenReturn("merged-pdf".getBytes());
        DocumentEntity document = DocumentEntity.builder().id(UUID.randomUUID())
            .url("http://dm-store/documents/" + UUID.randomUUID()).fileName("form.pdf")
            .contentType("application/pdf").build();

        underTest.sendPack(pcsCase, recipient, LetterType.DEFENCE_PACK, "Jane Doe", address(), List.of(document));

        verify(letterDocumentFetcher).fetchBytes(null);
        verifyNoInteractions(documentIdExtractor);
    }

    @Test
    @DisplayName("With only the claim pack evidence flag, makes a defendant claim pack print-ready")
    void shouldMakeDefendantClaimPackPrintReadyWithTheClaimPackEvidenceFlag() {
        when(featureToggleService.isEnabled(FeatureFlag.BULK_PRINT_2)).thenReturn(false);
        when(featureToggleService.isEnabled(FeatureFlag.CLAIM_PACK_EVIDENCE)).thenReturn(true);
        byte[] coversheetBytes = "coversheet".getBytes();
        final byte[] printReadyBytes = "print-ready".getBytes();
        stubSend(coversheetBytes);
        when(letterDocumentFetcher.fetchBytes(any())).thenReturn("document".getBytes());
        when(blankClaimPackFormsProvider.getBlankResponseForm()).thenReturn("blank-response".getBytes());
        when(blankClaimPackFormsProvider.getBlankCounterclaimForm()).thenReturn("blank-counterclaim".getBytes());
        when(letterAssembler.assembleLetter(any(), eq(coversheetBytes), any()))
            .thenReturn(new BulkPrintLetterAssembler.AssembledLetter(printReadyBytes, 0));
        DocumentEntity claimForm = DocumentEntity.builder().id(UUID.randomUUID()).documentId(UUID.randomUUID())
            .fileName("claim-form.pdf").build();
        DocumentEntity evidence = DocumentEntity.builder().id(UUID.randomUUID()).documentId(UUID.randomUUID())
            .fileName("statement.docx").build();
        AddressUK address = AddressUK.builder()
            .addressLine1("1 High Street").postTown("London").postCode("W1 1AA").build();

        underTest.sendPack(pcsCase, recipient, LetterType.DEFENDANT_CLAIM_PACK, "Jane Doe", address,
            List.of(claimForm, evidence));

        verify(letterAssembler).assembleLetter(any(), eq(coversheetBytes), documentsCaptor.capture());
        assertThat(documentsCaptor.getValue()).extracting(BulkPrintLetterAssembler.LetterDocument::fileName)
            .containsExactly("claim-form.pdf", "statement.docx", "ONC-002R-defence-form.pdf",
                "ONC-003-counterclaim.pdf");
        verifyNoInteractions(pdfMerger);
        verify(sendLetterApi).sendLetter(eq("s2s"), letterCaptor.capture());
        assertThat(letterCaptor.getValue().documents).singleElement()
            .extracting(document -> document.content)
            .isEqualTo(Base64.getEncoder().encodeToString(printReadyBytes));
    }

    @Test
    @DisplayName("With only the claim pack evidence flag, merges every other letter as uploaded, as before")
    void shouldMergeOtherLettersAsUploadedWithTheClaimPackEvidenceFlag() {
        when(featureToggleService.isEnabled(FeatureFlag.BULK_PRINT_2)).thenReturn(false);
        when(featureToggleService.isEnabled(FeatureFlag.CLAIM_PACK_EVIDENCE)).thenReturn(true);
        stubSend("coversheet".getBytes());
        when(letterDocumentFetcher.fetchBytes(any())).thenReturn("claim-form".getBytes());
        when(pdfMerger.merge(any())).thenReturn("merged".getBytes());
        DocumentEntity claimForm = DocumentEntity.builder().id(UUID.randomUUID()).documentId(UUID.randomUUID())
            .build();
        AddressUK address = AddressUK.builder()
            .addressLine1("1 High Street").postTown("London").postCode("W1 1AA").build();

        underTest.sendPack(pcsCase, recipient, LetterType.CLAIMANT_CLAIM_PACK, "Jane Doe", address,
            List.of(claimForm));

        verify(pdfMerger).merge(any());
        verifyNoInteractions(letterAssembler);
    }

    @Test
    @DisplayName("Fails a claim pack with evidence on a passing failure, to retry it with the evidence")
    void shouldFailAClaimPackWithEvidenceOnATransientFailure() {
        when(caseReferenceFormatter.formatCaseReferenceWithDashes(any())).thenReturn("1234-5678-9012-3456");
        when(coversheetProvider.render(any(), any(), any())).thenReturn("coversheet".getBytes());
        when(letterDocumentFetcher.fetchBytes(any())).thenReturn("document".getBytes());
        when(blankClaimPackFormsProvider.getBlankResponseForm()).thenReturn("blank-response".getBytes());
        when(blankClaimPackFormsProvider.getBlankCounterclaimForm()).thenReturn("blank-counterclaim".getBytes());
        BulkPrintMergeException transientFailure = new BulkPrintMergeException("converter unavailable",
            new DocToolkitException(DocToolkitException.Reason.DOCUMENTS_FAILED, "converter unavailable", true,
                null));
        when(letterAssembler.assembleKeepingEvidence(any(), any(), any(), any(), any())).thenThrow(transientFailure);
        DocumentEntity claimForm = DocumentEntity.builder().id(UUID.randomUUID()).documentId(UUID.randomUUID())
            .build();
        DocumentEntity evidence = DocumentEntity.builder().id(UUID.randomUUID()).documentId(UUID.randomUUID())
            .build();
        AddressUK address = AddressUK.builder()
            .addressLine1("1 High Street").postTown("London").postCode("W1 1AA").build();

        assertThatThrownBy(() -> underTest.sendPack(pcsCase, recipient, LetterType.DEFENDANT_CLAIM_PACK,
            "Jane Doe", address, List.of(claimForm, evidence), List.of(evidence))).isSameAs(transientFailure);
        verify(sendLetterApi, never()).sendLetter(any(), any(LetterV3.class));
    }

    private void stubSend(byte[] coversheetBytes) {
        when(authTokenGenerator.generate()).thenReturn("s2s");
        when(caseReferenceFormatter.formatCaseReferenceWithDashes(any())).thenReturn("1234-5678-9012-3456");
        when(coversheetProvider.render(any(), any(), any())).thenReturn(coversheetBytes);
        when(sendLetterApi.sendLetter(any(), any(LetterV3.class))).thenReturn(new SendLetterResponse(LETTER_ID));
    }

    private void stubBlankForms(byte[] defenceEnglishBytes, byte[] defenceWelshBytes,
                                byte[] counterclaimEnglishBytes, byte[] counterclaimWelshBytes) {
        when(blankClaimPackFormsProvider.getBlankResponseForm()).thenReturn(defenceEnglishBytes);
        when(blankClaimPackFormsProvider.getBlankResponseFormWelsh()).thenReturn(defenceWelshBytes);
        when(blankClaimPackFormsProvider.getBlankCounterclaimForm()).thenReturn(counterclaimEnglishBytes);
        when(blankClaimPackFormsProvider.getBlankCounterclaimFormWelsh()).thenReturn(counterclaimWelshBytes);
    }

    private static DocumentEntity document() {
        return DocumentEntity.builder().id(UUID.randomUUID()).documentId(UUID.randomUUID()).build();
    }

    private static AddressUK address() {
        return AddressUK.builder().addressLine1("2 High Street").postTown("London").postCode("W1 2BB").build();
    }
}
