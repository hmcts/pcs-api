package uk.gov.hmcts.reform.pcs.ccd.view.builder;

import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.NoticeServiceMethodTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.NoticeTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.PrivateLandlordNoticeMethods;
import uk.gov.hmcts.reform.pcs.ccd.view.DocumentsView;
import uk.gov.hmcts.reform.pcs.ccd.view.PrivateLandlordNoticeRecords;
import uk.gov.hmcts.reform.pcs.ccd.view.PrivateLandlordNoticeRecords.MethodRecord;
import uk.gov.hmcts.reform.pcs.ccd.view.PrivateLandlordNoticeRecords.Methods;
import uk.gov.hmcts.reform.pcs.ccd.view.UploadTimestampProvider;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabUtil.DATE_FORMATTER;
import static uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabUtil.NO_ANSWER;
import static uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabUtil.formatDateTime;
import static uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabUtil.mainClaim;

@Component
@RequiredArgsConstructor
public class NoticeDetailsBuilder {

    private final UploadTimestampProvider uploadTimestampProvider;

    public NoticeTabDetails buildNoticeTabDetails(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        NoticeTabDetails noticeTabDetails;
        if (pcsCase.isPrivateLandlordCase()) {
            noticeTabDetails = buildPrivateLandlordNoticeTabDetails(pcsCase, pcsCaseEntity);
        } else if (pcsCase.getLegislativeCountry() == LegislativeCountry.WALES) {
            noticeTabDetails = buildNoticeTabDetailsWales(pcsCase, pcsCaseEntity);
        } else {
            noticeTabDetails = buildNoticeTabDetailsEngland(pcsCase, pcsCaseEntity);
        }
        if (pcsCase.getLegislativeCountry() != LegislativeCountry.WALES) {
            addEnglandNoticeType(noticeTabDetails, pcsCaseEntity);
        }
        return noticeTabDetails;
    }

    /**
     * A citizen claim records the type of notice served in England, which the case data has no field for.
     */
    private void addEnglandNoticeType(NoticeTabDetails noticeTabDetails, PcsCaseEntity pcsCaseEntity) {
        if (StringUtils.isNotBlank(noticeTabDetails.getTypeOfNoticeServed())) {
            return;
        }
        mainClaim(pcsCaseEntity)
            .map(ClaimEntity::getNoticeOfPossession)
            .filter(notice -> notice.getNoticeServed() == YesOrNo.YES)
            .map(NoticeOfPossessionEntity::getNoticeType)
            .filter(StringUtils::isNotBlank)
            .ifPresent(noticeTabDetails::setTypeOfNoticeServed);
    }

    private NoticeTabDetails buildNoticeTabDetailsEngland(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        if (pcsCase.getNoticeServed() == null) {
            return NoticeTabDetails.builder()
                    .noticeServed(NO_ANSWER)
                    .noticeMethod(NO_ANSWER)
                    .noticeDate(NO_ANSWER)
                    .build();
        }

        YesOrNo noticeServed = pcsCase.getNoticeServed();
        NoticeTabDetails noticeTabDetails = NoticeTabDetails.builder()
                .noticeServed(noticeServed.getValue())
                .noticeMethod(NO_ANSWER)
                .noticeDate(NO_ANSWER)
                .build();

        if (noticeServed == YesOrNo.YES) {
            populateNoticeDetails(noticeTabDetails, pcsCase.getNoticeServedDetails(), pcsCaseEntity);
        }

        return noticeTabDetails;
    }

    private NoticeTabDetails buildNoticeTabDetailsWales(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        WalesNoticeDetails walesNoticeDetails = pcsCase.getWalesNoticeDetails();

        if (walesNoticeDetails == null) {
            return NoticeTabDetails.builder()
                    .noticeServed(NO_ANSWER)
                    .noticeMethod(NO_ANSWER)
                    .noticeDate(NO_ANSWER)
                    .build();
        }

        YesOrNo noticeServed = walesNoticeDetails.getNoticeServed();

        NoticeTabDetails noticeTabDetails = NoticeTabDetails.builder()
                .noticeServed(noticeServed != null ? noticeServed.getValue() : NO_ANSWER)
                .typeOfNoticeServed(noticeServed == YesOrNo.YES ? walesNoticeDetails.getTypeOfNoticeServed() : null)
                .statement(noticeServed == YesOrNo.NO ? walesNoticeDetails.getNoticeStatement() : null)
                .noticeMethod(NO_ANSWER)
                .noticeDate(NO_ANSWER)
                .build();

        populateNoticeDetails(noticeTabDetails, pcsCase.getNoticeServedDetails(), pcsCaseEntity);

        return noticeTabDetails;
    }

    private NoticeTabDetails buildPrivateLandlordNoticeTabDetails(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        boolean wales = pcsCase.getLegislativeCountry() == LegislativeCountry.WALES;
        WalesNoticeDetails walesNoticeDetails = pcsCase.getWalesNoticeDetails();
        YesOrNo noticeServed = wales
            ? (walesNoticeDetails != null ? walesNoticeDetails.getNoticeServed() : null)
            : pcsCase.getNoticeServed();

        NoticeTabDetails noticeTabDetails = NoticeTabDetails.builder()
            .noticeServed(noticeServed != null ? noticeServed.getValue() : NO_ANSWER)
            .build();

        if (noticeServed == YesOrNo.NO) {
            noticeTabDetails.setStatement(wales ? walesNoticeDetails.getNoticeStatement()
                                              : pcsCase.getNoticeNotServedReason());
            return noticeTabDetails;
        }
        if (noticeServed != YesOrNo.YES) {
            return noticeTabDetails;
        }

        if (wales) {
            noticeTabDetails.setTypeOfNoticeServed(walesNoticeDetails.getTypeOfNoticeServed());
        }

        NoticeServedDetails noticeServedDetails = pcsCase.getNoticeServedDetails();
        noticeTabDetails.setNoticeDate(NO_ANSWER);
        if (noticeServedDetails == null) {
            return noticeTabDetails;
        }

        Methods recorded = PrivateLandlordNoticeRecords.of(noticeServedDetails, pcsCaseEntity);
        recorded.primary().ifPresent(primary -> {
            if (primary.date() != null) {
                noticeTabDetails.setNoticeDate(primary.date().format(DATE_FORMATTER));
            }
            setPrimaryMethod(noticeTabDetails, primary);
        });

        List<ListValue<NoticeServiceMethodTabDetails>> methods = recorded.all().stream()
            .map(method -> ListValue.<NoticeServiceMethodTabDetails>builder()
                .id(method.method().name())
                .value(NoticeServiceMethodTabDetails.builder()
                           .method(method.method().getLabel())
                           .dateServed(formatDate(method.date()))
                           .details(method.details())
                           .build())
                .build())
            .toList();
        noticeTabDetails.setNoticeServiceMethods(methods.isEmpty() ? null : methods);

        VerticalYesNo ableToUpload = noticeServedDetails.getPrivateLandlordAbleToUploadDocument();
        noticeTabDetails.setNoticeUploaded(ableToUpload != null ? ableToUpload.getLabel() : NO_ANSWER);
        noticeTabDetails.setNoticeDocuments(getNoticeStatement(pcsCaseEntity));
        noticeTabDetails.setReasonsForNoNoticeDocument(
            ableToUpload == VerticalYesNo.NO ? noticeServedDetails.getUnableToUploadReason() : null);

        return noticeTabDetails;
    }

    private static void setPrimaryMethod(NoticeTabDetails noticeTabDetails, MethodRecord primary) {
        noticeTabDetails.setNoticeMethod(primary.method().getLabel());
        NoticeServedDetails primaryDetails = new NoticeServedDetails();
        PrivateLandlordNoticeMethods.setDetailsFor(primaryDetails, primary.method(), primary.details());
        noticeTabDetails.setNoticePersonName(primaryDetails.getPersonName());
        noticeTabDetails.setNoticeEmailAddress(primaryDetails.getEmailAddress());
        noticeTabDetails.setNoticeOtherElectronicDetails(primaryDetails.getOtherElectronicExplanation());
        noticeTabDetails.setNoticeOtherExplanation(primaryDetails.getOtherExplanation());
    }

    private static String formatDate(LocalDate date) {
        return date != null ? date.format(DATE_FORMATTER) : NO_ANSWER;
    }

    private void populateNoticeDetails(
        NoticeTabDetails noticeTabDetails,
        NoticeServedDetails noticeServedDetails,
        PcsCaseEntity pcsCaseEntity
    ) {
        if (noticeServedDetails == null || noticeServedDetails.getServiceMethod() == null) {
            return;
        }

        List<ListValue<Document>> documents = getNoticeStatement(pcsCaseEntity);
        noticeTabDetails.setNoticeDocuments(documents);
        noticeTabDetails.setNoticeUploaded(String.valueOf(noticeServedDetails.getAbleToUploadDocument()));
        noticeTabDetails.setReasonsForNoNoticeDocument(noticeServedDetails.getUnableToUploadReason());

        NoticeServiceMethod method = noticeServedDetails.getServiceMethod();
        noticeTabDetails.setNoticeMethod(method.getLabel());
        applyNoticeMethodDetails(noticeTabDetails, method, noticeServedDetails);

    }

    private void applyNoticeMethodDetails(NoticeTabDetails noticeTabDetails, NoticeServiceMethod method,
                                          NoticeServedDetails noticeServedDetails) {
        switch (method) {
            case FIRST_CLASS_POST -> handleFirstClassPost(noticeTabDetails, noticeServedDetails);
            case DELIVERED_PERMITTED_PLACE -> handleDeliveredPermittedPlace(noticeTabDetails, noticeServedDetails);
            case PERSONALLY_HANDED -> handlePersonallyHanded(noticeTabDetails, noticeServedDetails);
            case EMAIL -> handleEmail(noticeTabDetails, noticeServedDetails);
            case OTHER_ELECTRONIC -> handleOtherElectronic(noticeTabDetails, noticeServedDetails);
            case OTHER -> handleOther(noticeTabDetails, noticeServedDetails);
        }
    }

    private void handleFirstClassPost(NoticeTabDetails noticeTabDetails, NoticeServedDetails noticeServedDetails) {
        LocalDate date = noticeServedDetails.getPostedDate();
        noticeTabDetails.setNoticeDate(date != null ? date.format(DATE_FORMATTER) : NO_ANSWER);
    }

    private void handleDeliveredPermittedPlace(NoticeTabDetails noticeTabDetails,
                                               NoticeServedDetails noticeServedDetails) {
        LocalDate date = noticeServedDetails.getDeliveredDate();
        noticeTabDetails.setNoticeDate(date != null ? date.format(DATE_FORMATTER) : NO_ANSWER);
    }

    private void handlePersonallyHanded(NoticeTabDetails noticeTabDetails, NoticeServedDetails noticeServedDetails) {
        LocalDateTime dateTime = noticeServedDetails.getHandedOverDateTime();
        String name = noticeServedDetails.getPersonName();
        noticeTabDetails.setNoticeDate(dateTime != null ? formatDateTime(dateTime) : NO_ANSWER);
        noticeTabDetails.setNoticePersonName(name != null ? name : NO_ANSWER);
    }

    private void handleEmail(NoticeTabDetails noticeTabDetails, NoticeServedDetails noticeServedDetails) {
        LocalDateTime dateTime = noticeServedDetails.getEmailSentDateTime();
        String emailAddress = noticeServedDetails.getEmailAddress();
        noticeTabDetails.setNoticeDate(dateTime != null ? formatDateTime(dateTime) : NO_ANSWER);
        noticeTabDetails.setNoticeEmailAddress(emailAddress != null ? emailAddress : NO_ANSWER);
    }

    private void handleOtherElectronic(NoticeTabDetails noticeTabDetails, NoticeServedDetails noticeServedDetails) {
        LocalDateTime dateTime = noticeServedDetails.getOtherElectronicDateTime();
        String details = noticeServedDetails.getOtherElectronicExplanation();
        noticeTabDetails.setNoticeDate(dateTime != null ? formatDateTime(dateTime) : NO_ANSWER);
        noticeTabDetails.setNoticeOtherElectronicDetails(details != null ? details : NO_ANSWER);
    }

    private void handleOther(NoticeTabDetails noticeTabDetails, NoticeServedDetails noticeServedDetails) {
        LocalDateTime dateTime = noticeServedDetails.getOtherDateTime();
        String explanation = noticeServedDetails.getOtherExplanation();
        noticeTabDetails.setNoticeDate(dateTime != null ? formatDateTime(dateTime) : NO_ANSWER);
        noticeTabDetails.setNoticeOtherExplanation(explanation != null ? explanation : NO_ANSWER);
    }

    private List<ListValue<Document>> getNoticeStatement(PcsCaseEntity pcsCaseEntity) {
        if (pcsCaseEntity == null || CollectionUtils.isEmpty(pcsCaseEntity.getDocuments())) {
            return List.of();
        }

        return pcsCaseEntity.getDocuments().stream()
            .filter(NoticeDetailsBuilder::isNoticeStatement)
            .filter(DocumentsView::isNotGenAppDocument)
            .filter(DocumentsView::isDescriptionEmpty)
            .map(this::toDocument)
            .toList();
    }

    private static boolean isNoticeStatement(DocumentEntity documentEntity) {
        return documentEntity.getType() == DocumentType.POSSESSION_NOTICE;
    }

    private ListValue<Document> toDocument(DocumentEntity documentEntity) {
        return ListValue.<Document>builder()
            .id(documentEntity.getId().toString())
            .value(
                Document.builder()
                    .url(documentEntity.getUrl())
                    .filename(documentEntity.getFileName())
                    .binaryUrl(documentEntity.getBinaryUrl())
                    .categoryId(documentEntity.getCategoryId())
                    .uploadTimestamp(uploadTimestampProvider.uploadTimestamp(documentEntity))
                    .build()
            ).build();
    }
}
