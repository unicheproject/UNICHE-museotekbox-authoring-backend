package com.museotek.box.domain.cardset;

import com.museotek.box.domain.carddesign.CardDesign;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One line of a {@link CardSet}: a card design and how many of it. */
@Entity
@Table(name = "card_set_items")
@Getter
@Setter
@NoArgsConstructor
public class CardSetItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "card_set_id", nullable = false)
    private CardSet cardSet;

    @Column(name = "position", nullable = false)
    private int position;

    @Embedded
    private CardDesign design;

    // At least 1.
    @Column(name = "quantity", nullable = false)
    private int quantity;

    public static CardSetItem of(CardDesign design, int quantity) {
        CardSetItem item = new CardSetItem();
        item.setDesign(design);
        item.setQuantity(quantity);
        return item;
    }
}
