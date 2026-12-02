package com.museotek.box.application.scanobject;

import com.museotek.box.domain.scanobject.DuplicateRfidTagException;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
import org.springframework.stereotype.Component;


/**
 * Shared by the scan object create and update use cases: an RFID tag belongs to one card only.
 */
@Component
public class ScanObjectSupport {

    private final ScanObjectRepository scanObjectRepository;

    public ScanObjectSupport(ScanObjectRepository scanObjectRepository) {
        this.scanObjectRepository = scanObjectRepository;
    }

    // rfidTag is nullable (a Draft may have none); excludeId is null on create so nothing is ever excluded.
    public void ensureRfidTagAvailable(String rfidTag, Long excludeId) {
        if (rfidTag == null) {
            return;
        }
        scanObjectRepository.findByRfidTag(rfidTag)
                .filter(other -> !other.getId().equals(excludeId))
                .ifPresent(other -> {
                    throw new DuplicateRfidTagException("A scan object with RFID tag " + rfidTag + " already exists");
                });
    }

}
