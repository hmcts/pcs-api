package uk.gov.hmcts.reform.pcs.ccd.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.FieldType;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseworkerReadAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CitizenReadAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.DefendantReadAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.InternalDocumentMoveAccess;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.Email;
import static uk.gov.hmcts.ccd.sdk.type.FieldType.MultiSelectList;
import static uk.gov.hmcts.ccd.sdk.type.FieldType.TextArea;

@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonNaming(PropertyNamingStrategies.UpperCamelCaseStrategy.class)
public class NoticeServedDetails {

    // Notice Details fields
    @CCD(
            label = "How did you serve the notice?",
            access = {DefendantReadAccess.class, CitizenReadAccess.class}
    )
    private NoticeServiceMethod serviceMethod;

    /**
     * A private landlord's claim records every method the notice was served by, each with a date only.
     */
    @CCD(
            label = "How did you serve the notice?",
            hint = "Select all that apply",
            typeOverride = MultiSelectList,
            typeParameterOverride = "NoticeServiceMethod",
            access = {DefendantReadAccess.class, CitizenReadAccess.class}
    )
    private Set<NoticeServiceMethod> serviceMethods;

    // Date fields for different service methods
    @CCD(
            label = "Date the document was posted",
            hint = "For example, 16 4 2021",
            access = {DefendantReadAccess.class, CitizenReadAccess.class}
    )
    private LocalDate postedDate;

    @CCD(
            label = "Date the document was delivered",
            hint = "For example, 16 4 2021",
            access = {DefendantReadAccess.class, CitizenReadAccess.class}
    )
    private LocalDate deliveredDate;

    @CCD(
            label = "Date and time the document was handed over",
            hint = "For example, 16 4 2021, 11 15",
            access = {DefendantReadAccess.class, CitizenReadAccess.class}
    )
    private LocalDateTime handedOverDateTime;

    @CCD(
            label = "Date and time the document was emailed",
            hint = "For example, 16 4 2021, 11 15",
            access = {DefendantReadAccess.class, CitizenReadAccess.class}
    )
    private LocalDateTime emailSentDateTime;

    @CCD(
            label = "Date and time the message was sent",
            hint = "For example, 16 4 2021, 11 15",
            access = {DefendantReadAccess.class, CitizenReadAccess.class}
    )
    private LocalDateTime otherElectronicDateTime;

    @CCD(
            label = "Date and time the document was served",
            hint = "For example, 16 4 2021, 11 15",
            access = {DefendantReadAccess.class, CitizenReadAccess.class}
    )
    private LocalDateTime otherDateTime;

    @CCD(
            label = "Date the document was handed over",
            hint = "For example, 16 4 2021",
            access = {DefendantReadAccess.class, CitizenReadAccess.class}
    )
    private LocalDate handedOverDate;

    @CCD(
            label = "Date the document was emailed",
            hint = "For example, 16 4 2021",
            access = {DefendantReadAccess.class, CitizenReadAccess.class}
    )
    private LocalDate emailSentDate;

    @CCD(
            label = "Date the message was sent",
            hint = "For example, 16 4 2021",
            access = {DefendantReadAccess.class, CitizenReadAccess.class}
    )
    private LocalDate otherElectronicDate;

    @CCD(
            label = "Date the document was served",
            hint = "For example, 16 4 2021",
            access = {DefendantReadAccess.class, CitizenReadAccess.class}
    )
    private LocalDate otherDate;

    // Text fields for different service methods
    @CCD(
            label = "Name of person the document was left with",
            access = {DefendantReadAccess.class, CitizenReadAccess.class}
    )
    private String personName;

    @CCD(
            label = "What email address was the document sent to?",
            hint = "For example, name@example.com",
            typeOverride = Email,
            access = {DefendantReadAccess.class, CitizenReadAccess.class}
    )
    private String emailAddress;

    @CCD(
            hint = "Give details of how the notice was served. You can enter up to 250 characters",
            typeOverride = TextArea,
            access = {DefendantReadAccess.class, CitizenReadAccess.class}
    )
    private String otherExplanation;

    @CCD(
            label = "Give details of how the notice was served",
            hint = "You can enter up to 250 characters",
            typeOverride = TextArea,
            access = {DefendantReadAccess.class, CitizenReadAccess.class}
    )
    private String otherElectronicExplanation;

    @CCD(
            label = "Are you able to upload a copy of the notice you served?",
            hint = "If you’ve served multiple notices, only upload one here. You can upload the other "
            + "copies and explain why you served multiple notices later on when we ask about additional reasons for "
            + "possession and whether you have other documents to upload"
    )
    private CanUploadNoticeServedDocument ableToUploadDocument;

    @CCD(
            label = "Are you able to upload a copy of the notice you served?",
            hint = "If you’ve served multiple notices, only upload one here. You can upload the other "
            + "copies and explain why you served multiple notices later on when we ask about additional reasons for "
            + "possession and whether you have other documents to upload"
    )
    private VerticalYesNo privateLandlordAbleToUploadDocument;

    @CCD(
            label = "Upload a copy of the notice served",
            hint = "Upload a document to the system",
            typeOverride = FieldType.Collection,
            typeParameterOverride = "Document",
            access = {CaseworkerReadAccess.class, DefendantReadAccess.class, CitizenReadAccess.class,
                InternalDocumentMoveAccess.class}
    )
    private List<ListValue<Document>> documents;

    @CCD(
            label = "Why can you not upload a copy of the notice you served?",
            typeOverride = TextArea
    )
    private String unableToUploadReason;

    @CCD(label = "What type of notice did you serve?")
    private NoticeType noticeType;

    @CCD(label = "What type of notice did you serve?", max = 60)
    private String otherNoticeTypeDetails;

    /**
     * The type of notice served in England: the details given for an "Other" type, otherwise the type's name.
     */
    @JsonIgnore
    public String noticeTypeDescription() {
        if (noticeType == null) {
            return null;
        }
        if (noticeType == NoticeType.OTHER && StringUtils.isNotBlank(otherNoticeTypeDetails)) {
            return otherNoticeTypeDetails;
        }
        return noticeType.getLabel();
    }
}
