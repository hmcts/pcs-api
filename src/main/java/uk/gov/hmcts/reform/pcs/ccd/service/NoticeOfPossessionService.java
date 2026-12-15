package uk.gov.hmcts.reform.pcs.ccd.service;

import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.CanUploadNoticeServedDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeServiceMethodEntity;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.List;

@Service
public class NoticeOfPossessionService {

    public NoticeOfPossessionEntity createNoticeOfPossessionEntity(PCSCase pcsCase) {

        if (pcsCase.isPrivateLandlordCase()) {
            return createPrivateLandlordNoticeOfPossessionEntity(pcsCase);
        }

        NoticeOfPossessionEntity noticeOfPossessionEntity = new NoticeOfPossessionEntity();

        YesOrNo noticeServed = getNoticeServed(pcsCase);
        noticeOfPossessionEntity.setNoticeServed(noticeServed);
        if (pcsCase.getLegislativeCountry() == LegislativeCountry.WALES) {
            setWalesNoticeFields(pcsCase, noticeOfPossessionEntity);
        }

        if (noticeServed == YesOrNo.NO) {
            return noticeOfPossessionEntity;
        }

        NoticeServedDetails noticeServedDetails = pcsCase.getNoticeServedDetails();

        NoticeServiceMethod noticeServiceMethod = noticeServedDetails.getServiceMethod();

        noticeOfPossessionEntity.setServingMethod(noticeServiceMethod);
        noticeOfPossessionEntity.setIsAbleToUploadDocument(getIsAbleToUploadDocument(noticeServedDetails));
        if (getIsAbleToUploadDocument(noticeServedDetails) == YesOrNo.NO) {
            noticeOfPossessionEntity.setUnableToUploadReason(noticeServedDetails.getUnableToUploadReason());
        }

        switch (noticeServiceMethod) {
            case FIRST_CLASS_POST ->
                noticeOfPossessionEntity.setNoticeDate(noticeServedDetails.getPostedDate());

            case DELIVERED_PERMITTED_PLACE ->
                noticeOfPossessionEntity.setNoticeDate(noticeServedDetails.getDeliveredDate());

            case PERSONALLY_HANDED -> {
                noticeOfPossessionEntity.setNoticeDateTime(noticeServedDetails.getHandedOverDateTime());
                noticeOfPossessionEntity.setNoticeDetails(noticeServedDetails.getPersonName());
            }
            case EMAIL -> {
                noticeOfPossessionEntity.setNoticeDateTime(noticeServedDetails.getEmailSentDateTime());
                noticeOfPossessionEntity.setNoticeDetails(noticeServedDetails.getEmailAddress());
            }
            case OTHER_ELECTRONIC -> {
                noticeOfPossessionEntity.setNoticeDateTime(noticeServedDetails.getOtherElectronicDateTime());
                noticeOfPossessionEntity
                    .setNoticeDetails(noticeServedDetails.getOtherElectronicExplanation());
            }
            case OTHER -> {
                noticeOfPossessionEntity.setNoticeDateTime(noticeServedDetails.getOtherDateTime());
                noticeOfPossessionEntity.setNoticeDetails(noticeServedDetails.getOtherExplanation());
            }
        }

        return noticeOfPossessionEntity;
    }

    private static NoticeOfPossessionEntity createPrivateLandlordNoticeOfPossessionEntity(PCSCase pcsCase) {
        NoticeOfPossessionEntity noticeOfPossessionEntity = new NoticeOfPossessionEntity();
        boolean wales = pcsCase.getLegislativeCountry() == LegislativeCountry.WALES;
        WalesNoticeDetails walesNoticeDetails = pcsCase.getWalesNoticeDetails();

        YesOrNo noticeServed = getNoticeServed(pcsCase);
        noticeOfPossessionEntity.setNoticeServed(noticeServed);

        if (noticeServed == YesOrNo.NO) {
            noticeOfPossessionEntity.setNoticeStatement(wales
                ? walesNoticeDetails.getNoticeStatement()
                : pcsCase.privateLandlordClaim().getNoticeNotServedReason());
            return noticeOfPossessionEntity;
        }
        if (noticeServed != YesOrNo.YES) {
            return noticeOfPossessionEntity;
        }

        NoticeServedDetails noticeServedDetails = pcsCase.getNoticeServedDetails();
        if (wales) {
            noticeOfPossessionEntity.setNoticeType(walesNoticeDetails.getTypeOfNoticeServed());
        } else if (noticeServedDetails != null) {
            noticeOfPossessionEntity.setNoticeType(noticeServedDetails.noticeTypeDescription());
        }

        if (noticeServedDetails == null) {
            return noticeOfPossessionEntity;
        }

        VerticalYesNo ableToUpload = noticeServedDetails.getPrivateLandlordAbleToUploadDocument();
        if (ableToUpload != null) {
            noticeOfPossessionEntity.setIsAbleToUploadDocument(YesOrNo.from(ableToUpload.toBoolean()));
        }
        if (ableToUpload == VerticalYesNo.NO) {
            noticeOfPossessionEntity.setUnableToUploadReason(noticeServedDetails.getUnableToUploadReason());
        }

        PrivateLandlordNoticeMethods.earliestMethod(noticeServedDetails).ifPresent(primary -> {
            noticeOfPossessionEntity.setServingMethod(primary);
            noticeOfPossessionEntity.setNoticeDate(PrivateLandlordNoticeMethods.dateFor(noticeServedDetails, primary));
            noticeOfPossessionEntity.setNoticeDetails(
                PrivateLandlordNoticeMethods.detailsFor(noticeServedDetails, primary));
        });

        List<NoticeServiceMethod> methods = PrivateLandlordNoticeMethods.tickedMethods(noticeServedDetails);
        for (int i = 0; i < methods.size(); i++) {
            NoticeServiceMethod method = methods.get(i);
            noticeOfPossessionEntity.addServiceMethod(NoticeServiceMethodEntity.builder()
                .method(method)
                .servedDate(PrivateLandlordNoticeMethods.dateFor(noticeServedDetails, method))
                .details(PrivateLandlordNoticeMethods.detailsFor(noticeServedDetails, method))
                .displayOrder(i + 1)
                .build());
        }

        return noticeOfPossessionEntity;
    }

    private static void setWalesNoticeFields(PCSCase pcsCase, NoticeOfPossessionEntity noticeOfPossessionEntity) {
        WalesNoticeDetails walesNoticeDetails = pcsCase.getWalesNoticeDetails();

        noticeOfPossessionEntity.setNoticeType(walesNoticeDetails.getTypeOfNoticeServed());
        noticeOfPossessionEntity.setNoticeStatement(walesNoticeDetails.getNoticeStatement());
    }

    private static YesOrNo getNoticeServed(PCSCase pcsCase) {
        if (pcsCase.getLegislativeCountry() == LegislativeCountry.WALES) {
            WalesNoticeDetails walesNoticeDetails = pcsCase.getWalesNoticeDetails();
            return walesNoticeDetails.getNoticeServed();
        } else {
            return pcsCase.getNoticeServed();
        }
    }

    private static YesOrNo getIsAbleToUploadDocument(NoticeServedDetails noticeServedDetails) {
        if (noticeServedDetails.getAbleToUploadDocument() == CanUploadNoticeServedDocument.Yes) {
            return YesOrNo.YES;
        } else {
            return YesOrNo.NO;
        }
    }
}
