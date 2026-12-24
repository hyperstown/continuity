package eu.toldi.infinityforlemmy.events;

import androidx.annotation.Nullable;

import eu.toldi.infinityforlemmy.filter.Filter;

/** The user saved a filter or deleted one. */
public final class FiltersChangedEvent {
    /** The filter that was saved; null if one was deleted. */
    @Nullable
    public final Filter saved;

    public FiltersChangedEvent(@Nullable Filter saved) {
        this.saved = saved;
    }
}
