package com.museotek.box.domain.order;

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

/** One line of a {@link CardOrder}: a card design and how many of it. */
@Entity
@Table(name = "card_order_items")
@Getter
@Setter
@NoArgsConstructor
public class CardOrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "card_order_id", nullable = false)
    private CardOrder order;

    @Column(name = "position", nullable = false)
    private int position;

    @Embedded
    private CardDesign design;

    // At least 1.
    @Column(name = "quantity", nullable = false)
    private int quantity;

    public static CardOrderItem of(CardDesign design, int quantity) {
        CardOrderItem item = new CardOrderItem();
        item.setDesign(design);
        item.setQuantity(quantity);
        return item;
    }
}
