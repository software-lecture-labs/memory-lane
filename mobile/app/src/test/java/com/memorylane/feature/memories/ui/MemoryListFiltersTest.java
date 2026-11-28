package com.memorylane.feature.memories.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.memorylane.R;
import com.memorylane.feature.memories.data.FakeMemoryListRepository;

import org.junit.Rule;
import org.junit.Test;

import java.util.List;

/** The filter bar's chips and the filtered empty state, applied through the real ViewModel. */
public class MemoryListFiltersTest {
    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private final FakeMemoryListRepository repository = new FakeMemoryListRepository();
    private final MemoriesViewModel viewModel = new MemoriesViewModel(repository);

    @Test
    public void chipsAreAllFirstThenEveryCategoryFromMemoryLabels() {
        List<MemoryLabels.Choice> chips = MemoryListFilters.CHIPS;

        assertEquals(MemoryLabels.CATEGORIES.size() + 1, chips.size());
        assertEquals(new MemoryLabels.Choice(MemoryListFilters.ALL, R.string.memory_list_filter_all), chips.get(0));
        assertEquals(MemoryLabels.CATEGORIES, chips.subList(1, chips.size()));
    }

    @Test
    public void chipTagsMapToCategoriesAndBack() {
        assertNull(MemoryListFilters.category(MemoryListFilters.ALL));
        assertEquals("TRAVEL", MemoryListFilters.category("TRAVEL"));
        assertEquals(MemoryListFilters.ALL, MemoryListFilters.chipTag(null));
        for (MemoryLabels.Choice chip : MemoryListFilters.CHIPS) {
            assertEquals(chip.code(), MemoryListFilters.chipTag(MemoryListFilters.category(chip.code())));
        }
    }

    @Test
    public void choosingACategoryChipFiltersAndAllRemovesTheFilter() {
        signIn();
        repository.last().succeed(FakeMemoryListRepository.sampleMemories(), false);

        viewModel.updateFilters("", MemoryListFilters.category("FAMILY"));
        assertEquals("FAMILY", repository.last().category);
        assertEquals(MemoryListFilters.chipTag("FAMILY"), MemoryListFilters.chipTag(state().getCategory()));

        viewModel.updateFilters("", MemoryListFilters.category(MemoryListFilters.ALL));
        assertNull(repository.last().category);
        assertEquals(MemoryListFilters.ALL, MemoryListFilters.chipTag(state().getCategory()));
    }

    @Test
    public void noMatchOffersClearFiltersAndClearingLoadsEverything() {
        signIn();
        viewModel.updateFilters("yok", "SCHOOL");
        repository.last().succeed(List.of(), false);
        assertTrue(MemoryListFilters.isFilteredEmpty(state()));

        viewModel.clearFilters();
        repository.last().succeed(FakeMemoryListRepository.sampleMemories(), false);

        assertNull(repository.last().query);
        assertNull(repository.last().category);
        assertEquals(MemoryListUiState.Status.CONTENT, state().getStatus());
        assertFalse(MemoryListFilters.isFilteredEmpty(state()));
    }

    @Test
    public void noMemoriesAtAllIsNotTheFilteredEmptyState() {
        signIn();
        repository.last().succeed(List.of(), false);

        assertEquals(MemoryListUiState.Status.EMPTY, state().getStatus());
        assertFalse(MemoryListFilters.isFilteredEmpty(state()));
    }

    private void signIn() {
        viewModel.setSession("Bearer token-a");
    }

    private MemoryListUiState state() {
        return viewModel.getState().getValue();
    }
}
