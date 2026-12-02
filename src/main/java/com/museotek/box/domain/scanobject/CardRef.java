package com.museotek.box.domain.scanobject;

import com.museotek.box.domain.carddesign.CardKind;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * A kind of card, not one card: COLOURED_CARD/RED stands for every red card the organisation has. Rules wait for
 * one, and a scene starts with one, so any card that matches works. Checked with ScanObjectRules like a scan object's
 * kind and type. The owning entity names the columns.
 */
@Embeddable
@Getter
@EqualsAndHashCode
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CardRef {

    @Enumerated(EnumType.STRING)
    @Column(length = 31)
    private CardKind kind;

    @Column(length = 255)
    private String type;

    public CardRef(CardKind kind, String type) {
        this.kind = kind;
        this.type = type;
    }

    @Override
    public String toString() {
        return type == null ? kind.name() : kind + "/" + type;
    }
}
