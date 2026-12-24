package eu.toldi.infinityforlemmy.fragments;

import androidx.annotation.Nullable;

import eu.toldi.infinityforlemmy.SortType;

/** A page with a list, as the screen around it sees it. */
public interface ListPage {
    void refresh();

    void goBackToTop();

    /** How the list is sorted; null if that is not known yet, or if it is always sorted the same way. */
    @Nullable
    default SortType getSortType() {
        return null;
    }

    /** Asks the user how to sort the list, if there is a choice. */
    default void chooseSortType() {
    }

    /** @return whether the key moved the list */
    default boolean handleKeyDown(int keyCode) {
        return false;
    }
}
