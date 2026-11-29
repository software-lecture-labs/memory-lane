package com.memorylane.feature.memories.ui;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Sends the search text only after typing paused for {@link #DELAY_MS}, so a word typed letter
 * by letter is one request, not one per letter. The keyboard's search action sends at once.
 * Timing goes through {@link Scheduler}; the screen backs it with a main-thread Handler and unit
 * tests with a manual clock.
 */
final class SearchDebounce {
    static final long DELAY_MS = 350;

    /** Runs a task once after a delay, or not at all if it is cancelled first. */
    interface Scheduler {
        void schedule(@NonNull Runnable task, long delayMs);

        void cancel(@NonNull Runnable task);
    }

    private final Scheduler scheduler;
    private final Consumer<String> onSearch;
    private final Runnable fire = this::flush;
    /** Text typed since the last search; null when nothing is waiting. */
    @Nullable private String pending;

    SearchDebounce(@NonNull Scheduler scheduler, @NonNull Consumer<String> onSearch) {
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.onSearch = Objects.requireNonNull(onSearch, "onSearch");
    }

    /** The text changed: restart the wait; only the last text of a typing burst is searched. */
    void onTextChanged(@NonNull String text) {
        pending = text;
        scheduler.cancel(fire);
        scheduler.schedule(fire, DELAY_MS);
    }

    /** Searches {@code text} now and drops whatever was waiting. */
    void searchNow(@NonNull String text) {
        cancel();
        onSearch.accept(text);
    }

    /** Searches the waiting text now, if any; used before the view goes away. */
    void flush() {
        String text = pending;
        cancel();
        if (text != null) onSearch.accept(text);
    }

    /** Drops the waiting text without searching it. */
    void cancel() {
        scheduler.cancel(fire);
        pending = null;
    }

    /** True while typed text waits for the pause; the screen then keeps the field as typed. */
    boolean isPending() {
        return pending != null;
    }
}
