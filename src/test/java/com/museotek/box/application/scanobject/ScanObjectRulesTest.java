package com.museotek.box.application.scanobject;

import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.scanobject.InvalidScanObjectException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScanObjectRulesTest {

    @Test
    void kind_isParsed() {
        assertThat(ScanObjectRules.requireKind("PRINTED_IMAGE")).isEqualTo(CardKind.PRINTED_IMAGE);
    }

    @Test
    void kind_missingOrUnknown_isRejected() {
        assertThatThrownBy(() -> ScanObjectRules.requireKind(null))
                .isInstanceOf(InvalidScanObjectException.class).hasMessageContaining("A kind is needed");
        assertThatThrownBy(() -> ScanObjectRules.requireKind("STICKER"))
                .isInstanceOf(InvalidScanObjectException.class).hasMessageContaining("Unknown kind STICKER");
    }

    @Test
    void colouredCard_takesAColour_storedInCapitals() {
        assertThat(ScanObjectRules.requireType(CardKind.COLOURED_CARD, "RED")).isEqualTo("RED");
        assertThat(ScanObjectRules.requireType(CardKind.COLOURED_CARD, " green ")).isEqualTo("GREEN");
    }

    @ParameterizedTest
    @ValueSource(strings = {"PURPLE", "https://example.org/lion.png", ""})
    void colouredCard_withoutAColour_isRejected(String type) {
        assertThatThrownBy(() -> ScanObjectRules.requireType(CardKind.COLOURED_CARD, type))
                .isInstanceOf(InvalidScanObjectException.class).hasMessageContaining("A coloured card's type is one of");
    }

    @Test
    void colouredCard_withNoType_isRejected() {
        assertThatThrownBy(() -> ScanObjectRules.requireType(CardKind.COLOURED_CARD, null))
                .isInstanceOf(InvalidScanObjectException.class);
    }

    @ParameterizedTest
    @EnumSource(value = CardKind.class, names = {"PRINTED_IMAGE", "THREE_D_PRINTED_OBJECT"})
    void imageAndModel_keepTheirText_trimmed(CardKind kind) {
        assertThat(ScanObjectRules.requireType(kind, " models/owl.glb ")).isEqualTo("models/owl.glb");
    }

    @ParameterizedTest
    @EnumSource(value = CardKind.class, names = {"PRINTED_IMAGE", "THREE_D_PRINTED_OBJECT"})
    void imageAndModel_canNotBeAColour(CardKind kind) {
        assertThatThrownBy(() -> ScanObjectRules.requireType(kind, "red"))
                .isInstanceOf(InvalidScanObjectException.class).hasMessageContaining("only a COLOURED_CARD");
    }

    @ParameterizedTest
    @EnumSource(value = CardKind.class, names = {"PRINTED_IMAGE", "THREE_D_PRINTED_OBJECT"})
    void imageAndModel_needAType(CardKind kind) {
        assertThatThrownBy(() -> ScanObjectRules.requireType(kind, "  "))
                .isInstanceOf(InvalidScanObjectException.class).hasMessageContaining("needs a type");
    }

    @Test
    void imageAndModel_overTheColumnLength_isRejected() {
        assertThatThrownBy(() -> ScanObjectRules.requireType(CardKind.PRINTED_IMAGE, "x".repeat(256)))
                .isInstanceOf(InvalidScanObjectException.class).hasMessageContaining("at most 255");
    }

    @Test
    void actionRole_takesAFixedCard_storedInCapitals() {
        assertThat(ScanObjectRules.requireType(CardKind.ACTION_ROLE, "EXIT")).isEqualTo("EXIT");
        assertThat(ScanObjectRules.requireType(CardKind.ACTION_ROLE, " right ")).isEqualTo("RIGHT");
    }

    @ParameterizedTest
    @ValueSource(strings = {"RED", "MAYBE", ""})
    void actionRole_withoutAFixedCard_isRejected(String type) {
        assertThatThrownBy(() -> ScanObjectRules.requireType(CardKind.ACTION_ROLE, type))
                .isInstanceOf(InvalidScanObjectException.class).hasMessageContaining("An action role's type is one of");
    }

    @ParameterizedTest
    @EnumSource(value = CardKind.class, names = {"PRINTED_IMAGE", "THREE_D_PRINTED_OBJECT"})
    void imageAndModel_canNotBeAActionRole(CardKind kind) {
        assertThatThrownBy(() -> ScanObjectRules.requireType(kind, "exit"))
                .isInstanceOf(InvalidScanObjectException.class).hasMessageContaining("only an ACTION_ROLE");
    }

    @Test
    void colouredCard_canNotBeAActionRole() {
        assertThatThrownBy(() -> ScanObjectRules.requireType(CardKind.COLOURED_CARD, "EXIT"))
                .isInstanceOf(InvalidScanObjectException.class);
    }

    @Test
    void draft_hasNoType() {
        assertThat(ScanObjectRules.requireType(CardKind.DRAFT, null)).isNull();
        assertThat(ScanObjectRules.requireType(CardKind.DRAFT, " ")).isNull();
        assertThatThrownBy(() -> ScanObjectRules.requireType(CardKind.DRAFT, "RED"))
                .isInstanceOf(InvalidScanObjectException.class).hasMessageContaining("A DRAFT has no type");
    }
}
