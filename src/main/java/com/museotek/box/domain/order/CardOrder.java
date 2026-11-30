package com.museotek.box.domain.order;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
import java.util.UUID;

/**
 * An organisation's order for physical cards. A manager places it (PENDING) and may cancel it while it is pending; a
 * platform admin fulfils it once the cards are made and sent. Fulfilling creates the organisation's cards, without
 * RFID tags (the museum scans each one in later), and a collection holding them. No prices or payment.
 */
@Entity
@Table(name = "card_orders")
@Getter
@Setter
@NoArgsConstructor
public class CardOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 31)
    private CardOrderStatus status;

    @Column(name = "note", length = 1000)
    private String note;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    private List<CardOrderItem> items = new ArrayList<>();

    // JWT subjects, like users.subject.
    @Column(name = "created_by", length = 255)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "fulfilled_by", length = 255)
    private String fulfilledBy;

    @Column(name = "fulfilled_at")
    private Instant fulfilledAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    // The collection made on fulfilment; empty before that, or if the organisation deleted it.
    @Column(name = "collection_id")
    private Long collectionId;

    // The set this order was made from; empty for an order of single cards, or if the set was deleted since.
    @Column(name = "set_id")
    private Long setId;

    // The set's name when the order was placed, kept even if the set is renamed or deleted. Names the collection.
    @Column(name = "set_name", length = 255)
    private String setName;

    public void addItem(CardOrderItem item) {
        item.setOrder(this);
        item.setPosition(items.size());
        items.add(item);
    }

    public int totalCards() {
        return items.stream().mapToInt(CardOrderItem::getQuantity).sum();
    }
}
