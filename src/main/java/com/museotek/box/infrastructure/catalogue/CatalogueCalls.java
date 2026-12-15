package com.museotek.box.infrastructure.catalogue;

import jakarta.annotation.PreDestroy;
import org.slf4j.MDC;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;

/**
 * Runs several Catalogue calls at the same time, for pages that need one call per organisation or per project.
 * Each call runs with the caller's security context, so {@link CatalogueClient} still sends the caller's token, and
 * with the caller's log id. At most {@link #MAX_PARALLEL} calls of one batch run at once, so a big organisation
 * doesn't flood Catalogue. If a call fails, the others are cancelled and its exception is thrown as it is, so a
 * Catalogue 403 or 404 maps to the same response as a single call would.
 */
@Component
public class CatalogueCalls {

    static final int MAX_PARALLEL = 8;

    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    /** The results in the same order as the calls. */
    public <T> List<T> all(List<Supplier<T>> calls) {
        SecurityContext context = SecurityContextHolder.getContext();
        Map<String, String> logContext = MDC.getCopyOfContextMap();
        Semaphore permits = new Semaphore(MAX_PARALLEL);

        List<Future<T>> futures = new ArrayList<>();
        for (Supplier<T> call : calls) {
            futures.add(executor.submit(() -> {
                permits.acquire();
                SecurityContextHolder.setContext(context);
                if (logContext != null) {
                    MDC.setContextMap(logContext);
                }
                try {
                    return call.get();
                } finally {
                    SecurityContextHolder.clearContext();
                    MDC.clear();
                    permits.release();
                }
            }));
        }

        List<T> results = new ArrayList<>();
        try {
            for (Future<T> future : futures) {
                results.add(future.get());
            }
        } catch (ExecutionException e) {
            futures.forEach(future -> future.cancel(true));
            if (e.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new IllegalStateException("A Catalogue call failed", e.getCause());
        } catch (InterruptedException e) {
            futures.forEach(future -> future.cancel(true));
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for Catalogue", e);
        }
        return results;
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}
