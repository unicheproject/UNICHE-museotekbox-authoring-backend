package com.museotek.box.application.box;

import com.museotek.box.application.orgaccess.OrgAccessGuard;
import com.museotek.box.domain.box.Box;
import com.museotek.box.domain.box.BoxNotFoundException;
import com.museotek.box.domain.box.DuplicateSerialNumberException;
import com.museotek.box.infrastructure.repository.BoxRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class UpdateBoxUseCase {

    private final OrgAccessGuard orgAccessGuard;
    private final BoxRepository boxRepository;
    private final ApplicationEventPublisher events;

    public UpdateBoxUseCase(OrgAccessGuard orgAccessGuard, BoxRepository boxRepository, ApplicationEventPublisher events) {
        this.orgAccessGuard = orgAccessGuard;
        this.boxRepository = boxRepository;
        this.events = events;
    }

    public Box execute(UUID orgId, Long boxId, String name, String serialNumber) {
        orgAccessGuard.requireManager(orgId);

        Box box = boxRepository.findByIdAndOrgId(boxId, orgId)
                .orElseThrow(() -> new BoxNotFoundException("No box " + boxId + " for org " + orgId));

        boxRepository.findBySerialNumber(serialNumber)
                .filter(other -> !other.getId().equals(boxId))
                .ifPresent(other -> {
                    throw new DuplicateSerialNumberException("A box with serial number " + serialNumber + " already exists");
                });

        boolean renamed = !Objects.equals(box.getName(), name);
        box.setName(name);
        box.setSerialNumber(serialNumber);
        Box saved = boxRepository.save(box);
        if (renamed) {
            // The Box and its display show the Box's name: tell them now, not at their next sync.
            events.publishEvent(new BoxesNeedSyncEvent(List.of(boxId)));
        }
        return saved;
    }
}
