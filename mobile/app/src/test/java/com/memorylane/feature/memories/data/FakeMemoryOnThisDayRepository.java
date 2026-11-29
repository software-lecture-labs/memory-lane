package com.memorylane.feature.memories.data;

import com.memorylane.core.network.ApiError;
import com.memorylane.core.network.ApiResult;
import com.memorylane.core.network.Cancellable;
import com.memorylane.core.network.ResultCallback;

import java.util.ArrayList;
import java.util.List;

/**
 * In-memory {@link MemoryOnThisDayRepository} for unit tests. Every call is recorded and stays
 * pending until the test answers it. It keeps the interface contract: an answer to a cancelled
 * request is dropped, and a request is answered at most once.
 */
public final class FakeMemoryOnThisDayRepository implements MemoryOnThisDayRepository {
    public final List<Request> requests = new ArrayList<>();

    @Override
    public Cancellable onThisDay(String authorization, String date, ResultCallback<MemoryApi.OnThisDay> callback) {
        Request request = new Request(authorization, date, callback);
        requests.add(request);
        return () -> request.cancelled = true;
    }

    public Request last() {
        if (requests.isEmpty()) throw new AssertionError("No on-this-day request was made");
        return requests.get(requests.size() - 1);
    }

    /** A contract answer for {@code date} with these memories, not truncated. */
    public static MemoryApi.OnThisDay answer(String date, MemoryApi.Memory... memories) {
        return new MemoryApi.OnThisDay(date, List.of(memories), 20, memories.length, false);
    }

    public static final class Request {
        public final String authorization;
        /** The day exactly as sent, {@code YYYY-MM-DD}. */
        public final String date;
        private final ResultCallback<MemoryApi.OnThisDay> callback;
        private boolean cancelled;
        private boolean answered;

        private Request(String authorization, String date, ResultCallback<MemoryApi.OnThisDay> callback) {
            this.authorization = authorization;
            this.date = date;
            this.callback = callback;
        }

        public boolean isCancelled() { return cancelled; }

        public void succeed(MemoryApi.OnThisDay answer) {
            answer(ApiResult.success(answer));
        }

        public void fail(ApiError error) {
            answer(ApiResult.failure(error));
        }

        private void answer(ApiResult<MemoryApi.OnThisDay> result) {
            if (answered) throw new AssertionError("Request for " + date + " was already answered");
            answered = true;
            if (!cancelled) callback.onResult(result);
        }
    }
}
