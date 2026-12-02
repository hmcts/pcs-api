package uk.gov.hmcts.reform.pcs.hearings.config;

import lombok.Data;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;

import uk.gov.hmcts.reform.pcs.hearings.model.HearingLocation;
import uk.gov.hmcts.reform.pcs.hearings.model.IndividualDetails;
import uk.gov.hmcts.reform.pcs.hearings.model.PanelRequirements;
import uk.gov.hmcts.reform.pcs.hearings.model.PartyDetails;
import uk.gov.hmcts.reform.pcs.hearings.model.ServiceHearingValues;

@Data
@Component
@ConfigurationProperties("service-hearing-values")
public class ServiceHearingValuesConfiguration {

    @Value("${hmcts.serviceId}")
    private String hmctsServiceId;
    private boolean caseAdditionalSecurityFlag;
    private boolean caseRestrictedFlag;
    private boolean autoListFlag;
    private boolean hearingInWelshFlag;
    private boolean privateHearingRequiredFlag;
    private boolean hearingIsLinkedFlag;
    private String locationType;
    private List<String> roleTypes;
    private String preferredHearingChannel;
    private int numberOfDaysOffset;
    private int numberOfDaysStartOffset;
    private String hearingType;
    private List<String> hearingChannels;
    private String hearingPriority;

    public ServiceHearingValues getDefaultValues() {
        List<PartyDetails> parties = List.of(
            PartyDetails.builder()
                .individualDetails(IndividualDetails.builder()
                    .preferredHearingChannel(preferredHearingChannel)
                    .build())
                .build()
        );

        return ServiceHearingValues.builder()
            .hmctsServiceID(hmctsServiceId)
            .caseAdditionalSecurityFlag(caseAdditionalSecurityFlag)
            .caseRestrictedFlag(caseRestrictedFlag)
            .autoListFlag(autoListFlag)
            .hearingInWelshFlag(hearingInWelshFlag)
            .privateHearingRequiredFlag(privateHearingRequiredFlag)
            .hearingIsLinkedFlag(hearingIsLinkedFlag)
            .hearingType(hearingType)
            .hearingChannels(hearingChannels)
            .hearingPriorityType(getHearingPriority())
            .hearingLocations(List.of(
                HearingLocation.builder()
                    .locationType(locationType)
                    .build()
            ))
            .panelRequirements(PanelRequirements.builder()
                .roleType(roleTypes)
                .build())
            .parties(parties)
            .build();
    }


}