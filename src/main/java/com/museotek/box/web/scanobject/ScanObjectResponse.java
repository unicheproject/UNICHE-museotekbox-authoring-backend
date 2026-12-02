package com.museotek.box.web.scanobject;

import com.museotek.box.domain.scanobject.ColouredCard;
import com.museotek.box.domain.scanobject.Draft;
import com.museotek.box.domain.scanobject.PrintedImage;
import com.museotek.box.domain.scanobject.ScanObject;
import com.museotek.box.domain.scanobject.ThreeDPrintedObject;

import java.util.UUID;

public record ScanObjectResponse(
        Long id, UUID orgId, String kind, String type, String rfidTag, Long scanObjectTypeId
) {

    public static ScanObjectResponse from(ScanObject scanObject) {
        Long scanObjectTypeId = scanObject.getScanObjectType() != null ? scanObject.getScanObjectType().getId() : null;
        return new ScanObjectResponse(scanObject.getId(), scanObject.getOrgId(), kind(scanObject), scanObject.getType(),
                scanObject.getRfidTag(), scanObjectTypeId);
    }

    private static String kind(ScanObject scanObject) {
        if (scanObject instanceof ColouredCard) {
            return "COLOURED_CARD";
        }
        if (scanObject instanceof PrintedImage) {
            return "PRINTED_IMAGE";
        }
        if (scanObject instanceof ThreeDPrintedObject) {
            return "THREE_D_PRINTED_OBJECT";
        }
        if (scanObject instanceof Draft) {
            return "DRAFT";
        }
        throw new IllegalStateException("Unknown ScanObject subtype: " + scanObject.getClass());
    }
}
