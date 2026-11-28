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
import com.memorylane.feature.memories.data.MemoryCreateRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * New memory form. Field rules, the location included, are {@link MemoryFormRules}, shared with
 * the edit form. Category defaults to OTHER ("Diğer"); emotion and location are optional
 * (ML-08). Codes come from {@link MemoryLabels}.
 *
 * <p>Retrying the same draft reuses its idempotency key, so a save whose answer was lost (e.g.
 * a dropped connection) cannot create the memory twice. Changing the draft gets a new key. If the
 * memory of that key was saved and then deleted, the backend refuses the key for good (409
 * IDEMPOTENCY_KEY_RETIRED); the key is dropped, so the next save creates a new memory.
 *
 * <p>Once the memory exists its id is kept ({@link #createdMemoryId()}) and further saves are
 * ignored: the screen stays open while the picked photos are uploaded to that memory (ML-03:
 * memory first, then each photo), and a second tap must not create another memory.
 */
public final class MemoryCreateViewModel extends ViewModel {
    private static final int UNAUTHORIZED = 401;
    private static final String KEY_RETIRED = "IDEMPOTENCY_KEY_RETIRED";

    /** Where the screen stands after a save, given the photo upload's progress. */
    enum AfterSave {
        /** The memory does not exist yet; the form is editable. */
        NOT_SAVED,
        /** Photos are uploading or wait for "Tekrar dene" / "Vazgeç"; the screen must stay. */
        UPLOADING,
        /** Upload finished but some photos were refused; stay so the reason can be read. */
        REVIEW,
        /** Nothing left to show; return to the list. */
        DONE
    }

    /**
     * @param photosBusy     photos are still uploading or wait for the user's choice
     * @param rejectedPhotos photos the server refused in the finished upload (0 when none ran)
     */
    static AfterSave afterSave(@Nullable String createdMemoryId, boolean photosBusy, int rejectedPhotos) {
        if (createdMemoryId == null) return AfterSave.NOT_SAVED;
        if (photosBusy) return AfterSave.UPLOADING;
        return rejectedPhotos > 0 ? AfterSave.REVIEW : AfterSave.DONE;
    }

    private final MemoryCreateRepository repository;
    private final Clock clock;

    private final MutableLiveData<MemoryCreateUiState> state =
            new MutableLiveData<>(MemoryCreateUiState.initial());
    private final MutableLiveData<Boolean> saved = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> sessionExpired = new MutableLiveData<>(false);

    // Field texts live here so a recreated view gets them back; the inputs do not save their own
    // text, so restoring cannot look like a user edit that clears the errors.
    private String title = "";
    private String description = "";
    private String category = MemoryLabels.DEFAULT_CATEGORY;
    @Nullable private String emotion;
    private String latitude = "";
    private String longitude = "";

    @Nullable private MemoryApi.Draft attempted;
    @Nullable private String idempotencyKey;
    @Nullable private Cancellable request;
    @Nullable private String createdMemoryId;

    public MemoryCreateViewModel(@NonNull MemoryCreateRepository repository, @NonNull Clock clock) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public static ViewModelProvider.Factory factory(MemoryCreateRepository repository) {
        return new ViewModelProvider.Factory() {
            @NonNull
            @Override
            public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
                if (!modelClass.isAssignableFrom(MemoryCreateViewModel.class)) {
                    throw new IllegalArgumentException("Unsupported ViewModel: " + modelClass.getName());
                }
                return modelClass.cast(new MemoryCreateViewModel(repository, Clock.systemDefaultZone()));
            }
        };
    }

    public LiveData<MemoryCreateUiState> getState() { return state; }

    /** True once the memory was created, until {@link #consumeSaved()}. */
    public LiveData<Boolean> saved() { return saved; }

    public void consumeSaved() { saved.setValue(false); }

    /** True once the save was rejected with 401 or there is no session, until consumed. */
    public LiveData<Boolean> sessionExpired() { return sessionExpired; }

    public void consumeSessionExpired() { sessionExpired.setValue(false); }

    String title() { return title; }

    String description() { return description; }

    /** Id of the memory this screen created; null until the save succeeds. */
    @Nullable
    public String createdMemoryId() { return createdMemoryId; }

    String category() { return category; }

    @Nullable String emotion() { return emotion; }

    String latitude() { return latitude; }

    String longitude() { return longitude; }

    /** Today in the device's time zone; the picker does not offer later days. */
    LocalDate today() { return LocalDate.now(clock); }

    public void onTitleChanged(String text) {
        title = text;
        MemoryCreateUiState current = current();
        update(MemoryCreateUiState.TitleError.NONE, current.getDescriptionError(),
                current.getDateError(), current.getDate(), current.isSaving());
    }

    public void onDescriptionChanged(String text) {
        description = text;
        MemoryCreateUiState current = current();
        update(current.getTitleError(), MemoryCreateUiState.DescriptionError.NONE,
                current.getDateError(), current.getDate(), current.isSaving());
    }

    public void onDateSelected(LocalDate date) {
        MemoryCreateUiState current = current();
        update(current.getTitleError(), current.getDescriptionError(),
                MemoryCreateUiState.DateError.NONE, date, current.isSaving());
    }

    /** The "Bugün" shortcut: today in the device's time zone. */
    public void onTodaySelected() { onDateSelected(today()); }

    /** An unknown code falls back to the default, so the request is never rejected for it. */
    public void onCategorySelected(@Nullable String code) {
        category = MemoryLabels.contains(MemoryLabels.CATEGORIES, code) ? code : MemoryLabels.DEFAULT_CATEGORY;
        edited();
    }

    /** {@code null} (or an unknown code) clears the optional emotion. */
    public void onEmotionSelected(@Nullable String code) {
        emotion = MemoryLabels.contains(MemoryLabels.EMOTIONS, code) ? code : null;
        edited();
    }

    public void onLatitudeChanged(String text) {
        latitude = text;
        locationEdited();
    }

    public void onLongitudeChanged(String text) {
        longitude = text;
        locationEdited();
    }

    /**
     * Validates and sends the memory. Ignored while a save runs and after the memory was
     * created. Without a session the screen is told to sign in again instead of sending a
     * request that can only fail.
     */
    public void save(@Nullable String authorization) {
        MemoryCreateUiState current = current();
        if (current.isSaving() || createdMemoryId != null) return;

        LocalDate date = current.getDate();
        MemoryCreateUiState.TitleError titleError = MemoryFormRules.titleError(title);
        MemoryCreateUiState.DescriptionError descriptionError = MemoryFormRules.descriptionError(description);
        MemoryCreateUiState.DateError dateError = MemoryFormRules.dateError(date, today());
        MemoryCreateUiState.LocationError locationError = MemoryFormRules.locationError(latitude, longitude);
        MemoryCreateUiState.Focus focus = titleError != MemoryCreateUiState.TitleError.NONE
                ? MemoryCreateUiState.Focus.TITLE
                : dateError != MemoryCreateUiState.DateError.NONE
                        ? MemoryCreateUiState.Focus.DATE
                        : descriptionError != MemoryCreateUiState.DescriptionError.NONE
                                ? MemoryCreateUiState.Focus.DESCRIPTION
                                : locationError != MemoryCreateUiState.LocationError.NONE
                                        ? MemoryCreateUiState.Focus.LOCATION : MemoryCreateUiState.Focus.NONE;
        if (focus != MemoryCreateUiState.Focus.NONE) {
            state.setValue(new MemoryCreateUiState(titleError, descriptionError, dateError,
                    locationError, focus, date, false, null));
            return;
        }
        if (authorization == null) {
            sessionExpired.setValue(true);
            return;
        }

        MemoryApi.Draft draft = new MemoryApi.Draft(MemoryFormRules.strip(title), description, date.toString(),
                category, emotion, MemoryFormRules.location(latitude, longitude));
        if (!draft.equals(attempted)) {
            attempted = draft;
            idempotencyKey = UUID.randomUUID().toString();
        }
        update(titleError, descriptionError, dateError, date, true);
        request = repository.create(authorization, idempotencyKey, draft, this::onResult);
    }

    private void onResult(ApiResult<MemoryApi.Memory> result) {
        request = null;
        MemoryCreateUiState current = current();
        if (result.isSuccess() && result.getData() != null && result.getData().id() != null) {
            // Set before the state is published, so the screen draws the locked form at once.
            createdMemoryId = result.getData().id();
            attempted = null;
            idempotencyKey = null;
            update(current.getTitleError(), current.getDescriptionError(), current.getDateError(),
                    current.getDate(), false);
            saved.setValue(true);
            return;
        }
        ApiError error = !result.isSuccess() && result.getError() != null ? result.getError()
                : result.isSuccess() ? ApiError.parse() : ApiError.unexpected();
        if (KEY_RETIRED.equals(error.getCode())) {
            attempted = null;
            idempotencyKey = null;
        }
        if (error.getHttpStatus() == UNAUTHORIZED) {
            update(current.getTitleError(), current.getDescriptionError(), current.getDateError(),
                    current.getDate(), false);
            sessionExpired.setValue(true);
            return;
        }
        state.setValue(new MemoryCreateUiState(current.getTitleError(), current.getDescriptionError(),
                current.getDateError(), current.getLocationError(), MemoryCreateUiState.Focus.NONE,
                current.getDate(), false, error));
    }

    /** Any edit drops focus requests and the last server error; it is about the old draft. */
    private void update(MemoryCreateUiState.TitleError titleError,
                        MemoryCreateUiState.DescriptionError descriptionError,
                        MemoryCreateUiState.DateError dateError, @Nullable LocalDate date, boolean saving) {
        state.setValue(new MemoryCreateUiState(titleError, descriptionError, dateError,
                current().getLocationError(), MemoryCreateUiState.Focus.NONE, date, saving, null));
    }

    /** A choice changed: keep the field errors, drop focus and the old server error. */
    private void edited() {
        MemoryCreateUiState current = current();
        update(current.getTitleError(), current.getDescriptionError(), current.getDateError(),
                current.getDate(), current.isSaving());
    }

    private void locationEdited() {
        MemoryCreateUiState current = current();
        state.setValue(new MemoryCreateUiState(current.getTitleError(), current.getDescriptionError(),
                current.getDateError(), MemoryCreateUiState.LocationError.NONE,
                MemoryCreateUiState.Focus.NONE, current.getDate(), current.isSaving(), null));
    }

    private MemoryCreateUiState current() { return state.getValue(); }

    @Override
    protected void onCleared() {
        if (request != null) request.cancel();
    }
}
