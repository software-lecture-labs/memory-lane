package com.memorylane.feature.memories.ui;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.snackbar.Snackbar;
import com.memorylane.R;
import com.memorylane.core.di.AppContainer;
import com.memorylane.core.network.ApiError;
import com.memorylane.core.ui.ErrorMessages;
import com.memorylane.databinding.FragmentMemoriesBinding;

import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Locale;
import java.util.Objects;

/** Memory list: draws {@link MemoryListUiState} in {@link #render} and forwards taps to the ViewModel. */
public class MemoriesFragment extends Fragment {
    private static final Locale TURKISH = Locale.forLanguageTag("tr-TR");

    private FragmentMemoriesBinding binding;
    private AppContainer app;
    private MemoriesViewModel viewModel;
    private MemoryListAdapter listAdapter;
    private MemoryListFooterAdapter footerAdapter;
    private OnThisDayViewModel onThisDay;
    private OnThisDayAdapter onThisDayAdapter;
    @Nullable private MemoryListUiState.Status renderedStatus;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private SearchDebounce searchDebounce;
    /** True while render writes the filter views, so their listeners do not send it back. */
    private boolean writingFilters;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentMemoriesBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        app = AppContainer.from(requireContext());
        viewModel = new ViewModelProvider(this, MemoriesViewModel.factory(app.getMemoryRepository()))
                .get(MemoriesViewModel.class);

        // Covers are decoded for the card's width on this screen and the cover's fixed height.
        int coverWidth = getResources().getDisplayMetrics().widthPixels;
        int coverHeight = getResources().getDimensionPixelSize(R.dimen.memory_cover_height);
        listAdapter = new MemoryListAdapter(DateTimeFormatter.ofPattern(
                getString(R.string.memory_list_date_pattern), TURKISH), app.getPhotoImageLoader(),
                coverWidth, coverHeight, this::openDetail);
        footerAdapter = new MemoryListFooterAdapter(viewModel::loadMore, viewModel::retry);
        onThisDay = new ViewModelProvider(this, OnThisDayViewModel.factory(app.getOnThisDayRepository()))
                .get(OnThisDayViewModel.class);
        onThisDayAdapter = new OnThisDayAdapter(new OnThisDayMemoryAdapter(app.getPhotoImageLoader(),
                getResources().getDimensionPixelSize(R.dimen.on_this_day_cover), this::openDetail));
        // The "Tarihte Bugün" card is the first row, above the year headers and memory cards.
        binding.memoryList.setAdapter(new ConcatAdapter(onThisDayAdapter, listAdapter, footerAdapter));
        binding.memoryList.addItemDecoration(new MemoryTimelineDecoration(requireContext(), listAdapter));
        RecyclerView.AdapterDataObserver followTop = new RecyclerView.AdapterDataObserver() {
            @Override
            public void onItemRangeInserted(int positionStart, int itemCount) {
                // LinearLayoutManager keeps the first visible row in place, so a row added at the
                // top (a memory just created, or the "Tarihte Bugün" card arriving) would land
                // above the viewport. Follow it only when the reader was already at the top;
                // never jump while they scroll.
                if (positionStart == 0 && binding != null && !binding.memoryList.canScrollVertically(-1)) {
                    binding.memoryList.scrollToPosition(0);
                }
            }
        };
        listAdapter.registerAdapterDataObserver(followTop);
        onThisDayAdapter.registerAdapterDataObserver(followTop);
        binding.memoryList.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView list, int dx, int dy) {
                // Icon only while reading down the list, full label again when scrolling back.
                if (dy > 0) binding.memoryAdd.shrink();
                else if (dy < 0) binding.memoryAdd.extend();
            }
        });

        binding.memorySignIn.setOnClickListener(button -> openLogin());
        binding.memoryAdd.setOnClickListener(button -> openCreate());
        searchDebounce = new SearchDebounce(new SearchDebounce.Scheduler() {
            @Override
            public void schedule(@NonNull Runnable task, long delayMs) { handler.postDelayed(task, delayMs); }

            @Override
            public void cancel(@NonNull Runnable task) { handler.removeCallbacks(task); }
        }, viewModel::setQuery);
        setUpFilters();
        binding.memoryClearFilters.setOnClickListener(button -> {
            searchDebounce.cancel();
            viewModel.clearFilters();
        });

        viewModel.getState().observe(getViewLifecycleOwner(), this::render);
        onThisDay.getState().observe(getViewLifecycleOwner(), card -> renderOnThisDay());
        observeSavedMemories();
        viewModel.sessionExpired().observe(getViewLifecycleOwner(), expired -> {
            if (!Boolean.TRUE.equals(expired)) return;
            viewModel.consumeSessionExpired();
            app.clearSession();
            Snackbar.make(binding.getRoot(), R.string.memory_list_session_expired, Snackbar.LENGTH_LONG).show();
        });
        // Each time the view comes back (e.g. from the profile tab after signing out) the list
        // follows the current session: a different or missing token resets it.
        viewModel.setSession(app.authorization());
    }

    private void render(MemoryListUiState state) {
        MemoryListUiState.Status status = state.getStatus();
        boolean signedIn = status != MemoryListUiState.Status.SIGNED_OUT;
        boolean content = status == MemoryListUiState.Status.CONTENT;

        binding.memoryList.setVisibility(content ? View.VISIBLE : View.GONE);
        binding.memoryStatus.setVisibility(content ? View.GONE : View.VISIBLE);
        if (!content && status != renderedStatus) {
            // A short message cannot scroll the header back in, so bring it back when the list
            // gives way to a message (e.g. the session expired while scrolled down).
            binding.memoryAppBar.setExpanded(true, true);
        }
        renderedStatus = status;
        boolean filteredEmpty = MemoryListFilters.isFilteredEmpty(state);
        binding.memoryFilters.setVisibility(signedIn ? View.VISIBLE : View.GONE);
        binding.memoryClearFilters.setVisibility(filteredEmpty ? View.VISIBLE : View.GONE);
        binding.memorySignIn.setVisibility(signedIn ? View.GONE : View.VISIBLE);
        if (signedIn) {
            binding.memoryAdd.show();
        } else {
            binding.memoryAdd.hide();
        }

        switch (status) {
            case SIGNED_OUT:
                binding.memoryState.showEmpty(getString(R.string.memory_list_signed_out_title),
                        getString(R.string.memory_list_signed_out_message));
                break;
            case LOADING:
                binding.memoryState.showLoading(getString(R.string.memory_list_loading));
                break;
            case EMPTY:
                if (filteredEmpty) {
                    binding.memoryState.showEmpty(getString(R.string.memory_list_filtered_empty_title),
                            getString(R.string.memory_list_filtered_empty_message));
                } else {
                    binding.memoryState.showEmpty(getString(R.string.memory_list_empty_title),
                            getString(R.string.memory_list_empty_message));
                }
                break;
            case ERROR:
                binding.memoryState.showError(getString(R.string.memory_list_error_title),
                        describe(state.getError()), viewModel::retry);
                break;
            case CONTENT:
            default:
                binding.memoryState.hide();
                break;
        }

        MemoryListFooterAdapter.Mode footer = footerMode(state);
        String footerMessage = content && state.getError() != null ? describe(state.getError()) : null;
        // ListAdapter applies rows after a background diff. Updating the footer first would make
        // it the only row for a moment; RecyclerView then keeps it anchored on screen and the
        // new rows end up above the viewport. So the footer follows once the rows are in.
        listAdapter.submitList(content ? state.getItems() : Collections.emptyList(),
                () -> footerAdapter.submit(footer, footerMessage));
        renderFilters(state);
        renderOnThisDay();
    }

    /**
     * The "Tarihte Bugün" card joins two states: it shows only when its own state has memories
     * and the list is not narrowed by a search or category (see {@link OnThisDayLabels#isShown}).
     * Clearing the filters brings it back without a new request.
     */
    private void renderOnThisDay() {
        OnThisDayUiState card = onThisDay.getState().getValue();
        MemoryListUiState list = viewModel.getState().getValue();
        if (card != null && list != null && OnThisDayLabels.isShown(card, list)) {
            onThisDayAdapter.show(Objects.requireNonNull(card.getDate()), card.getMemories(), card.isTruncated());
        } else {
            onThisDayAdapter.hide();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        // Follows the current session and the device's day: back on this tab after midnight, or
        // after signing in again, the card asks for the new day; null hides it without a request.
        onThisDay.start(app.authorization());
    }

    /** Reads the list and the "Tarihte Bugün" card again after a memory was saved or deleted. */
    private void refreshMemories() {
        viewModel.refresh();
        onThisDay.refresh();
    }

    /**
     * Search field and category chips: one chip per {@link MemoryListFilters#CHIPS} entry, tagged
     * with its code. Typing waits for {@link SearchDebounce}; the keyboard's search action and a
     * chip tap send at once, the chip together with the text typed so far.
     */
    private void setUpFilters() {
        binding.memorySearchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) { }

            @Override
            public void afterTextChanged(Editable text) {
                if (!writingFilters) searchDebounce.onTextChanged(text.toString());
            }
        });
        binding.memorySearchInput.setOnEditorActionListener((field, actionId, event) -> {
            if (actionId != EditorInfo.IME_ACTION_SEARCH) return false;
            searchDebounce.searchNow(searchText());
            InputMethodManager keyboard = requireContext().getSystemService(InputMethodManager.class);
            if (keyboard != null) keyboard.hideSoftInputFromWindow(field.getWindowToken(), 0);
            return true;
        });
        ChipGroup group = binding.memoryCategories;
        LayoutInflater inflater = LayoutInflater.from(group.getContext());
        for (MemoryLabels.Choice choice : MemoryListFilters.CHIPS) {
            Chip chip = (Chip) inflater.inflate(R.layout.item_category_chip, group, false);
            chip.setId(View.generateViewId());
            chip.setTag(choice.code());
            chip.setText(choice.label());
            group.addView(chip);
        }
        group.setOnCheckedStateChangeListener((chips, checked) -> {
            if (writingFilters || checked.isEmpty()) return;
            View chip = chips.findViewById(checked.get(0));
            if (chip == null) return;
            searchDebounce.cancel();
            viewModel.updateFilters(searchText(), MemoryListFilters.category((String) chip.getTag()));
        });
    }

    /**
     * Writes the active filters into the views without sending them back. The field stays as
     * typed while a search waits for its pause or already means the same search (e.g. a trailing
     * space); otherwise, e.g. after "Filtreleri Temizle" or on a recreated view, it shows the state.
     */
    private void renderFilters(MemoryListUiState state) {
        writingFilters = true;
        String query = state.getQuery();
        if (!searchDebounce.isPending() && !Objects.equals(MemoriesViewModel.normalizeQuery(searchText()), query)) {
            binding.memorySearchInput.setText(query);
            binding.memorySearchInput.setSelection(searchText().length());
        }
        View chip = binding.memoryCategories.findViewWithTag(MemoryListFilters.chipTag(state.getCategory()));
        if (chip != null && binding.memoryCategories.getCheckedChipId() != chip.getId()) {
            binding.memoryCategories.check(chip.getId());
        }
        writingFilters = false;
    }

    private String searchText() {
        Editable text = binding.memorySearchInput.getText();
        return text == null ? "" : text.toString();
    }

    private static MemoryListFooterAdapter.Mode footerMode(MemoryListUiState state) {
        if (state.getStatus() != MemoryListUiState.Status.CONTENT) return MemoryListFooterAdapter.Mode.NONE;
        if (state.isLoadingMore()) return MemoryListFooterAdapter.Mode.LOADING;
        if (state.getError() != null) return MemoryListFooterAdapter.Mode.ERROR;
        if (state.canLoadMore()) return MemoryListFooterAdapter.Mode.LOAD_MORE;
        return MemoryListFooterAdapter.Mode.END;
    }

    private String describe(@Nullable ApiError error) {
        return ErrorMessages.describe(requireContext(), error != null ? error : ApiError.unexpected());
    }

    private void openCreate() {
        navigateFromList(R.id.action_memoriesFragment_to_memoryCreateFragment, null);
    }

    private void openDetail(@NonNull String memoryId) {
        navigateFromList(R.id.action_memoriesFragment_to_memoryDetailFragment,
                MemoryDetailFragment.arguments(memoryId));
    }

    private void openLogin() {
        navigateFromList(R.id.loginFragment, null);
    }

    /** A fast double tap delivers a second click after the first navigation; it is ignored. */
    private void navigateFromList(int destinationOrAction, @Nullable Bundle arguments) {
        NavController navController = NavHostFragment.findNavController(this);
        NavDestination current = navController.getCurrentDestination();
        if (current != null && current.getId() == R.id.memoriesFragment) {
            navController.navigate(destinationOrAction, arguments);
        }
    }

    /**
     * The create screen leaves {@link MemoryCreateFragment#RESULT_CREATED} and the edit screen
     * {@link MemoryEditFragment#RESULT_UPDATED} on this entry after a save; refresh once and
     * remove the flag so a later view does not refresh again. A created memory is announced here;
     * an edit was already announced on the detail screen, so the rows just follow it.
     *
     * <p>On a cold start without a session, SessionNavigator replaces this destination with the
     * login screen before this view is created; the entry is then already gone and there is no
     * result to wait for.
     */
    private void observeSavedMemories() {
        SavedStateHandle results;
        try {
            results = NavHostFragment.findNavController(this)
                    .getBackStackEntry(R.id.memoriesFragment).getSavedStateHandle();
        } catch (IllegalArgumentException replacedByLogin) {
            return;
        }
        results.<Boolean>getLiveData(MemoryCreateFragment.RESULT_CREATED, false)
                .observe(getViewLifecycleOwner(), created -> {
                    if (!Boolean.TRUE.equals(created)) return;
                    results.set(MemoryCreateFragment.RESULT_CREATED, false);
                    refreshMemories();
                    Snackbar.make(binding.getRoot(), R.string.memory_create_saved, Snackbar.LENGTH_SHORT)
                            .setAnchorView(binding.memoryAdd)
                            .show();
                });
        results.<Boolean>getLiveData(MemoryEditFragment.RESULT_UPDATED, false)
                .observe(getViewLifecycleOwner(), updated -> {
                    if (!Boolean.TRUE.equals(updated)) return;
                    results.set(MemoryEditFragment.RESULT_UPDATED, false);
                    refreshMemories();
                });
        // ML-13: the detail screen deleted a memory and came back here.
        results.<Boolean>getLiveData(MemoryDeleteSheet.RESULT_DELETED, false)
                .observe(getViewLifecycleOwner(), deleted -> {
                    if (!Boolean.TRUE.equals(deleted)) return;
                    results.set(MemoryDeleteSheet.RESULT_DELETED, false);
                    refreshMemories();
                    Snackbar.make(binding.getRoot(), R.string.memory_deleted, Snackbar.LENGTH_SHORT)
                            .setAnchorView(binding.memoryAdd)
                            .show();
                });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        // Removes the pending callback, so the Handler holds no reference to the old view. Text
        // still waiting is searched now: the ViewModel keeps it and the next view shows it.
        searchDebounce.flush();
        binding = null;
    }
}
