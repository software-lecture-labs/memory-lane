package com.memorylane.feature.memories.ui;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.memorylane.R;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The memory list's category filter bar: "Tümü" first, then every {@link MemoryLabels#CATEGORIES}
 * entry in the same order, so the codes have a single source. Each chip is tagged with
 * {@link Choice#code()}; "Tümü" carries {@link #ALL} because a view tag lookup needs a value.
 */
final class MemoryListFilters {
    /** Tag of the "Tümü" chip: no category filter. */
    static final String ALL = "";

    /** The chips of the filter bar, in display order. */
    static final List<MemoryLabels.Choice> CHIPS = chips();

    private MemoryListFilters() {
    }

    private static List<MemoryLabels.Choice> chips() {
        List<MemoryLabels.Choice> chips = new ArrayList<>();
        chips.add(new MemoryLabels.Choice(ALL, R.string.memory_list_filter_all));
        chips.addAll(MemoryLabels.CATEGORIES);
        return Collections.unmodifiableList(chips);
    }

    /** Category for the ViewModel from a chip tag; null for "Tümü". */
    @Nullable
    static String category(@NonNull String chipTag) {
        return ALL.equals(chipTag) ? null : chipTag;
    }

    /** Tag of the chip that shows {@code category}; "Tümü" for null. */
    @NonNull
    static String chipTag(@Nullable String category) {
        return category == null ? ALL : category;
    }

    /**
     * True when a search or category matched nothing: the screen then says so and offers
     * "Filtreleri Temizle" instead of the "no memories yet" message.
     */
    static boolean isFilteredEmpty(@NonNull MemoryListUiState state) {
        return state.getStatus() == MemoryListUiState.Status.EMPTY && state.hasActiveFilters();
    }
}
