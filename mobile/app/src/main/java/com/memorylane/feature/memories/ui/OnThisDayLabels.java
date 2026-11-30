package com.memorylane.feature.memories.ui;

import androidx.annotation.NonNull;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Texts and colours of one "Tarihte Bugün" memory (ML-26), kept free of Android so they can be
 * unit tested: how many years ago the memory was, its date as "29 Kasım 2024", and which pastel
 * the "N yıl önce" pill uses.
 */
final class OnThisDayLabels {
    /** The "N yıl önce" pill colours in order, repeating: butter, lavender, peach (Stitch). */
    enum Pill { BUTTER, LAVENDER, PEACH }

    /** Which text the counter at the card's top right shows. */
    enum Count {
        /** "N Anı": every matching memory is on the card. */
        EXACT,
        /** "20+ Anı": the server cut the answer at its limit (contract "Tarihte Bugün"). */
        MORE
    }

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("tr-TR"));

    private OnThisDayLabels() {
    }

    /**
     * Whole years between the memory and the card's day. Both share month and day (contract
     * "Tarihte Bugün"), so the difference of the years is exact, 29 February included.
     */
    static int yearsAgo(@NonNull LocalDate day, @NonNull LocalDate memoryDate) {
        return day.getYear() - memoryDate.getYear();
    }

    /** The memory's date in Turkish, e.g. "29 Kasım 2024". */
    @NonNull
    static String date(@NonNull LocalDate memoryDate) {
        return DATE.format(memoryDate);
    }

    /** Colour of the pill at {@code position} on the card (0 for the nearest year). */
    @NonNull
    static Pill pill(int position) {
        Pill[] pills = Pill.values();
        return pills[Math.floorMod(position, pills.length)];
    }

    /** "20+ Anı" when the answer was truncated, otherwise the exact "N Anı". */
    @NonNull
    static Count count(boolean truncated) {
        return truncated ? Count.MORE : Count.EXACT;
    }

    /**
     * Whether the card is shown above the list: only with memories to show and while no search or
     * category narrows the list, since the card does not follow those filters.
     */
    static boolean isShown(@NonNull OnThisDayUiState card, @NonNull MemoryListUiState list) {
        return card.getStatus() == OnThisDayUiState.Status.CONTENT && !list.hasActiveFilters();
    }
}
