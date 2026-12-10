package com.museotek.box.application.scanobject;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.scanobject.ScanObject;
import com.museotek.box.infrastructure.repository.ScanObjectRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Adds a scan object; its type must fit the kind ({@link ScanObjectRules}). Managers and curators may add drafts only
 * ({@link RealCardGuard}).
 */
@Service
public class CreateScanObjectUseCase {

    private final OrgAccessGuard orgAccessGuard;
    private final RealCardGuard realCardGuard;
    private final ScanObjectSupport scanObjectSupport;
    private final ScanObjectRepository scanObjectRepository;
    private final ApplicationEventPublisher events;

    public CreateScanObjectUseCase(OrgAccessGuard orgAccessGuard, RealCardGuard realCardGuard, ScanObjectSupport scanObjectSupport,
                                   ScanObjectRepository scanObjectRepository, ApplicationEventPublisher events) {
        this.orgAccessGuard = orgAccessGuard;
        this.realCardGuard = realCardGuard;
        this.scanObjectSupport = scanObjectSupport;
        this.scanObjectRepository = scanObjectRepository;
        this.events = events;
    }

    public ScanObject execute(UUID orgId, String kind, String type, String rfidTag) {
        orgAccessGuard.requireAccess(orgId);
        CardKind validKind = ScanObjectRules.requireKind(kind);
        realCardGuard.requireAllowed(validKind);
        String validType = ScanObjectRules.requireType(validKind, type);
        String validRfidTag = ScanObjectRules.normaliseRfidTag(rfidTag);
        scanObjectSupport.ensureRfidTagAvailable(validRfidTag, null);

        ScanObject scanObject = new ScanObject();
        scanObject.setOrgId(orgId);
        scanObject.setKind(validKind);
        scanObject.setType(validType);
        scanObject.setRfidTag(validRfidTag);
        ScanObject saved = scanObjectRepository.save(scanObject);
        events.publishEvent(new CardsChangedEvent(orgId));
        return saved;
    }
}
