package com.museotek.box.application.scanobject;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.scanobject.ScanObject;
import com.museotek.box.domain.scanobject.ScanObjectNotFoundException;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Replaces all of a scan object's fields. The kind may change too (a draft becomes a printed image), keeping the
 * object's id, so it stays in its collections.
 */
@Service
public class UpdateScanObjectUseCase {

    private final OrgAccessGuard orgAccessGuard;
    private final ScanObjectSupport scanObjectSupport;
    private final ScanObjectRepository scanObjectRepository;
    private final ApplicationEventPublisher events;

    public UpdateScanObjectUseCase(OrgAccessGuard orgAccessGuard, ScanObjectSupport scanObjectSupport,
                                   ScanObjectRepository scanObjectRepository, ApplicationEventPublisher events) {
        this.orgAccessGuard = orgAccessGuard;
        this.scanObjectSupport = scanObjectSupport;
        this.scanObjectRepository = scanObjectRepository;
        this.events = events;
    }

    public ScanObject execute(UUID orgId, Long scanObjectId, String kind, String type, String rfidTag, Long scanObjectTypeId) {
        orgAccessGuard.requireAccess(orgId);
        ScanObject scanObject = scanObjectRepository.findByIdAndOrgId(scanObjectId, orgId)
                .orElseThrow(() -> new ScanObjectNotFoundException("No scan object " + scanObjectId + " for org " + orgId));
        CardKind validKind = ScanObjectRules.requireKind(kind);
        String validType = ScanObjectRules.requireType(validKind, type);
        scanObjectSupport.ensureRfidTagAvailable(rfidTag, scanObjectId);

        scanObject.setKind(validKind);
        scanObject.setType(validType);
        scanObject.setRfidTag(rfidTag);
        scanObject.setScanObjectType(scanObjectSupport.resolveType(orgId, scanObjectTypeId));
        ScanObject saved = scanObjectRepository.save(scanObject);
        events.publishEvent(new CardsChangedEvent(orgId));
        return saved;
    }
}
