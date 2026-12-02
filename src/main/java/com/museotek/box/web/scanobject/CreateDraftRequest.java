package com.museotek.box.web.scanobject;

import jakarta.validation.constraints.Size;

public record CreateDraftRequest(
        @Size(max = 255) String rfidTag,
        Long scanObjectTypeId
) {}
