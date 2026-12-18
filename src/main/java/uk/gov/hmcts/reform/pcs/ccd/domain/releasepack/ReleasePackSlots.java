package uk.gov.hmcts.reform.pcs.ccd.domain.releasepack;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.ReleasePackAccess;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicMultiSelectStringList;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.DynamicMultiSelectList;

/**
 * The recipients of each pack chosen on the Release Pack event, one numbered slot per pack. Separate fields rather
 * than a collection, so ExUI shows no Add new or Remove and Check your answers shows a row per pack, labelled with
 * the pack's name. A slot with no pack name is hidden.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonNaming(PropertyNamingStrategies.UpperCamelCaseStrategy.class)
public class ReleasePackSlots {

    @CCD(searchable = false, access = {ReleasePackAccess.class})
    private String pack1Code;

    @CCD(searchable = false, access = {ReleasePackAccess.class})
    private String pack1Name;

    @CCD(
        label = "${releasePack_Pack1Name}",
        typeOverride = DynamicMultiSelectList,
        searchable = false,
        access = {ReleasePackAccess.class}
    )
    private DynamicMultiSelectStringList pack1Recipients;

    @CCD(searchable = false, access = {ReleasePackAccess.class})
    private String pack2Code;

    @CCD(searchable = false, access = {ReleasePackAccess.class})
    private String pack2Name;

    @CCD(
        label = "${releasePack_Pack2Name}",
        typeOverride = DynamicMultiSelectList,
        searchable = false,
        access = {ReleasePackAccess.class}
    )
    private DynamicMultiSelectStringList pack2Recipients;

    @CCD(searchable = false, access = {ReleasePackAccess.class})
    private String pack3Code;

    @CCD(searchable = false, access = {ReleasePackAccess.class})
    private String pack3Name;

    @CCD(
        label = "${releasePack_Pack3Name}",
        typeOverride = DynamicMultiSelectList,
        searchable = false,
        access = {ReleasePackAccess.class}
    )
    private DynamicMultiSelectStringList pack3Recipients;

    @CCD(searchable = false, access = {ReleasePackAccess.class})
    private String pack4Code;

    @CCD(searchable = false, access = {ReleasePackAccess.class})
    private String pack4Name;

    @CCD(
        label = "${releasePack_Pack4Name}",
        typeOverride = DynamicMultiSelectList,
        searchable = false,
        access = {ReleasePackAccess.class}
    )
    private DynamicMultiSelectStringList pack4Recipients;

    @CCD(searchable = false, access = {ReleasePackAccess.class})
    private String pack5Code;

    @CCD(searchable = false, access = {ReleasePackAccess.class})
    private String pack5Name;

    @CCD(
        label = "${releasePack_Pack5Name}",
        typeOverride = DynamicMultiSelectList,
        searchable = false,
        access = {ReleasePackAccess.class}
    )
    private DynamicMultiSelectStringList pack5Recipients;

    @CCD(searchable = false, access = {ReleasePackAccess.class})
    private String pack6Code;

    @CCD(searchable = false, access = {ReleasePackAccess.class})
    private String pack6Name;

    @CCD(
        label = "${releasePack_Pack6Name}",
        typeOverride = DynamicMultiSelectList,
        searchable = false,
        access = {ReleasePackAccess.class}
    )
    private DynamicMultiSelectStringList pack6Recipients;

    @CCD(searchable = false, access = {ReleasePackAccess.class})
    private String pack7Code;

    @CCD(searchable = false, access = {ReleasePackAccess.class})
    private String pack7Name;

    @CCD(
        label = "${releasePack_Pack7Name}",
        typeOverride = DynamicMultiSelectList,
        searchable = false,
        access = {ReleasePackAccess.class}
    )
    private DynamicMultiSelectStringList pack7Recipients;

    @CCD(searchable = false, access = {ReleasePackAccess.class})
    private String pack8Code;

    @CCD(searchable = false, access = {ReleasePackAccess.class})
    private String pack8Name;

    @CCD(
        label = "${releasePack_Pack8Name}",
        typeOverride = DynamicMultiSelectList,
        searchable = false,
        access = {ReleasePackAccess.class}
    )
    private DynamicMultiSelectStringList pack8Recipients;

    @CCD(searchable = false, access = {ReleasePackAccess.class})
    private String pack9Code;

    @CCD(searchable = false, access = {ReleasePackAccess.class})
    private String pack9Name;

    @CCD(
        label = "${releasePack_Pack9Name}",
        typeOverride = DynamicMultiSelectList,
        searchable = false,
        access = {ReleasePackAccess.class}
    )
    private DynamicMultiSelectStringList pack9Recipients;

    @CCD(searchable = false, access = {ReleasePackAccess.class})
    private String pack10Code;

    @CCD(searchable = false, access = {ReleasePackAccess.class})
    private String pack10Name;

    @CCD(
        label = "${releasePack_Pack10Name}",
        typeOverride = DynamicMultiSelectList,
        searchable = false,
        access = {ReleasePackAccess.class}
    )
    private DynamicMultiSelectStringList pack10Recipients;

    /** The slot's pack code, counting slots from 0. */
    @JsonIgnore
    public String packCode(int slot) {
        return ReleasePackSlotFields.PACK_CODES.get(slot).get(this);
    }

    @JsonIgnore
    public String packName(int slot) {
        return ReleasePackSlotFields.PACK_NAMES.get(slot).get(this);
    }

    @JsonIgnore
    public DynamicMultiSelectStringList recipients(int slot) {
        return ReleasePackSlotFields.RECIPIENTS.get(slot).get(this);
    }

    public void setSlot(int slot, String packCode, String packName, DynamicMultiSelectStringList recipients) {
        ReleasePackSlotFields.SET_PACK_CODES.get(slot).accept(this, packCode);
        ReleasePackSlotFields.SET_PACK_NAMES.get(slot).accept(this, packName);
        ReleasePackSlotFields.SET_RECIPIENTS.get(slot).accept(this, recipients);
    }
}
