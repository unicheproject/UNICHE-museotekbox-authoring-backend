package com.museotek.box.web.scanobject;

import com.museotek.box.domain.scanobject.ScanObject;

import java.util.UUID;

public record ScanObjectResponse(
        Long id, UUID orgId, String kind, String type, String rfidTag, Long scanObjectTypeId
) {

    public static ScanObjectResponse from(ScanObject scanObject) {
        Long scanObjectTypeId = scanObject.getScanObjectType() != null ? scanObject.getScanObjectType().getId() : null;
        return new ScanObjectResponse(scanObject.getId(), scanObject.getOrgId(), scanObject.getKind().name(),
                scanObject.getType(), scanObject.getRfidTag(), scanObjectTypeId);
    }
}
