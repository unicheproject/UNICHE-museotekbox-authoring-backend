package com.museotek.box.application.box;

import com.museotek.box.application.authorization.PlatformAdminGuard;
import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.box.Box;
import com.museotek.box.domain.box.DuplicateSerialNumberException;
import com.museotek.box.infrastructure.repository.BoxRepository;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Only a platform admin registers a Box for an organisation (the org orders the device; Mobics registers it, before or
 * after the order). Org access is checked first so the org must exist, the same order as
 * {@link OrgAccessGuard#requireManager(UUID)}.
 */
@Service
public class CreateBoxUseCase {

    private final OrgAccessGuard orgAccessGuard;
    private final PlatformAdminGuard platformAdminGuard;
    private final BoxRepository boxRepository;

    public CreateBoxUseCase(
            OrgAccessGuard orgAccessGuard, PlatformAdminGuard platformAdminGuard, BoxRepository boxRepository) {
        this.orgAccessGuard = orgAccessGuard;
        this.platformAdminGuard = platformAdminGuard;
        this.boxRepository = boxRepository;
    }

    public Box execute(UUID orgId, String name, String serialNumber) {
        orgAccessGuard.requireAccess(orgId);
        platformAdminGuard.requirePlatformAdmin();

        if (boxRepository.findBySerialNumber(serialNumber).isPresent()) {
            throw new DuplicateSerialNumberException("A box with serial number " + serialNumber + " already exists");
        }

        Box box = new Box();
        box.setOrgId(orgId);
        box.setName(name);
        box.setSerialNumber(serialNumber);
        return boxRepository.save(box);
    }
}
