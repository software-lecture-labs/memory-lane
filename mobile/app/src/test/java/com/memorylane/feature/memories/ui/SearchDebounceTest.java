package com.memorylane.feature.memories.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.annotation.NonNull;
import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.memorylane.feature.memories.data.FakeMemoryListRepository;

import org.junit.Rule;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** The list's search typing pause, driven by a manual clock and wired to the real ViewModel. */
public class SearchDebounceTest {
    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private final ManualScheduler clock = new ManualScheduler();
    private final FakeMemoryListRepository repository = new FakeMemoryListRepository();
    private final MemoriesViewModel viewModel = new MemoriesViewModel(repository);
    private final SearchDebounce debounce = new SearchDebounce(clock, viewModel::setQuery);

    @Test
    public void typingSendsOneSearchWithTheLastTextAfterThePause() {
        signIn();
        debounce.onTextChanged("s");
        clock.advance(200);
        debounce.onTextChanged("sa");
        clock.advance(200);
        debounce.onTextChanged("sahil");

        clock.advance(SearchDebounce.DELAY_MS - 1);
        assertEquals("Nothing is sent before the pause", 1, repository.requests.size());
        assertTrue(debounce.isPending());

        clock.advance(1);
        assertEquals(2, repository.requests.size());
        assertEquals("sahil", repository.last().query);
        assertEquals(0, repository.last().page);
        assertFalse(debounce.isPending());
    }

    @Test
    public void keyboardSearchSendsAtOnceAndDropsTheWaitingText() {
        signIn();
        debounce.onTextChanged("sah");

        debounce.searchNow("sahil");
        clock.advance(SearchDebounce.DELAY_MS * 2);

        assertEquals(2, repository.requests.size());
        assertEquals("sahil", repository.last().query);
    }

    @Test
    public void flushSendsTheWaitingTextOnceAndCancelSendsNothing() {
        signIn();
        debounce.onTextChanged("deniz");
        debounce.flush();
        debounce.flush();
        clock.advance(SearchDebounce.DELAY_MS);
        assertEquals(2, repository.requests.size());
        assertEquals("deniz", repository.last().query);

        debounce.onTextChanged("dağ");
        debounce.cancel();
        clock.advance(SearchDebounce.DELAY_MS);
        assertEquals(2, repository.requests.size());
        assertEquals("No callback is left behind", 0, clock.tasks.size());
    }

    @Test
    public void clearingTheFieldReturnsToTheFullList() {
        signIn();
        debounce.searchNow("sahil");

        debounce.onTextChanged("");
        clock.advance(SearchDebounce.DELAY_MS);

        assertNull(repository.last().query);
        assertFalse(viewModel.getState().getValue().hasActiveFilters());
    }

    private void signIn() {
        viewModel.setSession("Bearer token-a");
    }

    /** Runs scheduled tasks when the test moves the clock past their time. */
    private static final class ManualScheduler implements SearchDebounce.Scheduler {
        private final List<Runnable> tasks = new ArrayList<>();
        private final List<Long> dueTimes = new ArrayList<>();
        private long now;

        @Override
        public void schedule(@NonNull Runnable task, long delayMs) {
            tasks.add(task);
            dueTimes.add(now + delayMs);
        }

        @Override
        public void cancel(@NonNull Runnable task) {
            int index;
            while ((index = tasks.indexOf(task)) >= 0) {
                tasks.remove(index);
                dueTimes.remove(index);
            }
        }

        void advance(long ms) {
            now += ms;
            for (int i = 0; i < tasks.size(); ) {
                if (dueTimes.get(i) <= now) {
                    Runnable task = tasks.remove(i);
                    dueTimes.remove(i);
                    task.run();
                } else {
                    i++;
                }
            }
        }
    }
}
