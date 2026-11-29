package com.memorylane.feature.memories.ui;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.memorylane.feature.memories.data.MemoryApi;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Immutable state of the "Tarihte Bugün" card (ML-26). The card is either shown with at least one
 * memory or not shown at all: loading, no match, errors and a missing session all leave no gap
 * on the home screen (contract "Tarihte Bugün").
 */
public final class OnThisDayUiState {
    public enum Status {
        /** Nothing to show: loading, no match, failed load, no session or an unreadable answer. */
        HIDDEN,
        /** At least one memory from an earlier year on this day. */
        CONTENT
    }

    private static final OnThisDayUiState HIDDEN_STATE =
            new OnThisDayUiState(Status.HIDDEN, null, List.of(), false);

    private final Status status;
    @Nullable private final LocalDate date;
    private final List<MemoryApi.Memory> memories;
    private final boolean truncated;

    private OnThisDayUiState(Status status, @Nullable LocalDate date, List<MemoryApi.Memory> memories,
                             boolean truncated) {
        this.status = status;
        this.date = date;
        this.memories = memories;
        this.truncated = truncated;
    }

    static OnThisDayUiState hidden() { return HIDDEN_STATE; }

    /** @param memories non-empty, nearest year first, already checked against the contract */
    static OnThisDayUiState content(@NonNull LocalDate date, @NonNull List<MemoryApi.Memory> memories,
                                    boolean truncated) {
        return new OnThisDayUiState(Status.CONTENT, Objects.requireNonNull(date, "date"),
                Collections.unmodifiableList(memories), truncated);
    }

    public Status getStatus() { return status; }

    /** The day the memories belong to; null exactly when HIDDEN. */
    @Nullable public LocalDate getDate() { return date; }

    /** Memories, nearest year first; empty when HIDDEN. */
    @NonNull public List<MemoryApi.Memory> getMemories() { return memories; }

    /** More memories matched than the server returns; only the nearest ones are shown. */
    public boolean isTruncated() { return truncated; }
}
