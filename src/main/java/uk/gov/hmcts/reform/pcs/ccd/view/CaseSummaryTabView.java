package uk.gov.hmcts.reform.pcs.ccd.view;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.shared.GroundsForPossessionTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.summary.NoticeTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.shared.OccupationContractOrLicenceTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.shared.ReasonsForPossessionTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.summary.SummaryTab;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.summary.TenancyTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.view.PrivateLandlordNoticeRecords.Methods;
import uk.gov.hmcts.reform.pcs.ccd.view.builder.AdditionalDefendantInformationTabDetailsBuilder;
import uk.gov.hmcts.reform.pcs.ccd.view.builder.ClaimantInformationTabDetailsBuilder;
import uk.gov.hmcts.reform.pcs.ccd.view.builder.DefendantInformationTabDetailsBuilder;
import uk.gov.hmcts.reform.pcs.ccd.view.builder.GroundsBuilder;
import uk.gov.hmcts.reform.pcs.ccd.view.builder.ReasonsForPossessionTabDetailsBuilder;
import uk.gov.hmcts.reform.pcs.ccd.view.builder.RentArrearsTabDetailsBuilder;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

import static uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabUtil.formatSummaryDate;
import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

@AllArgsConstructor
@Component
public class CaseSummaryTabView {

    private static final DateTimeFormatter SUMMARY_DATE_TIME_FORMATTER =
        DateTimeFormatter.ofPattern("dd/MM/yyyy, h:mm:ssa", Locale.UK);
    private static final DateTimeFormatter SUBMITTED_DATE_FORMATTER =
        DateTimeFormatter.ofPattern("d MMMM yyyy, h:mm:ssa", Locale.UK);

    private final GroundsBuilder groundsBuilder;
    private final RentArrearsTabDetailsBuilder rentArrearsTabDetailsBuilder;
    private final ReasonsForPossessionTabDetailsBuilder reasonsForPossessionTabDetailsBuilder;
    private final ClaimantInformationTabDetailsBuilder claimantInformationTabDetailsBuilder;
    private final DefendantInformationTabDetailsBuilder defendantInformationTabDetailsBuilder;
    private final AdditionalDefendantInformationTabDetailsBuilder additionalDefendantInformationTabDetailsBuilder;

    public SummaryTab buildSummaryTab(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        ReasonsForPossessionTabDetails reasonsForPossession =
            reasonsForPossessionTabDetailsBuilder.buildSummaryReasonsForPossession(pcsCase);
        String dateSubmitted = formatSubmittedDate(pcsCase.getDateSubmitted());
        TenancyTabDetails tenancyDetails = buildTenancyTabDetails(pcsCase);
        boolean walesClaim = isWalesClaim(pcsCase);

        return SummaryTab.builder()
            .repossessedPropertyAddress(pcsCase.getPropertyAddress())
            .groundsForPossession(GroundsForPossessionTabDetails.builder()
                                      .grounds(groundsBuilder.getGrounds(pcsCase))
                                      .build())
            .reasonsForPossession(reasonsForPossession)
            .dateClaimSubmitted(dateSubmitted)
            .claimantDetails(claimantInformationTabDetailsBuilder.createSummaryClaimantTabDetails(pcsCase))
            .defendantDetails(defendantInformationTabDetailsBuilder.buildSummaryDefendantOneDetails(pcsCase))
            .additionalDefendants(
                additionalDefendantInformationTabDetailsBuilder.buildSummaryAdditionalDefendantsDetails(pcsCase)
            )
            .rentArrearsDetails(rentArrearsTabDetailsBuilder.buildRentArrearsTabDetails(pcsCase, pcsCaseEntity))
            .tenancyDetails(walesClaim ? null : tenancyDetails)
            .occupationContractOrLicenceDetails(
                walesClaim ? buildOccupationContractOrLicenceTabDetails(tenancyDetails) : null
            )
            .noticeDetails(buildNoticeTabDetails(pcsCase, pcsCaseEntity))
            .build();
    }

    private boolean isWalesClaim(PCSCase pcsCase) {
        return pcsCase.getLegislativeCountry() == LegislativeCountry.WALES;
    }

    private OccupationContractOrLicenceTabDetails buildOccupationContractOrLicenceTabDetails(
        TenancyTabDetails tenancyDetails) {
        if (tenancyDetails == null) {
            return null;
        }

        return OccupationContractOrLicenceTabDetails.builder()
            .agreementType(tenancyDetails.getAgreementType())
            .agreementTypeDescription(tenancyDetails.getAgreementTypeDescription())
            .agreementStartDate(tenancyDetails.getAgreementStartDate())
            .build();
    }

    private String formatSubmittedDate(LocalDateTime dateSubmitted) {
        if (dateSubmitted == null) {
            return null;
        }

        LocalDateTime ukDateSubmitted = dateSubmitted
            .atZone(ZoneId.systemDefault())
            .withZoneSameInstant(UK_ZONE_ID)
            .toLocalDateTime();

        return ukDateSubmitted.format(SUBMITTED_DATE_FORMATTER).replace("am", "AM").replace("pm", "PM");
    }

    private TenancyTabDetails buildTenancyTabDetails(PCSCase pcsCase) {
        TenancyLicenceDetails tenancyLicenceDetails = pcsCase.getTenancyLicenceDetails();
        OccupationLicenceDetailsWales occupationLicenceDetailsWales = pcsCase.getOccupationLicenceDetailsWales();

        if ((tenancyLicenceDetails == null || tenancyLicenceDetails.combinedLicenceType() == null)
            && (occupationLicenceDetailsWales == null
            || occupationLicenceDetailsWales.getOccupationLicenceTypeWales() == null)) {
            return null;
        }

        String agreementType = tenancyLicenceDetails != null && tenancyLicenceDetails.combinedLicenceType() != null
            ? getAgreementType(tenancyLicenceDetails)
            : getOccupationLicenceAgreementType(occupationLicenceDetailsWales);
        String agreementTypeDescription = tenancyLicenceDetails != null
            && tenancyLicenceDetails.combinedLicenceType() != null
            ? getAgreementTypeDescription(tenancyLicenceDetails)
            : getOccupationLicenceAgreementTypeDescription(occupationLicenceDetailsWales);
        String agreementStartDate = tenancyLicenceDetails != null
            && tenancyLicenceDetails.getTenancyLicenceDate() != null
            ? formatSummaryDate(tenancyLicenceDetails.getTenancyLicenceDate())
            : getOccupationLicenceStartDate(occupationLicenceDetailsWales);

        return TenancyTabDetails.builder()
            .agreementType(agreementType)
            .agreementTypeDescription(agreementTypeDescription)
            .agreementStartDate(agreementStartDate)
            .build();
    }

    private String getAgreementTypeDescription(TenancyLicenceDetails tenancyLicenceDetails) {
        return tenancyLicenceDetails.otherTenancyTypeDetails();
    }

    private String getAgreementType(TenancyLicenceDetails tenancyLicenceDetails) {
        return tenancyLicenceDetails.tenancyTypeLabel();
    }

    private String getOccupationLicenceAgreementType(OccupationLicenceDetailsWales occupationLicenceDetailsWales) {
        return occupationLicenceDetailsWales.getOccupationLicenceTypeWales().getLabel();
    }

    private String getOccupationLicenceAgreementTypeDescription(
        OccupationLicenceDetailsWales occupationLicenceDetailsWales) {
        if (occupationLicenceDetailsWales != null
            && occupationLicenceDetailsWales.getOccupationLicenceTypeWales() == OccupationLicenceTypeWales.OTHER) {
            return occupationLicenceDetailsWales.getOtherLicenceTypeDetails();
        }

        return null;
    }

    private String getOccupationLicenceStartDate(OccupationLicenceDetailsWales occupationLicenceDetailsWales) {
        if (occupationLicenceDetailsWales == null) {
            return null;
        }

        return formatSummaryDate(occupationLicenceDetailsWales.getLicenceStartDate());
    }

    private NoticeTabDetails buildNoticeTabDetails(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        NoticeServedDetails noticeServedDetails = pcsCase.getNoticeServedDetails();
        if (noticeServedDetails == null) {
            return null;
        }
        if (pcsCase.isPrivateLandlordCase()) {
            return buildPrivateLandlordNoticeTabDetails(pcsCase, noticeServedDetails, pcsCaseEntity);
        }

        String noticeServedDate = getNoticeServedDate(noticeServedDetails);
        if (noticeServedDate == null) {
            return null;
        }

        return NoticeTabDetails.builder()
            .noticeServedDate(noticeServedDate)
            .build();
    }

    private NoticeTabDetails buildPrivateLandlordNoticeTabDetails(PCSCase pcsCase,
                                                                  NoticeServedDetails noticeServedDetails,
                                                                  PcsCaseEntity pcsCaseEntity) {
        if (!isNoticeServed(pcsCase)) {
            return null;
        }
        Methods methods = PrivateLandlordNoticeRecords.of(noticeServedDetails, pcsCaseEntity);
        String noticeServedDate = methods.primary()
            .map(primary -> formatSummaryDate(primary.date()))
            .orElse(null);
        String noticeMethods = methods.all().stream()
            .map(method -> method.method().getLabel())
            .collect(Collectors.joining(", "));

        if (noticeServedDate == null && noticeMethods.isEmpty()) {
            return null;
        }

        return NoticeTabDetails.builder()
            .noticeServedDate(noticeServedDate)
            .noticeMethod(noticeMethods.isEmpty() ? null : noticeMethods)
            .build();
    }

    private static boolean isNoticeServed(PCSCase pcsCase) {
        YesOrNo noticeServed = pcsCase.getLegislativeCountry() == LegislativeCountry.WALES
            ? Optional.ofNullable(pcsCase.getWalesNoticeDetails())
                .map(WalesNoticeDetails::getNoticeServed).orElse(null)
            : pcsCase.getNoticeServed();
        return noticeServed == YesOrNo.YES;
    }

    private String getNoticeServedDate(NoticeServedDetails noticeServedDetails) {
        NoticeServiceMethod noticeServiceMethod = noticeServedDetails.getServiceMethod();
        if (noticeServiceMethod == null) {
            return null;
        }

        return switch (noticeServiceMethod) {
            case FIRST_CLASS_POST -> formatSummaryDate(noticeServedDetails.getPostedDate());
            case DELIVERED_PERMITTED_PLACE -> formatSummaryDate(noticeServedDetails.getDeliveredDate());
            case PERSONALLY_HANDED -> formatSummaryDateTime(noticeServedDetails.getHandedOverDateTime());
            case EMAIL -> formatSummaryDateTime(noticeServedDetails.getEmailSentDateTime());
            case OTHER_ELECTRONIC -> formatSummaryDateTime(noticeServedDetails.getOtherElectronicDateTime());
            case OTHER -> formatSummaryDateTime(noticeServedDetails.getOtherDateTime());
        };
    }

    private String formatSummaryDateTime(LocalDateTime dateTime) {
        if (dateTime == null) {
            return null;
        }

        return dateTime.format(SUMMARY_DATE_TIME_FORMATTER).replace("am", "AM").replace("pm", "PM");
    }
}
