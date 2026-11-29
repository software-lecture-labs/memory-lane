package com.memorylane.feature.memories.ui;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.memorylane.core.network.ApiError;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Everything the memory list screen draws. Immutable: every change produces a new state.
 *
 * <p>ERROR is a failed first load and replaces the list. A failed "load more" or refresh keeps
 * CONTENT and its rows and carries the error alongside them, so the rows already shown never
 * disappear.
 * EMPTY is only a successful load without memories; a connection error is never shown as empty.
 * With {@link #hasActiveFilters()} an EMPTY state means nothing matched the search or category.
 */
public final class MemoryListUiState {
    public enum Status { SIGNED_OUT, LOADING, CONTENT, EMPTY, ERROR }

    private final Status status;
    private final List<MemoryListItem> items;
    private final boolean hasMore;
    private final boolean loadingMore;
    @Nullable private final ApiError error;
    @Nullable private final String query;
    @Nullable private final String category;

    private MemoryListUiState(Status status, List<MemoryListItem> items, boolean hasMore,
                              boolean loadingMore, @Nullable ApiError error,
                              @Nullable String query, @Nullable String category) {
        this.status = status;
        this.items = Collections.unmodifiableList(new ArrayList<>(items));
        this.hasMore = hasMore;
        this.loadingMore = loadingMore;
        this.error = error;
        this.query = query;
        this.category = category;
    }

    public static MemoryListUiState signedOut() {
        return new MemoryListUiState(Status.SIGNED_OUT, Collections.emptyList(), false, false, null, null, null);
    }

    public static MemoryListUiState loading() {
        return new MemoryListUiState(Status.LOADING, Collections.emptyList(), false, false, null, null, null);
    }

    public static MemoryListUiState empty() {
        return new MemoryListUiState(Status.EMPTY, Collections.emptyList(), false, false, null, null, null);
    }

    public static MemoryListUiState error(@NonNull ApiError error) {
        return new MemoryListUiState(Status.ERROR, Collections.emptyList(), false, false,
                Objects.requireNonNull(error, "error"), null, null);
    }

    /** Rows of a successful load. An empty result is {@link #empty()}, never CONTENT. */
    public static MemoryListUiState content(@NonNull List<MemoryListItem> items, boolean hasMore) {
        if (items.isEmpty()) {
            throw new IllegalArgumentException("Use empty() for a load without memories");
        }
        return new MemoryListUiState(Status.CONTENT, items, hasMore, false, null, null, null);
    }

    /** The next page was requested; rows stay, an earlier load-more error is cleared. */
    public MemoryListUiState withLoadingMore() {
        requireContent();
        return new MemoryListUiState(Status.CONTENT, items, hasMore, true, null, query, category);
    }

    /** The next page or a refresh failed; rows and hasMore stay so the user can try again. */
    public MemoryListUiState withLoadMoreError(@NonNull ApiError error) {
        requireContent();
        return new MemoryListUiState(Status.CONTENT, items, hasMore, false,
                Objects.requireNonNull(error, "error"), query, category);
    }

    /** The same state for the given filters; null means no search or every category. */
    public MemoryListUiState withFilters(@Nullable String query, @Nullable String category) {
        return new MemoryListUiState(status, items, hasMore, loadingMore, error, query, category);
    }

    private void requireContent() {
        if (status != Status.CONTENT) {
            throw new IllegalStateException("Only a list with rows can load more, not " + status);
        }
    }

    public Status getStatus() { return status; }

    /** Read-only rows; empty unless the status is CONTENT. */
    public List<MemoryListItem> getItems() { return items; }

    public boolean hasMore() { return hasMore; }

    public boolean isLoadingMore() { return loadingMore; }

    /** The first-load error for ERROR, or the last load-more or refresh error for CONTENT. */
    @Nullable public ApiError getError() { return error; }

    /** The trimmed search term the rows were requested with, or null for no search. */
    @Nullable public String getQuery() { return query; }

    /** The category API code the rows were requested with, or null for every category. */
    @Nullable public String getCategory() { return category; }

    /** True when a search or a category narrows the list. */
    public boolean hasActiveFilters() { return query != null || category != null; }

    /** The "load more" button is offered only when more exists and no request is running. */
    public boolean canLoadMore() {
        return status == Status.CONTENT && hasMore && !loadingMore;
    }
}
