package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.ccd.entity.LetterEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.LetterRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.SendLetterStatusApi.LetterStatusResponse;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

/**
 * Asks Send Letter where each letter has got to and records the answer on the letter. Every status but
 * {@code PostedLocally} is checked again, because Send Letter staff can correct it, such as marking a
 * {@code NoReportAborted} letter {@code Posted}. Letters older than the max age are left alone. Letters with no
 * recipient, sent before PCS recorded one, are asked about for longer to fill it in from what PCS sent, until
 * Send Letter deletes them after six months.
 */
@Service
@Slf4j
public class LetterStatusSyncService {

    private static final String MDC_LETTER_ID = "letterId";
    private static final String RECIPIENTS = "recipients";

    private final LetterRepository letterRepository;
    private final SendLetterStatusApi sendLetterStatusApi;
    private final AuthTokenGenerator authTokenGenerator;
    private final int batchSize;
    private final int maxAgeDays;
    private final int recipientMaxAgeDays;

    public LetterStatusSyncService(LetterRepository letterRepository,
                                   SendLetterStatusApi sendLetterStatusApi,
                                   AuthTokenGenerator authTokenGenerator,
                                   @Value("${bulk-print.status-sync.batch-size}") int batchSize,
                                   @Value("${bulk-print.status-sync.max-age-days}") int maxAgeDays,
                                   @Value("${bulk-print.status-sync.recipient-max-age-days}")
                                   int recipientMaxAgeDays) {
        this.letterRepository = letterRepository;
        this.sendLetterStatusApi = sendLetterStatusApi;
        this.authTokenGenerator = authTokenGenerator;
        this.batchSize = batchSize;
        this.maxAgeDays = maxAgeDays;
        this.recipientMaxAgeDays = recipientMaxAgeDays;
    }

    public void syncLetters() {
        LocalDateTime sentAfter = now().minusDays(maxAgeDays);
        LocalDateTime recipientSentAfter = now().minusDays(recipientMaxAgeDays);
        List<LetterEntity> letters = letterRepository.findToSync(LetterStatus.changeable(),
            LetterStatus.awaitingOutcome(), sentAfter, recipientSentAfter, PageRequest.of(0, batchSize));
        log.info("Letter status sync starting for {} letters", letters.size());
        letters.forEach(this::syncLetter);
    }

    private void syncLetter(LetterEntity letter) {
        MDC.put(MDC_LETTER_ID, String.valueOf(letter.getSendLetterId()));
        try {
            askSendLetter(letter);
            letter.setLastCheckedAt(now());
            letterRepository.save(letter);
        } finally {
            MDC.remove(MDC_LETTER_ID);
        }
    }

    // A letter Send Letter cannot answer for keeps its status, so the next run asks again.
    private void askSendLetter(LetterEntity letter) {
        try {
            boolean needsRecipient = letter.getRecipientName() == null;
            LetterStatusResponse response = sendLetterStatusApi.getLetterStatus(authTokenGenerator.generate(),
                letter.getSendLetterId(), needsRecipient);
            if (needsRecipient) {
                recordRecipient(letter, response);
            }
            Optional<LetterStatus> status = LetterStatus.fromSendLetter(response.status());
            if (status.isPresent()) {
                recordStatus(letter, status.get(), response);
            } else {
                log.warn("Send Letter returned unknown status {} for letter {}", response.status(),
                    letter.getSendLetterId());
            }
        } catch (FeignException e) {
            log.warn("Could not get the status of letter {} from Send Letter: {} {}", letter.getSendLetterId(),
                e.status(), e.getMessage());
        }
    }

    // Letters sent before PCS recorded recipients: take them from what PCS sent, the name first.
    private static void recordRecipient(LetterEntity letter, LetterStatusResponse response) {
        Object recipients = response.additionalData() == null ? null : response.additionalData().get(RECIPIENTS);
        if (!(recipients instanceof List<?> lines) || lines.isEmpty()) {
            return;
        }
        List<String> text = lines.stream().map(String::valueOf).toList();
        letter.setRecipientName(text.getFirst());
        letter.setRecipientAddress(text.subList(1, text.size()));
    }

    private void recordStatus(LetterEntity letter, LetterStatus status, LetterStatusResponse response) {
        final LetterStatus previous = letter.getStatus();
        letter.setStatus(status);
        letter.setSentToPrintAt(utc(response.sentToPrintAt()));
        letter.setPrintedAt(utc(response.printedAt()));
        if (status == previous) {
            return;
        }
        if (status == LetterStatus.NO_REPORT_ABORTED) {
            // Send Letter gave up waiting for the printer's report; the letter may still have been printed.
            log.error("Print outcome unconfirmed for letter {} for case {}: expected printer report missing",
                letter.getSendLetterId(), letterRepository.findCaseReference(letter.getSendLetterId()));
        } else if (status.isFailed()) {
            log.error("Letter {} for case {} was not printed: Send Letter status {}", letter.getSendLetterId(),
                letterRepository.findCaseReference(letter.getSendLetterId()), status);
        } else {
            log.info("Letter {} moved from {} to {}", letter.getSendLetterId(), previous, status);
        }
    }

    private static LocalDateTime utc(OffsetDateTime dateTime) {
        return dateTime == null ? null : dateTime.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    // UTC to match the DB's timestamp storage.
    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }
}
