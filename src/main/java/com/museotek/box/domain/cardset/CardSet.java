package com.museotek.box.domain.cardset;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * A set: one of the platform's ready-made bundles of cards, the same for every organisation and managed by platform
 * admins. It lists card designs with quantities ({@link CardSetItem}), not real cards: a real card belongs to one
 * organisation and has its own RFID tag. An organisation orders a set as a whole; the order copies its items.
 */
@Entity
@Table(name = "card_sets")
@Getter
@Setter
@NoArgsConstructor
public class CardSet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    // Unique, ignoring case.
    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "description", length = 1000)
    private String description;

    // In the order the admin listed them. Replacing the list deletes the old rows (orphanRemoval).
    @OneToMany(mappedBy = "cardSet", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    private List<CardSetItem> items = new ArrayList<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Replaces the items with these, numbering them in order. */
    public void replaceItems(List<CardSetItem> newItems) {
        items.clear();
        int position = 0;
        for (CardSetItem item : newItems) {
            item.setCardSet(this);
            item.setPosition(position++);
            items.add(item);
        }
    }
}
