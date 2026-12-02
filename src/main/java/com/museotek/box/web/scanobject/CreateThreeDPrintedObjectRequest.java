package com.museotek.box.web.scanobject;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateThreeDPrintedObjectRequest(
        @Size(max = 255) String rfidTag,
        Long scanObjectTypeId,
        @NotBlank @Size(max = 255) String type
) {}
