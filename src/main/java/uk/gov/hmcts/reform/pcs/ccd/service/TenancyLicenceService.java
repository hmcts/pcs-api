package uk.gov.hmcts.reform.pcs.ccd.service;

import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.entity.TenancyLicenceEntity;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.Optional;

@Service
public class TenancyLicenceService {

    public TenancyLicenceEntity createTenancyLicenceEntity(PCSCase pcsCase) {

        TenancyLicenceEntity tenancyLicenceEntity = new TenancyLicenceEntity();

        if (!hasTenancyTypeSet(pcsCase)) {
            return null;
        }

        if (pcsCase.getLegislativeCountry() == LegislativeCountry.WALES) {
            OccupationLicenceDetailsWales occupationLicenceDetailsWales = pcsCase.getOccupationLicenceDetailsWales();
            if (occupationLicenceDetailsWales.getOccupationLicenceTypeWales() == null) {
                return null;
            }
            setWalesLicence(occupationLicenceDetailsWales, tenancyLicenceEntity);
        } else {
            TenancyLicenceDetails tenancyLicenceDetails = pcsCase.getTenancyLicenceDetails();
            if (tenancyLicenceDetails.combinedLicenceType() == null) {
                return null;
            }
            setNonWalesLicence(tenancyLicenceDetails, tenancyLicenceEntity);
        }

        setRentDetails(pcsCase, tenancyLicenceEntity);

        return tenancyLicenceEntity;
    }

    private boolean hasTenancyTypeSet(PCSCase pcsCase) {
        if (pcsCase.getLegislativeCountry() == LegislativeCountry.WALES) {
            return Optional.ofNullable(pcsCase.getOccupationLicenceDetailsWales())
                .map(OccupationLicenceDetailsWales::getOccupationLicenceTypeWales)
                .isPresent();
        } else {
            return Optional.ofNullable(pcsCase.getTenancyLicenceDetails())
                .map(TenancyLicenceDetails::combinedLicenceType)
                .isPresent();
        }
    }

    private void setWalesLicence(OccupationLicenceDetailsWales occupationLicenceDetails,
                                 TenancyLicenceEntity tenancyLicenceEntity) {

        OccupationLicenceTypeWales occupationLicenceType = occupationLicenceDetails.getOccupationLicenceTypeWales();

        CombinedLicenceType combinedLicenceType = getCombinedLicenceType(occupationLicenceType);
        setTenancyType(tenancyLicenceEntity, combinedLicenceType);
        if (combinedLicenceType == CombinedLicenceType.OTHER) {
            tenancyLicenceEntity.setOtherTypeDetails(occupationLicenceDetails.getOtherLicenceTypeDetails());
        }

        VerticalYesNo hasCopyOfLicence = occupationLicenceDetails.getHasCopyOfLicence();
        tenancyLicenceEntity.setHasCopyOfTenancyLicence(hasCopyOfLicence);
        if (hasCopyOfLicence == VerticalYesNo.NO) {
            tenancyLicenceEntity.setReasonsForNoTenancyLicence(
                occupationLicenceDetails.getReasonsForNoLicenceDocuments()
            );
        }

        tenancyLicenceEntity.setStartDate(occupationLicenceDetails.getLicenceStartDate());
    }

    private void setNonWalesLicence(TenancyLicenceDetails tenancyLicenceDetails,
                                    TenancyLicenceEntity tenancyLicenceEntity) {

        CombinedLicenceType combinedLicenceType = tenancyLicenceDetails.combinedLicenceType();
        setTenancyType(tenancyLicenceEntity, combinedLicenceType);
        if (combinedLicenceType == CombinedLicenceType.OTHER) {
            tenancyLicenceEntity.setOtherTypeDetails(tenancyLicenceDetails.getDetailsOfOtherTypeOfTenancyLicence());
        }

        VerticalYesNo hasCopyOfTenancyLicence = tenancyLicenceDetails.getHasCopyOfTenancyLicence();
        tenancyLicenceEntity.setHasCopyOfTenancyLicence(hasCopyOfTenancyLicence);
        if (hasCopyOfTenancyLicence == VerticalYesNo.NO) {
            tenancyLicenceEntity.setReasonsForNoTenancyLicence(
                tenancyLicenceDetails.getReasonsForNoTenancyLicenceDocuments()
            );
        }

        tenancyLicenceEntity.setStartDate(tenancyLicenceDetails.getTenancyLicenceDate());
    }

    private void setRentDetails(PCSCase pcsCase, TenancyLicenceEntity tenancyLicenceEntity) {
        RentDetails rentDetails = pcsCase.getRentDetails();

        if (rentDetails != null && rentDetails.getFrequency() != null) {
            tenancyLicenceEntity.setRentAmount(rentDetails.getCurrentRent());
            tenancyLicenceEntity.setRentPerDay(DailyRentCalculator.dailyCharge(rentDetails));

            tenancyLicenceEntity.setRentFrequency(rentDetails.getFrequency());
            if (rentDetails.getFrequency() == RentPaymentFrequency.OTHER) {
                tenancyLicenceEntity.setOtherRentFrequency(rentDetails.getOtherFrequency());
            } else {
                tenancyLicenceEntity.setCalculatedDailyRentCorrect(rentDetails.getPerDayCorrect());
            }

        }
    }

    /**
     * Dual-writes the tenancy type: the legacy {@code type} enum column (kept as the transition
     * fallback) and the new {@code tenancy_type_key} MRD key column. Removed in a later cleanup ticket.
     */
    private void setTenancyType(TenancyLicenceEntity tenancyLicenceEntity, CombinedLicenceType combinedLicenceType) {
        tenancyLicenceEntity.setType(combinedLicenceType);
        tenancyLicenceEntity.setTenancyTypeKey(combinedLicenceType != null ? combinedLicenceType.getMrdKey() : null);
    }

    private CombinedLicenceType getCombinedLicenceType(OccupationLicenceTypeWales occupationLicenceType) {
        return occupationLicenceType != null ? occupationLicenceType.getCombinedLicenceType() : null;
    }

}
