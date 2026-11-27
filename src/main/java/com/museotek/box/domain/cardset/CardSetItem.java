package com.museotek.box.domain.cardset;

import com.museotek.box.domain.scanobject.CardColour;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

/**
 * One line of a {@link CardSet}: a card design and how many of it. Each kind has its own detail, like the real cards:
 * a colour for a coloured card, an image for a printed image, a model for a 3D-printed object.
 */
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

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 31)
    private CardSetItemKind kind;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    // At least 1.
    @Column(name = "quantity", nullable = false)
    private int quantity;

    // COLOURED_CARD only.
    @Enumerated(EnumType.STRING)
    @Column(name = "colour", length = 31)
    private CardColour colour;

    // PRINTED_IMAGE only.
    @Column(name = "image_url", length = 255)
    private String imageUrl;

    // THREE_D_PRINTED_OBJECT only.
    @Column(name = "model_ref", length = 255)
    private String modelRef;
}
