package com.museotek.box.domain.carddesign;

import com.museotek.box.domain.scanobject.ActionRole;
import com.museotek.box.domain.scanobject.CardColour;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * What a card looks like, without being a real card: no organisation, no RFID tag. Used by set items and order lines.
 * Each kind has exactly its own detail, like the real cards: a colour for a coloured card, an image for a printed
 * image, a model for a 3D-printed object.
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class CardDesign {

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 31)
    private CardKind kind;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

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

    // ACTION_ROLE only.
    @Enumerated(EnumType.STRING)
    @Column(name = "action_role", length = 31)
    private ActionRole actionRole;

    /** A separate copy, for putting a set item's design on an order line (two entities must not share one embeddable). */
    public CardDesign copy() {
        CardDesign copy = new CardDesign();
        copy.setKind(kind);
        copy.setName(name);
        copy.setColour(colour);
        copy.setImageUrl(imageUrl);
        copy.setModelRef(modelRef);
        copy.setActionRole(actionRole);
        return copy;
    }
}
