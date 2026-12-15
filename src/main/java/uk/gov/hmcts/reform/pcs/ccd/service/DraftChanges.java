package uk.gov.hmcts.reform.pcs.ccd.service;

import java.util.Set;

/**
 * What a draft patch records besides the answers: the pages the user has saved, and answers that a callback
 * cleared, which a patch of non-null values could not otherwise remove.
 *
 * @param savedPageIds page IDs to add to the draft's saved pages
 * @param removedPointers JSON pointers of values to delete from the draft
 */
public record DraftChanges(Set<String> savedPageIds, Set<String> removedPointers) {

    public static final String SAVED_PAGE_IDS_KEY = "savedPageIds";
    public static final DraftChanges NONE = new DraftChanges(Set.of(), Set.of());

    public DraftChanges {
        savedPageIds = Set.copyOf(savedPageIds);
        removedPointers = Set.copyOf(removedPointers);
    }

    public boolean isEmpty() {
        return savedPageIds.isEmpty() && removedPointers.isEmpty();
    }
}
