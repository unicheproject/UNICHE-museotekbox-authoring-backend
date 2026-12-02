package com.museotek.box.web.scanobject;

import jakarta.validation.constraints.Size;

/** Body of both create and update. kind and type are checked together by ScanObjectRules (400 INVALID_SCAN_OBJECT). */
public record ScanObjectRequest(
        String kind,
        @Size(max = 255) String type,
        @Size(max = 255) String rfidTag,
        Long scanObjectTypeId
) {}
