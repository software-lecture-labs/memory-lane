package com.memorylane.feature.memories.ui;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.memorylane.core.network.ApiError;
import com.memorylane.core.network.ApiResult;
import com.memorylane.core.network.Cancellable;
import com.memorylane.feature.memories.data.MemoryApi;
import com.memorylane.feature.memories.data.MemoryOnThisDayRepository;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * State of the "Tarihte Bugün" card (ML-26), exposed as {@link #getState()}. "Today" is the
 * device's local date from {@code today}; the server never decides it. One request at a time, a
 * superseded answer is dropped, and anything but a readable, non-empty answer hides the card.
 */
public final class OnThisDayViewModel extends ViewModel {
    private static final int UNAUTHORIZED = 401;

    private final MemoryOnThisDayRepository repository;
    private final Supplier<LocalDate> today;
    private final MutableLiveData<OnThisDayUiState> state = new MutableLiveData<>(OnThisDayUiState.hidden());

    @Nullable private String session;
    /** The day of the request in flight or of the last answer; null before the first request. */
    @Nullable private LocalDate day;
    private boolean started;
    private int generation;
    @Nullable private Cancellable request;

    /** @param today the device's local date, e.g. {@code LocalDate::now}; a fixed day in tests */
    public OnThisDayViewModel(@NonNull MemoryOnThisDayRepository repository, @NonNull Supplier<LocalDate> today) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.today = Objects.requireNonNull(today, "today");
    }

    public static ViewModelProvider.Factory factory(MemoryOnThisDayRepository repository) {
        return new ViewModelProvider.Factory() {
            @NonNull
            @Override
            public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
                if (!modelClass.isAssignableFrom(OnThisDayViewModel.class)) {
                    throw new IllegalArgumentException("Unsupported ViewModel: " + modelClass.getName());
                }
                return modelClass.cast(new OnThisDayViewModel(repository, LocalDate::now));
            }
        };
    }

    public LiveData<OnThisDayUiState> getState() { return state; }

    /**
     * Follows the current session. The same session on the same day again (a recreated view)
     * keeps what is shown and sends nothing; a new session or a new day loads again; null hides
     * the card without a request. A new session hides the card at once, so the previous account's
     * memories never stay on screen while the new account's answer is awaited.
     */
    public void start(@Nullable String authorization) {
        LocalDate now = today.get();
        boolean sessionChanged = !Objects.equals(session, authorization);
        if (started && !sessionChanged && now.equals(day)) return;
        started = true;
        session = authorization;
        if (authorization == null) {
            cancel();
            day = null;
            state.setValue(OnThisDayUiState.hidden());
        } else {
            if (sessionChanged) state.setValue(OnThisDayUiState.hidden());
            request(now);
        }
    }

    /**
     * Always asks again, cancelling a request in flight: a memory added for this day in an earlier
     * year appears, and a failed load is tried again. The card shown stays until the new answer.
     */
    public void refresh() {
        if (session != null) request(today.get());
    }

    private void request(LocalDate requested) {
        cancel();
        int id = ++generation;
        // Another day's memories must not stay on screen under a new date.
        if (!requested.equals(current().getDate())) state.setValue(OnThisDayUiState.hidden());
        day = requested;
        request = repository.onThisDay(session, requested.toString(), result -> {
            if (id != generation) return;
            request = null;
            onResult(requested, result);
        });
    }

    private void onResult(LocalDate requested, ApiResult<MemoryApi.OnThisDay> result) {
        if (!result.isSuccess()) {
            ApiError error = result.getError();
            if (error != null && error.getHttpStatus() == UNAUTHORIZED) session = null;
            state.setValue(OnThisDayUiState.hidden());
            return;
        }
        MemoryApi.OnThisDay answer = result.getData();
        if (!keepsContract(answer, requested) || answer.content().isEmpty()) {
            state.setValue(OnThisDayUiState.hidden());
        } else {
            state.setValue(OnThisDayUiState.content(requested, answer.content(), answer.truncated()));
        }
    }

    /**
     * The answer is for the requested day and every memory has an id, a title and a date on the
     * same month and day of an earlier year; otherwise the card is not drawn at all.
     */
    static boolean keepsContract(@Nullable MemoryApi.OnThisDay answer, @NonNull LocalDate requested) {
        if (answer == null || !requested.toString().equals(answer.date())) return false;
        List<MemoryApi.Memory> memories = answer.content();
        if (memories == null) return false;
        for (MemoryApi.Memory memory : memories) {
            if (memory == null || isBlank(memory.id()) || isBlank(memory.title())) return false;
            LocalDate memoryDate = parse(memory.memoryDate());
            if (memoryDate == null || memoryDate.getMonth() != requested.getMonth()
                    || memoryDate.getDayOfMonth() != requested.getDayOfMonth()
                    || memoryDate.getYear() >= requested.getYear()) {
                return false;
            }
        }
        return true;
    }

    @Nullable
    private static LocalDate parse(@Nullable String value) {
        if (value == null) return null;
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException notADay) {
            return null;
        }
    }

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }

    private OnThisDayUiState current() {
        OnThisDayUiState shown = state.getValue();
        return shown != null ? shown : OnThisDayUiState.hidden();
    }

    private void cancel() {
        if (request != null) request.cancel();
        request = null;
        generation++;
    }

    @Override
    protected void onCleared() {
        cancel();
    }
}
