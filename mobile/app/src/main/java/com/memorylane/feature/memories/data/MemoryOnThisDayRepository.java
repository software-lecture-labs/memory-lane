package com.memorylane.feature.memories.data;

import com.memorylane.core.network.Cancellable;
import com.memorylane.core.network.ResultCallback;

/**
 * Reads the signed-in user's memories from earlier years on a given day (ML-26, contract
 * "Tarihte Bugün"). The "Tarihte Bugün" card depends on this interface only (ISP/DIP); the
 * remote implementation and test fakes are interchangeable behind it.
 *
 * <p>Contract: the callback runs exactly once with a success or an {@code ApiError}, unless the
 * returned {@link Cancellable} was cancelled first; then it never runs.
 */
public interface MemoryOnThisDayRepository {
    /**
     * Memories whose month and day equal {@code date} and whose year is earlier, nearest year first.
     *
     * @param authorization full header value, e.g. {@code "Bearer <token>"}
     * @param date the device's local date as {@code YYYY-MM-DD}
     */
    Cancellable onThisDay(String authorization, String date, ResultCallback<MemoryApi.OnThisDay> callback);
}
