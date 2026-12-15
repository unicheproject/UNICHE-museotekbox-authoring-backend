package com.museotek.box.infrastructure.catalogue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CatalogueCallsTest {

    private final CatalogueCalls calls = new CatalogueCalls();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        calls.shutdown();
    }

    @Test
    void results_comeBackInTheOrderOfTheCalls() {
        List<Supplier<Integer>> work = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            int value = i;
            work.add(() -> {
                sleep(20 - value);
                return value;
            });
        }

        assertThat(calls.all(work)).containsExactlyElementsOf(
                java.util.stream.IntStream.range(0, 20).boxed().toList());
    }

    @Test
    void eachCall_runsWithTheCallersSecurityContext() {
        Authentication caller = new TestingAuthenticationToken("curator", null);
        SecurityContextHolder.getContext().setAuthentication(caller);

        List<Authentication> seen = calls.all(List.of(
                () -> SecurityContextHolder.getContext().getAuthentication(),
                () -> SecurityContextHolder.getContext().getAuthentication()));

        assertThat(seen).containsExactly(caller, caller);
    }

    @Test
    void atMostEightCalls_runAtOnce() {
        AtomicInteger running = new AtomicInteger();
        AtomicInteger most = new AtomicInteger();
        List<Supplier<Integer>> work = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            work.add(() -> {
                most.accumulateAndGet(running.incrementAndGet(), Math::max);
                sleep(20);
                running.decrementAndGet();
                return 0;
            });
        }

        calls.all(work);

        assertThat(most.get()).isBetween(2, CatalogueCalls.MAX_PARALLEL);
    }

    @Test
    void aFailingCall_throwsItsOwnException() {
        CatalogueForbiddenException forbidden = new CatalogueForbiddenException("not a member");

        assertThatThrownBy(() -> calls.all(List.<Supplier<Integer>>of(() -> 1, () -> {
            throw forbidden;
        }))).isSameAs(forbidden);
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
