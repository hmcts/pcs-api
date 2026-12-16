package uk.gov.hmcts.reform.pcs.ccd.domain.releasepack;

import uk.gov.hmcts.ccd.sdk.api.TypedPropertyGetter;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicMultiSelectStringList;

import java.util.List;
import java.util.function.BiConsumer;

/**
 * The {@link ReleasePackSlots} fields by slot number, kept out of that class so they are not read as CCD fields.
 */
public final class ReleasePackSlotFields {

    public static final int MAX_PACKS = 10;

    public static final List<TypedPropertyGetter<ReleasePackSlots, String>> PACK_CODES = List.of(
        ReleasePackSlots::getPack1Code,
        ReleasePackSlots::getPack2Code,
        ReleasePackSlots::getPack3Code,
        ReleasePackSlots::getPack4Code,
        ReleasePackSlots::getPack5Code,
        ReleasePackSlots::getPack6Code,
        ReleasePackSlots::getPack7Code,
        ReleasePackSlots::getPack8Code,
        ReleasePackSlots::getPack9Code,
        ReleasePackSlots::getPack10Code
    );

    public static final List<TypedPropertyGetter<ReleasePackSlots, String>> PACK_NAMES = List.of(
        ReleasePackSlots::getPack1Name,
        ReleasePackSlots::getPack2Name,
        ReleasePackSlots::getPack3Name,
        ReleasePackSlots::getPack4Name,
        ReleasePackSlots::getPack5Name,
        ReleasePackSlots::getPack6Name,
        ReleasePackSlots::getPack7Name,
        ReleasePackSlots::getPack8Name,
        ReleasePackSlots::getPack9Name,
        ReleasePackSlots::getPack10Name
    );

    public static final List<TypedPropertyGetter<ReleasePackSlots, DynamicMultiSelectStringList>> RECIPIENTS = List.of(
        ReleasePackSlots::getPack1Recipients,
        ReleasePackSlots::getPack2Recipients,
        ReleasePackSlots::getPack3Recipients,
        ReleasePackSlots::getPack4Recipients,
        ReleasePackSlots::getPack5Recipients,
        ReleasePackSlots::getPack6Recipients,
        ReleasePackSlots::getPack7Recipients,
        ReleasePackSlots::getPack8Recipients,
        ReleasePackSlots::getPack9Recipients,
        ReleasePackSlots::getPack10Recipients
    );

    static final List<BiConsumer<ReleasePackSlots, String>> SET_PACK_CODES = List.of(
        ReleasePackSlots::setPack1Code,
        ReleasePackSlots::setPack2Code,
        ReleasePackSlots::setPack3Code,
        ReleasePackSlots::setPack4Code,
        ReleasePackSlots::setPack5Code,
        ReleasePackSlots::setPack6Code,
        ReleasePackSlots::setPack7Code,
        ReleasePackSlots::setPack8Code,
        ReleasePackSlots::setPack9Code,
        ReleasePackSlots::setPack10Code
    );

    static final List<BiConsumer<ReleasePackSlots, String>> SET_PACK_NAMES = List.of(
        ReleasePackSlots::setPack1Name,
        ReleasePackSlots::setPack2Name,
        ReleasePackSlots::setPack3Name,
        ReleasePackSlots::setPack4Name,
        ReleasePackSlots::setPack5Name,
        ReleasePackSlots::setPack6Name,
        ReleasePackSlots::setPack7Name,
        ReleasePackSlots::setPack8Name,
        ReleasePackSlots::setPack9Name,
        ReleasePackSlots::setPack10Name
    );

    static final List<BiConsumer<ReleasePackSlots, DynamicMultiSelectStringList>> SET_RECIPIENTS = List.of(
        ReleasePackSlots::setPack1Recipients,
        ReleasePackSlots::setPack2Recipients,
        ReleasePackSlots::setPack3Recipients,
        ReleasePackSlots::setPack4Recipients,
        ReleasePackSlots::setPack5Recipients,
        ReleasePackSlots::setPack6Recipients,
        ReleasePackSlots::setPack7Recipients,
        ReleasePackSlots::setPack8Recipients,
        ReleasePackSlots::setPack9Recipients,
        ReleasePackSlots::setPack10Recipients
    );

    private ReleasePackSlotFields() {
    }
}
