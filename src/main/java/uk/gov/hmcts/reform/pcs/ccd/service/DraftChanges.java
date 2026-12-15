package uk.gov.hmcts.reform.pcs.ccd.service;

import java.util.Set;

/**
 * What a draft patch records besides the answers: the pages the user has saved, the pages whose answers have since
 * been removed, answers that a callback or the user cleared, which a patch of non-null values could not otherwise
 * remove, and keys whose value in the patch replaces the draft's wholesale instead of being merged into it.
 *
 * @param savedPageIds page IDs to add to the draft's saved pages
 * @param removedPointers JSON pointers of values to delete from the draft
 * @param unsavedPageIds page IDs to take out of the draft's saved pages
 * @param replacedKeys top-level keys that are taken from the patch alone, so parts the patch lacks are dropped
 */
public record DraftChanges(Set<String> savedPageIds, Set<String> removedPointers, Set<String> unsavedPageIds,
                           Set<String> replacedKeys) {

    public static final String SAVED_PAGE_IDS_KEY = "savedPageIds";
    public static final DraftChanges NONE = new DraftChanges(Set.of(), Set.of(), Set.of(), Set.of());

    public DraftChanges {
        savedPageIds = Set.copyOf(savedPageIds);
        removedPointers = Set.copyOf(removedPointers);
        unsavedPageIds = Set.copyOf(unsavedPageIds);
        replacedKeys = Set.copyOf(replacedKeys);
    }

    public DraftChanges(Set<String> savedPageIds, Set<String> removedPointers) {
        this(savedPageIds, removedPointers, Set.of(), Set.of());
    }

    public DraftChanges(Set<String> savedPageIds, Set<String> removedPointers, Set<String> unsavedPageIds) {
        this(savedPageIds, removedPointers, unsavedPageIds, Set.of());
    }

    public boolean isEmpty() {
        return savedPageIds.isEmpty() && removedPointers.isEmpty() && unsavedPageIds.isEmpty()
            && replacedKeys.isEmpty();
    }
}
