package com.microide.backend.build.worker.isolation;

import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Runs a build task under a hard wall-clock deadline (MI-112): if the task exceeds the limit it is cancelled
 * (interrupted) and reported as timed out — "limit oshganda job to'xtaydi". This is the in-process analogue of
 * the container {@code --stop-timeout}; the production worker also relies on the container-level timeout.
 */
public final class TimeoutGuard {

    /** Outcome of a guarded run. */
    public record Result<T>(boolean timedOut, T value, Throwable error) {
        public static <T> Result<T> completed(T value) {
            return new Result<>(false, value, null);
        }

        public static <T> Result<T> timeout() {
            return new Result<>(true, null, null);
        }

        public static <T> Result<T> failed(Throwable error) {
            return new Result<>(false, null, error);
        }
    }

    private TimeoutGuard() {
    }

    public static <T> Result<T> run(long timeoutMs, Callable<T> task) {
        ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "build-timeout-guard");
            thread.setDaemon(true);
            return thread;
        });
        try {
            Future<T> future = executor.submit(task);
            try {
                return Result.completed(future.get(timeoutMs, TimeUnit.MILLISECONDS));
            } catch (TimeoutException e) {
                future.cancel(true); // interrupt the runaway task
                return Result.timeout();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                future.cancel(true);
                return Result.failed(e);
            } catch (ExecutionException | CancellationException e) {
                return Result.failed(e.getCause() != null ? e.getCause() : e);
            }
        } finally {
            executor.shutdownNow();
        }
    }
}
