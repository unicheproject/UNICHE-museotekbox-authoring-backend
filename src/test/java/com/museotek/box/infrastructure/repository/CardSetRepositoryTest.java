package com.museotek.box.infrastructure.repository;

import com.museotek.box.domain.carddesign.CardDesign;
import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.cardset.CardSet;
import com.museotek.box.domain.cardset.CardSetItem;
import com.museotek.box.domain.scanobject.CardColour;
import com.museotek.box.support.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Sets (changeset 0041) against real Postgres + Liquibase: items in order, replacing and deleting them, the name index.
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class CardSetRepositoryTest {

    @Autowired
    private TestEntityManager em;
    @Autowired
    private CardSetRepository repository;

    @Test
    void liquibaseSeedsTheColouredCardsSet_tenOfEachColour() {
        CardSet seeded = repository.findAllByOrderByNameAsc().stream()
                .filter(set -> set.getName().equals("Coloured cards"))
                .findFirst().orElseThrow();

        assertThat(seeded.getItems())
                .extracting(item -> item.getDesign().getKind(), item -> item.getDesign().getColour(), CardSetItem::getQuantity)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(CardKind.COLOURED_CARD, CardColour.RED, 10),
                        org.assertj.core.groups.Tuple.tuple(CardKind.COLOURED_CARD, CardColour.GREEN, 10),
                        org.assertj.core.groups.Tuple.tuple(CardKind.COLOURED_CARD, CardColour.YELLOW, 10),
                        org.assertj.core.groups.Tuple.tuple(CardKind.COLOURED_CARD, CardColour.WHITE, 10));
    }

    @Test
    void itemsAreStoredAndReadBackInOrder() {
        CardSet set = set("Colours", item("Red", CardColour.RED), item("Green", CardColour.GREEN), item("White", CardColour.WHITE));
        em.clear();

        CardSet read = repository.findWithItemsById(set.getId()).orElseThrow();

        assertThat(read.getItems()).extracting(item -> item.getDesign().getName()).containsExactly("Red", "Green", "White");
        assertThat(read.getItems().get(1).getDesign().getColour()).isEqualTo(CardColour.GREEN);
    }

    @Test
    void replacingTheItems_deletesTheOldRows() {
        CardSet set = set("Colours", item("Red", CardColour.RED), item("Green", CardColour.GREEN));
        em.clear();

        CardSet read = repository.findWithItemsById(set.getId()).orElseThrow();
        read.replaceItems(List.of(item("Yellow", CardColour.YELLOW)));
        repository.saveAndFlush(read);
        em.clear();

        assertThat(repository.findWithItemsById(set.getId()).orElseThrow().getItems())
                .extracting(item -> item.getDesign().getName()).containsExactly("Yellow");
        assertThat(itemRows(set.getId())).isEqualTo(1L);
    }

    @Test
    void deletingASet_deletesItsItems() {
        CardSet set = set("Colours", item("Red", CardColour.RED));
        em.clear();

        repository.delete(repository.findWithItemsById(set.getId()).orElseThrow());
        em.flush();

        assertThat(itemRows(set.getId())).isZero();
    }

    @Test
    void namesAreUnique_ignoringCase_andTheListIsByName() {
        set("Colours", item("Red", CardColour.RED));
        set("Animals", item("Red", CardColour.RED));
        em.clear();

        assertThat(repository.existsByNameIgnoreCase("COLOURS")).isTrue();
        assertThat(repository.findAllByOrderByNameAsc()).extracting(CardSet::getName).containsExactly("Animals", "Coloured cards", "Colours");
        assertThatThrownBy(() -> set("colours", item("Red", CardColour.RED))).hasMessageContaining("uk_card_sets_name");
    }

    @Test
    void aQuantityBelowOne_isRejectedByTheDatabase() {
        CardSetItem bad = item("Red", CardColour.RED);
        bad.setQuantity(0);

        assertThatThrownBy(() -> set("Colours", bad)).hasMessageContaining("ck_card_set_items_quantity");
    }

    private long itemRows(Long setId) {
        return (Long) em.getEntityManager()
                .createNativeQuery("select count(*) from card_set_items where card_set_id = :setId")
                .setParameter("setId", setId)
                .getSingleResult();
    }

    private CardSet set(String name, CardSetItem... items) {
        CardSet set = new CardSet();
        set.setName(name);
        set.replaceItems(List.of(items));
        set.setCreatedAt(Instant.now());
        set.setUpdatedAt(Instant.now());
        return em.persistAndFlush(set);
    }

    private static CardSetItem item(String name, CardColour colour) {
        CardDesign design = new CardDesign();
        design.setKind(CardKind.COLOURED_CARD);
        design.setName(name);
        design.setColour(colour);
        return CardSetItem.of(design, 3);
    }
}
