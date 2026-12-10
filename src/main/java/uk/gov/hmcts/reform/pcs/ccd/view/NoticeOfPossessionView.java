package uk.gov.hmcts.reform.pcs.ccd.view;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.CanUploadNoticeServedDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeServiceMethodEntity;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class NoticeOfPossessionView {

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        getMainClaim(pcsCaseEntity).ifPresent(claim -> {
            NoticeOfPossessionEntity noticeOfPossession = claim.getNoticeOfPossession();
            if (noticeOfPossession != null) {
                boolean privateLandlord = claim.isPrivateLandlordClaim();
                setNoticeOfPossessionFields(pcsCase, noticeOfPossession, privateLandlord);
                if (privateLandlord) {
                    setPrivateLandlordFields(pcsCase, noticeOfPossession);
                }
            }
        });
    }

    private void setNoticeOfPossessionFields(PCSCase pcsCase, NoticeOfPossessionEntity noticeOfPossessionEntity,
                                           boolean privateLandlord) {
        NoticeServedDetails noticeServedDetails = new NoticeServedDetails();

        NoticeServiceMethod servingMethod = noticeOfPossessionEntity.getServingMethod();
        noticeServedDetails.setServiceMethod(servingMethod);
        if (!privateLandlord) {
            setAbletoUploadDocument(noticeServedDetails, noticeOfPossessionEntity);
        }
        noticeServedDetails.setUnableToUploadReason(noticeOfPossessionEntity.getUnableToUploadReason());

        if (pcsCase.getLegislativeCountry() == LegislativeCountry.WALES) {
            WalesNoticeDetails walesNoticeDetails = WalesNoticeDetails.builder()
                .noticeServed(noticeOfPossessionEntity.getNoticeServed())
                .typeOfNoticeServed(noticeOfPossessionEntity.getNoticeType())
                .noticeStatement(noticeOfPossessionEntity.getNoticeStatement())
                .build();

            pcsCase.setWalesNoticeDetails(walesNoticeDetails);
        } else {
            pcsCase.setNoticeServed(noticeOfPossessionEntity.getNoticeServed());
        }

        if (servingMethod != null && privateLandlord) {
            setPrimaryMethodFields(noticeServedDetails, noticeOfPossessionEntity, servingMethod);
        } else if (servingMethod != null) {
            switch (servingMethod) {
                case FIRST_CLASS_POST -> {
                    noticeServedDetails.setPostedDate(noticeOfPossessionEntity.getNoticeDate());
                }
                case DELIVERED_PERMITTED_PLACE -> {
                    noticeServedDetails.setDeliveredDate(noticeOfPossessionEntity.getNoticeDate());
                }
                case PERSONALLY_HANDED -> {
                    noticeServedDetails.setHandedOverDateTime(noticeOfPossessionEntity.getNoticeDateTime());
                    noticeServedDetails.setPersonName(noticeOfPossessionEntity.getNoticeDetails());
                }
                case EMAIL -> {
                    noticeServedDetails.setEmailSentDateTime(noticeOfPossessionEntity.getNoticeDateTime());
                    noticeServedDetails.setEmailAddress(noticeOfPossessionEntity.getNoticeDetails());
                }
                case OTHER_ELECTRONIC -> {
                    noticeServedDetails.setOtherElectronicDateTime(noticeOfPossessionEntity.getNoticeDateTime());
                    noticeServedDetails.setOtherElectronicExplanation(noticeOfPossessionEntity.getNoticeDetails());
                }
                case OTHER -> {
                    noticeServedDetails.setOtherDateTime(noticeOfPossessionEntity.getNoticeDateTime());
                    noticeServedDetails.setOtherExplanation(noticeOfPossessionEntity.getNoticeDetails());
                }
            }
        }

        pcsCase.setNoticeServedDetails(noticeServedDetails);
    }

    private static void setPrivateLandlordFields(PCSCase pcsCase, NoticeOfPossessionEntity noticeOfPossessionEntity) {
        if (pcsCase.getLegislativeCountry() != LegislativeCountry.WALES) {
            pcsCase.setNoticeNotServedReason(noticeOfPossessionEntity.getNoticeStatement());
        }

        NoticeServedDetails noticeServedDetails = pcsCase.getNoticeServedDetails();
        if (noticeOfPossessionEntity.getIsAbleToUploadDocument() != null) {
            noticeServedDetails.setPrivateLandlordAbleToUploadDocument(
                VerticalYesNo.from(noticeOfPossessionEntity.getIsAbleToUploadDocument() == YesOrNo.YES));
        }

        List<NoticeServiceMethodEntity> serviceMethods = noticeOfPossessionEntity.getServiceMethods();
        if (serviceMethods == null || serviceMethods.isEmpty()) {
            return;
        }
        Set<NoticeServiceMethod> methods = EnumSet.noneOf(NoticeServiceMethod.class);
        serviceMethods.stream()
            .map(NoticeServiceMethodEntity::getMethod)
            .filter(Objects::nonNull)
            .forEach(methods::add);
        noticeServedDetails.setServiceMethods(methods);
    }

    /**
     * The defendant pages read one method, its date and its details. A private landlord records a date only, so it
     * goes in a date field the pages read first for every method; the other methods stay on the notice rows.
     */
    private static void setPrimaryMethodFields(NoticeServedDetails noticeServedDetails,
                                               NoticeOfPossessionEntity noticeOfPossessionEntity,
                                               NoticeServiceMethod servingMethod) {
        LocalDate date = noticeOfPossessionEntity.getNoticeDate();
        String details = noticeOfPossessionEntity.getNoticeDetails();
        if (servingMethod == NoticeServiceMethod.DELIVERED_PERMITTED_PLACE) {
            noticeServedDetails.setDeliveredDate(date);
        } else {
            noticeServedDetails.setPostedDate(date);
        }
        switch (servingMethod) {
            case PERSONALLY_HANDED -> noticeServedDetails.setPersonName(details);
            case EMAIL -> noticeServedDetails.setEmailAddress(details);
            case OTHER_ELECTRONIC -> noticeServedDetails.setOtherElectronicExplanation(details);
            case OTHER -> noticeServedDetails.setOtherExplanation(details);
            default -> { }
        }
    }

    private static Optional<ClaimEntity> getMainClaim(PcsCaseEntity pcsCaseEntity) {
        return pcsCaseEntity.getClaims().stream()
            .findFirst();
    }

    private static void setAbletoUploadDocument(NoticeServedDetails noticeServedDetails,
                                                NoticeOfPossessionEntity noticeOfPossessionEntity) {
        if (noticeOfPossessionEntity.getIsAbleToUploadDocument() != null) {
            noticeServedDetails.setAbleToUploadDocument(noticeOfPossessionEntity.getIsAbleToUploadDocument()
                    .equals(YesOrNo.YES) ? CanUploadNoticeServedDocument.Yes : CanUploadNoticeServedDocument.No);
        }
    }
}
