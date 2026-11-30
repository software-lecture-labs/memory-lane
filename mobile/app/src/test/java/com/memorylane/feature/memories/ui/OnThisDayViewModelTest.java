package com.memorylane.feature.memories.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.memorylane.core.network.ApiError;
import com.memorylane.feature.memories.data.FakeMemoryOnThisDayRepository;
import com.memorylane.feature.memories.data.MemoryApi;
import com.memorylane.feature.memories.data.MemoryFixtures;

import org.junit.Rule;
import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

public class OnThisDayViewModelTest {
    private static final String SESSION = "Bearer token-a";
    private static final String TODAY = "2026-11-29";

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private final FakeMemoryOnThisDayRepository repository = new FakeMemoryOnThisDayRepository();
    private final AtomicReference<LocalDate> today = new AtomicReference<>(LocalDate.parse(TODAY));
    private final OnThisDayViewModel viewModel = new OnThisDayViewModel(repository, today::get);

    private static final MemoryApi.Memory NEARER = MemoryFixtures.memory("m2", "Doğum günü kahvaltısı", "", "2024-11-29");
    private static final MemoryApi.Memory OLDER = MemoryFixtures.memory("m1", "İlk kar", "", "2021-11-29");

    @Test
    public void startAsksForTheDevicesDayWithTheSessionAndStaysHiddenMeanwhile() {
        viewModel.start(SESSION);

        assertEquals(1, repository.requests.size());
        assertEquals(SESSION, repository.last().authorization);
        assertEquals(TODAY, repository.last().date);
        assertEquals(OnThisDayUiState.Status.HIDDEN, state().getStatus());
    }

    @Test
    public void matchesAreShownInServerOrderForTheDay() {
        viewModel.start(SESSION);

        repository.last().succeed(FakeMemoryOnThisDayRepository.answer(TODAY, NEARER, OLDER));

        assertEquals(OnThisDayUiState.Status.CONTENT, state().getStatus());
        assertEquals(List.of(NEARER, OLDER), state().getMemories());
        assertEquals(LocalDate.parse(TODAY), state().getDate());
        assertFalse(state().isTruncated());
    }

    @Test
    public void truncatedAnswerIsReported() {
        viewModel.start(SESSION);

        repository.last().succeed(new MemoryApi.OnThisDay(TODAY, List.of(NEARER), 1, 1, true));

        assertEquals(OnThisDayUiState.Status.CONTENT, state().getStatus());
        assertTrue(state().isTruncated());
    }

    @Test
    public void noMatchHidesTheCard() {
        viewModel.start(SESSION);

        repository.last().succeed(FakeMemoryOnThisDayRepository.answer(TODAY));

        assertEquals(OnThisDayUiState.Status.HIDDEN, state().getStatus());
        assertTrue(state().getMemories().isEmpty());
        assertNull(state().getDate());
    }

    @Test
    public void failedLoadHidesTheCard() {
        viewModel.start(SESSION);

        repository.last().fail(ApiError.network());

        assertEquals(OnThisDayUiState.Status.HIDDEN, state().getStatus());
    }

    @Test
    public void unauthorizedHidesTheCardAndStopsAsking() {
        viewModel.start(SESSION);

        repository.last().fail(ApiError.http(401, "INVALID_SESSION", "Oturum geçersiz."));

        assertEquals(OnThisDayUiState.Status.HIDDEN, state().getStatus());
        viewModel.refresh();
        assertEquals("no request without a session", 1, repository.requests.size());
    }

    @Test
    public void answerBreakingTheContractHidesTheCardInsteadOfDrawingHalfOfIt() {
        List<MemoryApi.OnThisDay> broken = List.of(
                FakeMemoryOnThisDayRepository.answer("2026-11-28", NEARER),
                new MemoryApi.OnThisDay(TODAY, null, 20, 0, false),
                new MemoryApi.OnThisDay(TODAY, Arrays.asList(NEARER, null), 20, 2, false),
                FakeMemoryOnThisDayRepository.answer(TODAY, NEARER, MemoryFixtures.memory("", "Başlık", "", "2023-11-29")),
                FakeMemoryOnThisDayRepository.answer(TODAY, NEARER, MemoryFixtures.memory("m3", " ", "", "2023-11-29")),
                FakeMemoryOnThisDayRepository.answer(TODAY, NEARER, MemoryFixtures.memory("m3", "Başlık", "", "dün")),
                FakeMemoryOnThisDayRepository.answer(TODAY, NEARER, MemoryFixtures.memory("m3", "Başlık", "", "2023-11-28")),
                FakeMemoryOnThisDayRepository.answer(TODAY, NEARER, MemoryFixtures.memory("m3", "Başlık", "", TODAY)));
        for (MemoryApi.OnThisDay answer : broken) {
            OnThisDayViewModel model = new OnThisDayViewModel(repository, today::get);
            model.start(SESSION);

            repository.last().succeed(answer);

            assertEquals(String.valueOf(answer), OnThisDayUiState.Status.HIDDEN, model.getState().getValue().getStatus());
        }
    }

    @Test
    public void sameSessionOnTheSameDayAgainSendsNothing() {
        viewModel.start(SESSION);
        viewModel.start(SESSION);
        assertEquals("not while the first request is in flight", 1, repository.requests.size());

        repository.last().succeed(FakeMemoryOnThisDayRepository.answer(TODAY, NEARER));
        viewModel.start(SESSION);

        assertEquals(1, repository.requests.size());
        assertEquals(OnThisDayUiState.Status.CONTENT, state().getStatus());
    }

    @Test
    public void startOnANewDayAsksAgainAndDropsYesterdaysCard() {
        viewModel.start(SESSION);
        repository.last().succeed(FakeMemoryOnThisDayRepository.answer(TODAY, NEARER));

        today.set(LocalDate.parse("2026-11-30"));
        viewModel.start(SESSION);

        assertEquals(2, repository.requests.size());
        assertEquals("2026-11-30", repository.last().date);
        assertEquals(OnThisDayUiState.Status.HIDDEN, state().getStatus());
    }

    @Test
    public void newSessionCancelsTheOldRequestAndIgnoresItsLateAnswer() {
        viewModel.start(SESSION);
        FakeMemoryOnThisDayRepository.Request old = repository.last();

        viewModel.start("Bearer token-b");
        old.succeed(FakeMemoryOnThisDayRepository.answer(TODAY, NEARER));

        assertTrue(old.isCancelled());
        assertEquals(OnThisDayUiState.Status.HIDDEN, state().getStatus());
        assertEquals("Bearer token-b", repository.last().authorization);
    }

    @Test
    public void newSessionHidesThePreviousAccountsCardAtOnceAndAsksWithTheNewSession() {
        viewModel.start(SESSION);
        repository.last().succeed(FakeMemoryOnThisDayRepository.answer(TODAY, NEARER));
        assertEquals(OnThisDayUiState.Status.CONTENT, state().getStatus());

        viewModel.start("Bearer token-b");

        assertEquals("hidden before the new answer", OnThisDayUiState.Status.HIDDEN, state().getStatus());
        assertTrue(state().getMemories().isEmpty());
        assertEquals(2, repository.requests.size());
        assertEquals("Bearer token-b", repository.last().authorization);
        assertEquals(TODAY, repository.last().date);
    }

    @Test
    public void signingOutCancelsTheRequestAndHidesTheCard() {
        viewModel.start(SESSION);
        repository.last().succeed(FakeMemoryOnThisDayRepository.answer(TODAY, NEARER));
        viewModel.refresh();
        FakeMemoryOnThisDayRepository.Request pending = repository.last();

        viewModel.start(null);

        assertTrue(pending.isCancelled());
        assertEquals(OnThisDayUiState.Status.HIDDEN, state().getStatus());
    }

    @Test
    public void signedOutMakesNoRequest() {
        viewModel.start(null);
        viewModel.refresh();

        assertEquals(0, repository.requests.size());
        assertEquals(OnThisDayUiState.Status.HIDDEN, state().getStatus());
    }

    @Test
    public void clearingTheViewModelCancelsTheRequestInFlight() {
        viewModel.start(SESSION);
        FakeMemoryOnThisDayRepository.Request pending = repository.last();

        viewModel.onCleared();
        pending.succeed(FakeMemoryOnThisDayRepository.answer(TODAY, NEARER));

        assertTrue(pending.isCancelled());
        assertEquals(OnThisDayUiState.Status.HIDDEN, state().getStatus());
    }

    @Test
    public void refreshAlwaysAsksAgainKeepsTheCardUntilTheAnswerAndShowsTheNewMemory() {
        viewModel.start(SESSION);
        repository.last().succeed(FakeMemoryOnThisDayRepository.answer(TODAY, OLDER));

        viewModel.refresh();
        assertEquals(2, repository.requests.size());
        assertEquals(TODAY, repository.last().date);
        assertEquals("card stays while reloading", List.of(OLDER), state().getMemories());
        // A memory for this day in an earlier year was added meanwhile.
        repository.last().succeed(FakeMemoryOnThisDayRepository.answer(TODAY, NEARER, OLDER));

        assertEquals(List.of(NEARER, OLDER), state().getMemories());
    }

    @Test
    public void refreshCancelsTheRequestInFlightAndIgnoresItsLateAnswer() {
        viewModel.start(SESSION);
        FakeMemoryOnThisDayRepository.Request first = repository.last();

        viewModel.refresh();
        first.succeed(FakeMemoryOnThisDayRepository.answer(TODAY, OLDER));

        assertTrue(first.isCancelled());
        assertEquals(OnThisDayUiState.Status.HIDDEN, state().getStatus());
        repository.last().succeed(FakeMemoryOnThisDayRepository.answer(TODAY, NEARER));
        assertEquals(List.of(NEARER), state().getMemories());
    }

    @Test
    public void refreshAfterAFailedLoadTriesAgain() {
        viewModel.start(SESSION);
        repository.last().fail(ApiError.network());

        viewModel.refresh();
        repository.last().succeed(FakeMemoryOnThisDayRepository.answer(TODAY, NEARER));

        assertEquals(2, repository.requests.size());
        assertEquals(OnThisDayUiState.Status.CONTENT, state().getStatus());
    }

    @Test
    public void refreshOnANewDayAsksForThatDay() {
        viewModel.start(SESSION);
        repository.last().succeed(FakeMemoryOnThisDayRepository.answer(TODAY, NEARER));

        today.set(LocalDate.parse("2026-11-30"));
        viewModel.refresh();

        assertEquals("2026-11-30", repository.last().date);
        assertEquals(OnThisDayUiState.Status.HIDDEN, state().getStatus());
    }

    private OnThisDayUiState state() {
        return viewModel.getState().getValue();
    }
}
