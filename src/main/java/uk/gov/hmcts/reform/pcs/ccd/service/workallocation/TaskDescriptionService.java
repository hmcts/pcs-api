package uk.gov.hmcts.reform.pcs.ccd.service.workallocation;

import io.pebbletemplates.pebble.PebbleEngine;
import io.pebbletemplates.pebble.template.PebbleTemplate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.exception.ClaimNotFoundException;
import uk.gov.hmcts.reform.pcs.exception.TemplateRenderingException;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;

import java.io.IOException;
import java.io.StringWriter;
import java.io.Writer;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class TaskDescriptionService {

    private static final String ORDER_TYPE = "orderType";
    private static final DateTimeFormatter HEARING_DATE = DateTimeFormatter.ofPattern("d MMMM yyyy 'at' HH:mm",
        Locale.UK);

    private final PartyService partyService;
    private final PebbleEngine pebbleEngine;
    private final ClaimRepository claimRepository;

    public String createReviewGenAppDescription(long caseReference,
                                                GenAppEntity genAppEntity) {

        String partyLabel = getPartyLabel(genAppEntity.getParty(), caseReference);

        List<String> additionalDocumentFilenames = genAppEntity.getDocuments().stream()
            .map(DocumentEntity::getFileName)
            .toList();

        List<String> filenames = new ArrayList<>();
        filenames.add(genAppEntity.getSubmissionDocument().getFileName());
        filenames.addAll(additionalDocumentFilenames);

        Map<String, Object> context = Map.of(
            "caseReference", caseReference,
            "partyLabel", partyLabel,
            "filenames", filenames
        );

        String templateName = switch (genAppEntity.getType()) {
            case ADJOURN -> "review-adjourn-gen-app";
            case SET_ASIDE -> "review-set-aside-gen-app";
            case SUSPEND, SOMETHING_ELSE -> "review-gen-app";
        };

        return renderTemplate(templateName, context);
    }

    public String createGenAppAdditionalDocumentsDescription(long caseReference,
                                                             ClaimEntity mainClaim,
                                                             PartyEntity partyEntity,
                                                             GenAppEntity genAppEntity,
                                                             List<DocumentEntity> documentEntities) {

        Map<String, Object> customFields = Map.of("genAppRank", genAppEntity.getRank());

        String templateName = "gen-app-review-additional-docs";
        return createDocumentDescription(caseReference, mainClaim, partyEntity,
                                         documentEntities, templateName, customFields);
    }

    public String createClaimAdditionalDocumentsDescription(long caseReference,
                                                            ClaimEntity mainClaim,
                                                            PartyEntity partyEntity,
                                                            List<DocumentEntity> documentEntities) {



        String templateName = "claim-review-additional-docs";
        return createDocumentDescription(caseReference, mainClaim, partyEntity, documentEntities, templateName, null);
    }

    public String createCounterClaimAdditionalDocumentsDescription(long caseReference,
                                                                    ClaimEntity mainClaim,
                                                                    PartyEntity partyEntity,
                                                                    List<DocumentEntity> documentEntities) {

        String templateName = "counterclaim-review-additional-docs";
        return createDocumentDescription(caseReference, mainClaim, partyEntity, documentEntities, templateName, null);
    }

    public String createTranslateClaimantDocumentDescription(long caseReference,
                                                              ClaimEntity mainClaim,
                                                              PartyEntity partyEntity,
                                                              List<DocumentEntity> documentEntities) {

        String partyLabel = partyService.getPartyLabel(mainClaim, partyEntity.getId());

        List<String> filenames = documentEntities.stream()
            .map(DocumentEntity::getFileName)
            .toList();

        Map<String, Object> context = Map.of(
            "caseReference", caseReference,
            "partyLabel", partyLabel,
            "filenames", filenames
        );

        String templateName = "translate-claimant-submitted-document";
        return renderTemplate(templateName, context);
    }

    public String createTranslateDefendantDocumentDescription(long caseReference,
                                                               ClaimEntity mainClaim,
                                                               PartyEntity partyEntity,
                                                               List<DocumentEntity> documentEntities) {

        String partyLabel = partyService.getPartyLabel(mainClaim, partyEntity.getId());

        List<String> filenames = documentEntities.stream()
            .map(DocumentEntity::getFileName)
            .toList();

        Map<String, Object> context = Map.of(
            "caseReference", caseReference,
            "partyLabel", partyLabel,
            "filenames", filenames
        );

        String templateName = "translate-defendant-submitted-document";
        return renderTemplate(templateName, context);
    }

    private String createDocumentDescription(long caseReference,
                                             ClaimEntity mainClaim,
                                             PartyEntity partyEntity,
                                             List<DocumentEntity> documentEntities,
                                             String templateName,
                                             Map<String, Object> customFields) {

        String partyLabel = partyService.getPartyLabel(mainClaim, partyEntity.getId());

        List<String> filenames = extractFilenames(documentEntities);

        Map<String, Object> context = Map.of(
            "caseReference", caseReference,
            "partyLabel", partyLabel,
            "filenames", filenames
        );

        if (!CollectionUtils.isEmpty(customFields)) {
            context = Stream.concat(context.entrySet().stream(), customFields.entrySet().stream())
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        }

        return renderTemplate(templateName, context);
    }

    public String createReviewCaseFlagDescription(long caseReference, List<String> flags) {
        Map<String, Object> context = Map.of(
            "caseReference", caseReference,
            "flags", flags
        );

        String templateName = "review-case-flag";
        return renderTemplate(templateName, context);
    }

    public String createReviewCaseFlagRequestDescription(long caseReference, List<String> flags) {
        Map<String, Object> context = Map.of(
            "caseReference", caseReference,
            "flags", flags
        );

        String templateName = "review-case-flag-request";
        return renderTemplate(templateName, context);
    }

    public String createReviewResponseAndCounterClaimDescription(long caseReference,
                                                                 CounterClaimEntity counterClaimEntity,
                                                                 FeeDetails feeDetails) {

        String partyLabel = getPartyLabel(counterClaimEntity.getParty(), caseReference);

        String hwfReference = counterClaimEntity.getHwfReferenceNumber();
        BigDecimal feeAmount = feeDetails.getFeeAmount();

        Map<String, Object> context = Map.of(
            "partyLabel", partyLabel,
            "hwfReference", hwfReference,
            "feeAmount", feeAmount
        );

        String templateName = "review-response-and-counterclaim";
        return renderTemplate(templateName, context);
    }

    public String createReviewDueDateDescription(long caseReference, int reviewDateNumber) {
        Map<String, Object> context = Map.of(
            "caseReference", caseReference,
            "reviewDateNumber", reviewDateNumber
        );

        String templateName = "review-due-date";
        return renderTemplate(templateName, context);
    }

    public String createConfirmOrderReviewDescription(String judgeName,
                                                      String orderType,
                                                      String reviewUrl,
                                                      boolean resubmitted) {
        Map<String, Object> context = Map.of(
            "judgeName", judgeName,
            ORDER_TYPE, orderType,
            "reviewUrl", reviewUrl,
            "resubmitted", resubmitted
        );

        String templateName = "confirm-order-review";
        return renderTemplate(templateName, context);
    }

    public String createTranslateHearingNoticeDescription(long caseReference, String action,
                                                          LocalDateTime hearingDate) {
        Map<String, Object> context = new HashMap<>();
        context.put("caseReference", caseReference);
        context.put("action", action);
        context.put("hearingDate", hearingDate == null ? null : HEARING_DATE.format(hearingDate));
        return renderTemplate("translate-hearing-notice", context);
    }

    public String createTranslateOrderDescription(long caseReference, String orderType) {
        return renderTemplate("translate-order", Map.of("caseReference", caseReference, ORDER_TYPE, orderType));
    }

    public String createReviewOrderQueryDescription(String caseworkerName,
                                                    String orderType,
                                                    String changeUrl) {
        Map<String, Object> context = Map.of(
            "caseworkerName", caseworkerName,
            ORDER_TYPE, orderType,
            "changeUrl", changeUrl
        );

        String templateName = "review-order-query";
        return renderTemplate(templateName, context);
    }

    /**
     * A message for a role's pool to review: who sent it, its subject, and links to the case's Messages tab, to
     * replying to or closing it and, for a message about an application, to deciding that application with an order.
     * The reply link passes XUI the task's id, so XUI closes this task when the event is submitted.
     */
    public String createReviewMessageDescription(String senderName,
                                                 String subject,
                                                 boolean urgent,
                                                 long caseReference,
                                                 String application,
                                                 String decideUrl) {
        Map<String, Object> context = new HashMap<>();
        context.put("senderName", plain(senderName));
        context.put("subject", plain(subject));
        context.put("urgent", urgent);
        context.put("caseReference", caseReference);
        context.put("application", application);
        context.put("decideUrl", decideUrl);
        return renderTemplate("review-message", context);
    }

    public String createReviewClosedMessageDescription(String closedBy, String subject, String note,
                                                       long caseReference) {
        Map<String, Object> context = new HashMap<>();
        context.put("closedBy", plain(closedBy));
        context.put("subject", plain(subject));
        context.put("note", plain(note));
        context.put("caseReference", caseReference);
        return renderTemplate("review-closed-message", context);
    }

    /**
     * What someone wrote, put so that no HTML entity is made of it, nor of its brackets below: XUI keeps a task's
     * details for the event it starts only as far as their first semicolon, so a task whose description has one
     * cannot start its event.
     */
    private static String plain(String text) {
        return text == null ? null : text.replace("&", "and").replace(";", ",").replace("'", "’")
            .replace("\"", "”").replace("<", "").replace(">", "").replace("(", "[").replace(")", "]");
    }

    private String renderTemplate(String templateName, Map<String, Object> context) {
        PebbleTemplate compiledTemplate = pebbleEngine.getTemplate("workallocation/" + templateName);
        Writer writer = new StringWriter();

        try {
            compiledTemplate.evaluate(writer, context);
        } catch (IOException e) {
            throw new TemplateRenderingException("Failed to render template", e);
        }

        return writer.toString()
            .replace("(", "&#40;")
            .replace(")", "&#41;");
    }

    private String getPartyLabel(PartyEntity partyEntity, long caseReference) {
        ClaimEntity mainClaim = claimRepository.findClaimByCaseReference(caseReference)
                .orElseThrow(() -> new ClaimNotFoundException(caseReference));

        return partyService.getPartyLabel(mainClaim, partyEntity.getId());
    }

    private static List<String> extractFilenames(List<DocumentEntity> documentEntities) {
        return documentEntities.stream()
            .map(DocumentEntity::getFileName)
            .toList();
    }

}
