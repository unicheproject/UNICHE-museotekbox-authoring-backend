package com.museotek.box.web.scanobject;

import com.museotek.box.domain.scanobject.CardColour;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateColouredCardRequest(
        @Size(max = 255) String rfidTag,
        Long scanObjectTypeId,
        @NotNull CardColour type
) {}
