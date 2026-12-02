package com.museotek.box.application.scanobject;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.scanobject.ScanObject;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Adds a scan object of any kind; its type must fit the kind ({@link ScanObjectRules}). */
@Service
public class CreateScanObjectUseCase {

    private final OrgAccessGuard orgAccessGuard;
    private final ScanObjectSupport scanObjectSupport;
    private final ScanObjectRepository scanObjectRepository;
    private final ApplicationEventPublisher events;

    public CreateScanObjectUseCase(OrgAccessGuard orgAccessGuard, ScanObjectSupport scanObjectSupport,
                                   ScanObjectRepository scanObjectRepository, ApplicationEventPublisher events) {
        this.orgAccessGuard = orgAccessGuard;
        this.scanObjectSupport = scanObjectSupport;
        this.scanObjectRepository = scanObjectRepository;
        this.events = events;
    }

    public ScanObject execute(UUID orgId, String kind, String type, String rfidTag, Long scanObjectTypeId) {
        orgAccessGuard.requireAccess(orgId);
        CardKind validKind = ScanObjectRules.requireKind(kind);
        String validType = ScanObjectRules.requireType(validKind, type);
        scanObjectSupport.ensureRfidTagAvailable(rfidTag, null);

        ScanObject scanObject = new ScanObject();
        scanObject.setOrgId(orgId);
        scanObject.setKind(validKind);
        scanObject.setType(validType);
        scanObject.setRfidTag(rfidTag);
        scanObject.setScanObjectType(scanObjectSupport.resolveType(orgId, scanObjectTypeId));
        ScanObject saved = scanObjectRepository.save(scanObject);
        events.publishEvent(new CardsChangedEvent(orgId));
        return saved;
    }
}
