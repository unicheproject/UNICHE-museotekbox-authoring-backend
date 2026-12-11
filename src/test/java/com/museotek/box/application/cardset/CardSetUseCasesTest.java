package com.museotek.box.application.cardset;

import com.museotek.box.application.authorization.PlatformAdminGuard;
import com.museotek.box.application.authorization.PlatformAdminRequiredException;
import com.museotek.box.application.carddesign.CardDesignInput;
import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.cardset.CardSet;
import com.museotek.box.domain.cardset.CardSetItem;
import com.museotek.box.domain.cardset.CardSetNameTakenException;
import com.museotek.box.domain.cardset.CardSetNotFoundException;
import com.museotek.box.domain.cardset.InvalidCardSetException;
import com.museotek.box.domain.scanobject.CardColour;
import com.museotek.box.infrastructure.repository.CardSetRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

// Create, update and delete with the repository mocked, plus the item checks in CardSetRules.
class CardSetUseCasesTest {

    private static final Instant CREATED = Instant.parse("2026-11-01T10:00:00Z");
    private static final Instant NOW = Instant.parse("2026-11-27T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private static final CardDesignInput RED = new CardDesignInput("COLOURED_CARD", "Red card", 10, "RED", null, null);
    private static final CardDesignInput OWL = new CardDesignInput("THREE_D_PRINTED_OBJECT", "Owl", 2, null, null, "owl.stl");
    private static final CardDesignInput MAP = new CardDesignInput("PRINTED_IMAGE", "Old map", 1, null, "map.png", null);

    private final PlatformAdminGuard platformAdminGuard = mock(PlatformAdminGuard.class);
    private final CardSetRepository cardSetRepository = mock(CardSetRepository.class);

    private final CreateCardSetUseCase create = new CreateCardSetUseCase(platformAdminGuard, cardSetRepository, CLOCK);
    private final UpdateCardSetUseCase update = new UpdateCardSetUseCase(platformAdminGuard, cardSetRepository, CLOCK);
    private final DeleteCardSetUseCase delete = new DeleteCardSetUseCase(platformAdminGuard, cardSetRepository);

    {
        when(cardSetRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void create_savesTheSetWithItsItemsInOrder() {
        CardSet set = create.execute(" Colours starter ", " Ten red cards ", List.of(RED, OWL, MAP));

        assertThat(set.getName()).isEqualTo("Colours starter");
        assertThat(set.getDescription()).isEqualTo("Ten red cards");
        assertThat(set.getItems())
                .extracting(CardSetItem::getPosition, item -> item.getDesign().getKind(), CardSetItem::getQuantity)
                .containsExactly(tuple(0, CardKind.COLOURED_CARD, 10),
                        tuple(1, CardKind.THREE_D_PRINTED_OBJECT, 2),
                        tuple(2, CardKind.PRINTED_IMAGE, 1));
        assertThat(set.getItems().get(0).getDesign().getColour()).isEqualTo(CardColour.RED);
        assertThat(set.getItems().get(1).getDesign().getModelRef()).isEqualTo("owl.stl");
        assertThat(set.getItems().get(2).getDesign().getImageUrl()).isEqualTo("map.png");
        assertThat(set.getItems()).allMatch(item -> item.getCardSet() == set);
        assertThat(set.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void create_anEmptyDescription_isNone() {
        assertThat(create.execute("Colours", " ", List.of(RED)).getDescription()).isNull();
    }

    @Test
    void create_notAPlatformAdmin_touchesNothing() {
        doThrow(new PlatformAdminRequiredException("no")).when(platformAdminGuard).requirePlatformAdmin();

        assertThatThrownBy(() -> create.execute("Colours", null, List.of(RED))).isInstanceOf(PlatformAdminRequiredException.class);
        verifyNoInteractions(cardSetRepository);
    }

    @Test
    void create_aTakenName_is409() {
        when(cardSetRepository.existsByNameIgnoreCase("Colours")).thenReturn(true);

        assertThatThrownBy(() -> create.execute("Colours", null, List.of(RED))).isInstanceOf(CardSetNameTakenException.class);
        verify(cardSetRepository, never()).save(any());
    }

    @Test
    void create_badSets_areRefused() {
        assertInvalid(" ", List.of(RED), "A set needs a name");
        assertInvalid("Colours", null, "At least one item");
        assertInvalid("Colours", List.of(), "At least one item");
        assertInvalid("Colours", Collections.nCopies(101, RED), "At most 100");
        assertInvalid("Colours", Collections.nCopies(100, new CardDesignInput("COLOURED_CARD", "Red card", 11, "RED", null, null)),
                "A set can have at most 1000 cards in all, so that it can be ordered; this one has 1100");
        assertInvalid("Colours", Arrays.asList(RED, null), "Item 2 is empty");
    }

    @Test
    void create_badItems_areRefused_namingTheItem() {
        assertInvalid("Colours", List.of(RED, new CardDesignInput("DRAFT", "x", 1, null, null, null)), "Item 2: unknown kind DRAFT");
        assertInvalid("Colours", List.of(RED, new CardDesignInput("ACTION_ROLE", "x", 1, null, null, null)), "Item 2 needs an actionRole");
        assertInvalid("Colours", List.of(new CardDesignInput("ACTION_ROLE", "x", 1, null, null, null, "MAYBE")), "Item 1: An action role's type is one of");
        assertInvalid("Colours", List.of(new CardDesignInput("ACTION_ROLE", "x", 1, "RED", null, null, "EXIT")), "only an actionRole");
        assertInvalid("Colours", List.of(new CardDesignInput("COLOURED_CARD", "x", 1, "RED", null, null, "EXIT")), "only a colour");
        assertInvalid("Colours", List.of(new CardDesignInput(null, "x", 1, "RED", null, null)), "needs a kind");
        assertInvalid("Colours", List.of(new CardDesignInput("COLOURED_CARD", " ", 1, "RED", null, null)), "needs a name");
        assertInvalid("Colours", List.of(new CardDesignInput("COLOURED_CARD", "x", 0, "RED", null, null)), "quantity");
        assertInvalid("Colours", List.of(new CardDesignInput("COLOURED_CARD", "x", null, "RED", null, null)), "quantity");
        assertInvalid("Colours", List.of(new CardDesignInput("COLOURED_CARD", "x", 10_001, "RED", null, null)), "quantity");
        assertInvalid("Colours", List.of(new CardDesignInput("COLOURED_CARD", "x", 1, null, null, null)), "needs a colour");
        assertInvalid("Colours", List.of(new CardDesignInput("COLOURED_CARD", "x", 1, "PINK", null, null)), "unknown colour PINK");
        assertInvalid("Colours", List.of(new CardDesignInput("COLOURED_CARD", "x", 1, "RED", "a.png", null)), "only a colour");
        // Same rule as a card's own type: an image URL or model reference is never a colour or action role name.
        assertInvalid("Colours", List.of(new CardDesignInput("PRINTED_IMAGE", "x", 1, null, "Green", null)), "Item 1: Green is a colour");
        assertInvalid("Colours", List.of(new CardDesignInput("THREE_D_PRINTED_OBJECT", "x", 1, null, null, "exit")), "Item 1: exit is an action role");
        assertInvalid("Colours", List.of(new CardDesignInput("PRINTED_IMAGE", "x", 1, null, " ", null)), "needs an imageUrl");
        assertInvalid("Colours", List.of(new CardDesignInput("PRINTED_IMAGE", "x", 1, "RED", "a.png", null)), "only an imageUrl");
        assertInvalid("Colours", List.of(new CardDesignInput("THREE_D_PRINTED_OBJECT", "x", 1, null, null, null)), "needs a modelRef");
        assertInvalid("Colours", List.of(new CardDesignInput("THREE_D_PRINTED_OBJECT", "x", 1, null, "a.png", "m")), "only a modelRef");
    }

    @Test
    void update_replacesNameDescriptionAndItems() {
        CardSet set = stored();

        CardSet updated = update.execute(5L, "Animals", null, List.of(OWL));

        assertThat(updated.getName()).isEqualTo("Animals");
        assertThat(updated.getDescription()).isNull();
        assertThat(updated.getItems()).extracting(item -> item.getDesign().getName()).containsExactly("Owl");
        assertThat(updated.getCreatedAt()).isEqualTo(CREATED);
        assertThat(updated.getUpdatedAt()).isEqualTo(NOW);
        verify(cardSetRepository).save(set);
    }

    @Test
    void update_badItems_leaveTheSetAsItWas() {
        CardSet set = stored();

        assertThatThrownBy(() -> update.execute(5L, "Animals", null, List.of()))
                .isInstanceOf(InvalidCardSetException.class);
        assertThat(set.getName()).isEqualTo("Colours");
        assertThat(set.getItems()).hasSize(1);
        verify(cardSetRepository, never()).save(any());
    }

    @Test
    void update_toAnotherSetsName_is409() {
        stored();
        when(cardSetRepository.existsByNameIgnoreCaseAndIdNot("Animals", 5L)).thenReturn(true);

        assertThatThrownBy(() -> update.execute(5L, "Animals", null, List.of(OWL))).isInstanceOf(CardSetNameTakenException.class);
    }

    @Test
    void update_unknown_is404() {
        when(cardSetRepository.findWithItemsById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> update.execute(5L, "Animals", null, List.of(OWL))).isInstanceOf(CardSetNotFoundException.class);
    }

    @Test
    void delete_deletesTheSet_andNeedsAnAdmin() {
        CardSet set = stored();

        delete.execute(5L);

        verify(platformAdminGuard).requirePlatformAdmin();
        verify(cardSetRepository).delete(set);
    }

    @Test
    void delete_unknown_is404() {
        when(cardSetRepository.findWithItemsById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> delete.execute(5L)).isInstanceOf(CardSetNotFoundException.class);
    }

    private void assertInvalid(String name, List<CardDesignInput> items, String message) {
        assertThatThrownBy(() -> create.execute(name, null, items))
                .isInstanceOf(InvalidCardSetException.class)
                .hasMessageContaining(message);
    }

    private CardSet stored() {
        CardSet set = new CardSet();
        set.setId(5L);
        set.setName("Colours");
        set.setDescription("Ten red cards");
        set.replaceItems(CardSetRules.requireItems(List.of(RED)));
        set.setCreatedAt(CREATED);
        set.setUpdatedAt(CREATED);
        when(cardSetRepository.findWithItemsById(5L)).thenReturn(Optional.of(set));
        return set;
    }
}
