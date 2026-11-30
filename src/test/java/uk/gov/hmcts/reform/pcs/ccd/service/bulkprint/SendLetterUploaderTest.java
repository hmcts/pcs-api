package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.retry.support.RetryTemplate;
import uk.gov.hmcts.reform.sendletter.api.LetterStatus;
import uk.gov.hmcts.reform.sendletter.api.proxy.SendLetterApiProxy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SendLetterUploaderTest {

    private static final UUID LETTER_ID = UUID.randomUUID();

    @TempDir
    private Path tempDir;

    private final SendLetterApiProxy proxy = mock(SendLetterApiProxy.class);
    private final AtomicReference<String> requestLine = new AtomicReference<>();
    private final AtomicReference<Map<String, String>> requestHeaders = new AtomicReference<>();
    private final AtomicReference<byte[]> requestBody = new AtomicReference<>();
    private HttpServer sendLetter;
    private int responseStatus = 200;
    private String responseBody = "{\"letter_id\":\"" + LETTER_ID + "\"}";

    @BeforeEach
    void startSendLetter() throws IOException {
        sendLetter = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        sendLetter.createContext("/letters", exchange -> {
            requestLine.set(exchange.getRequestMethod() + " " + exchange.getRequestURI());
            requestHeaders.set(Map.of(
                "ServiceAuthorization", exchange.getRequestHeaders().getFirst("ServiceAuthorization"),
                "Content-Type", exchange.getRequestHeaders().getFirst("Content-Type")));
            requestBody.set(exchange.getRequestBody().readAllBytes());
            byte[] body = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(responseStatus, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        sendLetter.start();
    }

    @AfterEach
    void stopSendLetter() {
        sendLetter.stop(0);
    }

    @Test
    @DisplayName("Posts the PDF as a v3 letter for asynchronous saving and returns the id once saved")
    void shouldPostTheLetterAndConfirmItWasSaved() throws IOException {
        byte[] pdf = new byte[200_000];
        for (int i = 0; i < pdf.length; i++) {
            pdf[i] = (byte) (i * 31);
        }
        Path letter = Files.write(tempDir.resolve("letter.pdf"), pdf);
        when(proxy.getLetterStatus(LETTER_ID.toString(), "false", "true")).thenReturn(mock(LetterStatus.class));

        UUID letterId = uploader().send("CPC-01-IN0", letter, Map.of(
            "caseReference", "1234-5678-9012-3456", "recipients", List.of("Jane Doe", "1 High Street")));

        assertThat(letterId).isEqualTo(LETTER_ID);
        assertThat(requestLine.get()).isEqualTo("POST /letters?isAsync=true");
        assertThat(requestHeaders.get())
            .containsEntry("ServiceAuthorization", "Bearer s2s")
            .containsEntry("Content-Type", SendLetterUploader.LETTER_V3);
        JsonNode body = new ObjectMapper().readTree(requestBody.get());
        assertThat(body.path("type").asText()).isEqualTo("CPC-01-IN0");
        assertThat(body.path("documents")).hasSize(1);
        assertThat(Base64.getDecoder().decode(body.path("documents").get(0).path("content").asText()))
            .isEqualTo(pdf);
        assertThat(body.path("documents").get(0).path("copies").asInt()).isEqualTo(1);
        assertThat(body.path("additional_data").path("caseReference").asText()).isEqualTo("1234-5678-9012-3456");
        assertThat(body.path("additional_data").path("recipients"))
            .extracting(JsonNode::asText).containsExactly("Jane Doe", "1 High Street");
        verify(proxy).getLetterStatus(LETTER_ID.toString(), "false", "true");
        try (var files = Files.list(tempDir)) {
            assertThat(files).as("the request file is deleted").containsExactly(letter);
        }
    }

    @Test
    @DisplayName("Fails as unavailable when Send Letter refuses the letter")
    void shouldFailWhenSendLetterRefusesTheLetter() throws IOException {
        responseStatus = 500;
        responseBody = "{\"error\":\"down\"}";
        Path letter = Files.write(tempDir.resolve("letter.pdf"), "pdf".getBytes());

        assertThatThrownBy(() -> uploader().send("CPC-01-IN0", letter, Map.of()))
            .isInstanceOf(SendLetterUnavailableException.class)
            .hasMessageContaining("500");
        verifyNoInteractions(proxy);
    }

    @Test
    @DisplayName("Fails as unavailable when Send Letter does not confirm the letter was saved")
    void shouldFailWhenTheLetterIsNotSaved() throws IOException {
        Path letter = Files.write(tempDir.resolve("letter.pdf"), "pdf".getBytes());
        when(proxy.getLetterStatus(LETTER_ID.toString(), "false", "true"))
            .thenThrow(new IllegalStateException("not found"));

        assertThatThrownBy(() -> uploader().send("CPC-01-IN0", letter, Map.of()))
            .isInstanceOf(SendLetterUnavailableException.class)
            .hasMessageContaining(LETTER_ID.toString());
    }

    private SendLetterUploader uploader() {
        return new SendLetterUploader("http://127.0.0.1:" + sendLetter.getAddress().getPort() + "/", () -> "Bearer s2s",
            proxy, new RetryTemplate());
    }
}
