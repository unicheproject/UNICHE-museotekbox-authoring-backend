package com.museotek.box.web.carddesign;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.museotek.box.domain.carddesign.CardDesign;

/** One line of a set or an order. Only the detail of the line's own kind is sent; the other two are left out. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CardLineResponse(String kind, String name, int quantity, String colour, String imageUrl, String modelRef,
                               String actionRole) {

    public static CardLineResponse from(CardDesign design, int quantity) {
        return new CardLineResponse(design.getKind().name(), design.getName(), quantity,
                design.getColour() == null ? null : design.getColour().name(), design.getImageUrl(), design.getModelRef(),
                design.getActionRole() == null ? null : design.getActionRole().name());
    }
}
