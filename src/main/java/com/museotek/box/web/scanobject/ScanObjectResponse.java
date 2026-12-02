package com.museotek.box.web.scanobject;

import com.museotek.box.domain.scanobject.ScanObject;

import java.util.UUID;

public record ScanObjectResponse(
        Long id, UUID orgId, String kind, String type, String rfidTag
) {

    public static ScanObjectResponse from(ScanObject scanObject) {
        return new ScanObjectResponse(scanObject.getId(), scanObject.getOrgId(), scanObject.getKind().name(),
                scanObject.getType(), scanObject.getRfidTag());
    }
}
