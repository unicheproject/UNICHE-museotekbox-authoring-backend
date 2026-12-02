package com.museotek.box.application.scanobjecttype;

import com.museotek.box.domain.scanobject.ExitCardTypeTakenException;
import com.museotek.box.domain.scanobject.InvalidScanObjectTypeException;
import com.museotek.box.domain.scanobject.ScanObjectType;
import com.museotek.box.infrastructure.repository.ScanObjectTypeRepository;
import org.springframework.stereotype.Component;

/**
 * Rules for the two special card types, checked when a type is created or its flags change.
 * Universal (Right/Wrong, answers A/B/C) works in any experience, so it can't pick one as its start
 * card. Exit ends any visit, so it can't be a start card or appear in a rule, and an org has one.
 * Experiences no longer use card types (they wait for kinds of card), so only the flags themselves are checked.
 */
@Component
public class SpecialCardTypes {

    private final ScanObjectTypeRepository scanObjectTypeRepository;

    public SpecialCardTypes(ScanObjectTypeRepository scanObjectTypeRepository) {
        this.scanObjectTypeRepository = scanObjectTypeRepository;
    }

    // wasUniversal / wasExit: the flags before this change (false on create).
    public void check(ScanObjectType type, boolean wasUniversal, boolean wasExit) {
        if (type.isUniversal() && type.isExit()) {
            throw new InvalidScanObjectTypeException("A card type can't be both universal and the Exit card");
        }
        if (type.isExit() && !wasExit) {
            if (scanObjectTypeRepository.existsByOrgIdAndExitTrue(type.getOrgId())) {
                throw new ExitCardTypeTakenException("This organisation already has an Exit card type");
            }
        }
    }
}
