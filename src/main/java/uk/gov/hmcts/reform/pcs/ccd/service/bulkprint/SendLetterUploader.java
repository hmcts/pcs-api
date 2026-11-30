package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.sendletter.api.LetterStatus;
import uk.gov.hmcts.reform.sendletter.api.proxy.SendLetterApiProxy;

import java.io.BufferedOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

/**
 * Posts a letter to Send Letter as one PDF, as {@code SendLetterApi.sendLetter} does, without holding the PDF in
 * memory. The v3 request carries the PDF inline as base64, so the client library would keep the file, its base64
 * and the serialised request in memory at once: hundreds of megabytes for a letter near the size limit. Here the
 * request is written to local disk with the PDF encoded as it is copied, and the file is streamed to Send Letter.
 *
 * <p>As the library does, the letter is posted for asynchronous saving and then looked up until Send Letter
 * confirms it was saved, using the library's retry policy.
 */
@Slf4j
@Service
public class SendLetterUploader {

    static final String LETTER_V3 = "application/vnd.uk.gov.hmcts.letter-service.in.letter.v3+json";

    private final URI lettersUri;
    private final AuthTokenGenerator authTokenGenerator;
    private final SendLetterApiProxy sendLetterApiProxy;
    private final RetryTemplate retryTemplate;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public SendLetterUploader(@Value("${send-letter.url}") String sendLetterUrl,
                              AuthTokenGenerator authTokenGenerator,
                              SendLetterApiProxy sendLetterApiProxy,
                              @Qualifier("retryTemplate") RetryTemplate retryTemplate) {
        this.lettersUri = URI.create(sendLetterUrl.replaceAll("/+$", "") + "/letters?isAsync=true");
        this.authTokenGenerator = authTokenGenerator;
        this.sendLetterApiProxy = sendLetterApiProxy;
        this.retryTemplate = retryTemplate;
        this.httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(30))
            .build();
    }

    /**
     * Posts {@code pdf} as a single-copy letter of {@code type} and returns Send Letter's id for it once saved.
     *
     * @throws SendLetterUnavailableException if Send Letter refuses the letter or does not confirm it was saved
     */
    public UUID send(String type, Path pdf, Map<String, Object> additionalData) {
        Path body = null;
        try {
            body = Files.createTempFile(pdf.toAbsolutePath().getParent(), "send-letter-", ".json");
            writeRequest(body, type, pdf, additionalData);
            UUID letterId = post(body);
            confirmSaved(letterId);
            return letterId;
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to write the Send Letter request for " + pdf, e);
        } finally {
            deleteQuietly(body);
        }
    }

    private void writeRequest(Path body, String type, Path pdf, Map<String, Object> additionalData)
        throws IOException {
        try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(body));
             InputStream content = Files.newInputStream(pdf)) {
            write(out, "{\"type\":" + json(type) + ",\"documents\":[{\"content\":\"");
            // The encoder's close writes the final padding; the wrapper keeps it from closing the file.
            try (OutputStream base64 = Base64.getEncoder().wrap(new FilterOutputStream(out) {
                @Override
                public void write(byte[] bytes, int offset, int length) throws IOException {
                    out.write(bytes, offset, length);
                }

                @Override
                public void close() throws IOException {
                    flush();
                }
            })) {
                content.transferTo(base64);
            }
            write(out, "\",\"copies\":1}],\"additional_data\":" + json(additionalData) + "}");
        }
    }

    private UUID post(Path body) throws IOException {
        HttpRequest request = HttpRequest.newBuilder(lettersUri)
            .timeout(Duration.ofMinutes(5))
            .header("ServiceAuthorization", authTokenGenerator.generate())
            .header("Content-Type", LETTER_V3)
            .header("Accept", "application/json")
            .POST(HttpRequest.BodyPublishers.ofFile(body))
            .build();
        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new SendLetterUnavailableException("Send Letter could not be reached: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SendLetterUnavailableException("Interrupted while posting a letter to Send Letter", e);
        }
        if (response.statusCode() / 100 != 2) {
            throw new SendLetterUnavailableException("Send Letter refused the letter with status "
                + response.statusCode() + ": " + abbreviate(response.body()));
        }
        JsonNode letterId = objectMapper.readTree(response.body()).path("letter_id");
        if (!letterId.isTextual()) {
            throw new SendLetterUnavailableException("Send Letter's response has no letter id: "
                + abbreviate(response.body()));
        }
        return UUID.fromString(letterId.asText());
    }

    private void confirmSaved(UUID letterId) {
        try {
            LetterStatus status = retryTemplate.execute(context ->
                sendLetterApiProxy.getLetterStatus(letterId.toString(), "false", "true"));
            log.info("Letter id {} has status {}", letterId, status == null ? null : status.status);
        } catch (RuntimeException e) {
            throw new SendLetterUnavailableException("Send Letter did not save letter " + letterId, e);
        }
    }

    private String json(Object value) throws JsonProcessingException {
        return objectMapper.writeValueAsString(value);
    }

    private static void write(OutputStream out, String text) throws IOException {
        out.write(text.getBytes(StandardCharsets.UTF_8));
    }

    private static String abbreviate(String text) {
        return text == null || text.length() <= 300 ? text : text.substring(0, 300) + "...";
    }

    private static void deleteQuietly(Path file) {
        if (file == null) {
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            log.warn("Could not delete the Send Letter request file {}", file, e);
        }
    }
}
