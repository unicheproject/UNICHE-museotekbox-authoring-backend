package com.museotek.box.application.collection;

import com.museotek.box.domain.collection.InvalidCollectionException;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CollectionRulesTest {

    private final ScanObjectRepository scanObjectRepository = mock(ScanObjectRepository.class);
    private final CollectionRules rules = new CollectionRules(scanObjectRepository);
    private final UUID orgId = UUID.randomUUID();

    @Test
    void theName_isTrimmed() {
        assertThat(rules.requireName("  Colours ")).isEqualTo("Colours");
    }

    @Test
    void aBlankMissingOrTooLongName_isRefused() {
        assertThatThrownBy(() -> rules.requireName(" ")).isInstanceOf(InvalidCollectionException.class);
        assertThatThrownBy(() -> rules.requireName(null)).isInstanceOf(InvalidCollectionException.class);
        assertThatThrownBy(() -> rules.requireName("x".repeat(256))).isInstanceOf(InvalidCollectionException.class);
        assertThat(rules.requireName("x".repeat(255))).hasSize(255);
    }

    @Test
    void noCards_isAnEmptySet_withoutAQuery() {
        assertThat(rules.requireOwnCards(orgId, null)).isEmpty();
        assertThat(rules.requireOwnCards(orgId, List.of())).isEmpty();
        verifyNoInteractions(scanObjectRepository);
    }

    @Test
    void moreThan5000Cards_isRefused_withoutAQuery() {
        List<Long> tooMany = LongStream.rangeClosed(1, 5001).boxed().toList();

        assertThatThrownBy(() -> rules.requireOwnCards(orgId, tooMany))
                .isInstanceOf(InvalidCollectionException.class).hasMessageContaining("5000");
        verifyNoInteractions(scanObjectRepository);
    }

    @Test
    void theOrgsOwnCards_areKeptInOrder_withoutRepeats() {
        when(scanObjectRepository.findIdsByOrgIdAndIdIn(eq(orgId), any())).thenReturn(List.of(1L, 2L));

        Set<Long> ids = rules.requireOwnCards(orgId, List.of(2L, 1L, 2L));

        assertThat(ids).containsExactly(2L, 1L);
    }

    @Test
    void anUnknownOrAnotherOrgsCard_isRefused_namingIt() {
        when(scanObjectRepository.findIdsByOrgIdAndIdIn(eq(orgId), any())).thenReturn(List.of(1L));

        assertThatThrownBy(() -> rules.requireOwnCards(orgId, List.of(1L, 9L)))
                .isInstanceOf(InvalidCollectionException.class)
                .hasMessageContaining("[9]");
    }

    @Test
    void anEmptyCardId_isRefused() {
        assertThatThrownBy(() -> rules.requireOwnCards(orgId, Arrays.asList(1L, null)))
                .isInstanceOf(InvalidCollectionException.class);
    }
}
