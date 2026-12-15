package com.museotek.box.web.box;

import com.museotek.box.application.box.BoxView;
import com.museotek.box.domain.box.Box;

import java.time.Instant;
import java.util.UUID;

// status, currentProjectId, currentSceneKey and lastSeenAt are what the player project last reported; currentProject
// is the same experience with its name. hasKey and keyCreatedAt say whether the Box can log in; the key itself is
// never returned here. hasDisplay: a display is paired; displayConnected: one is connected right now.
public record BoxResponse(Long id, UUID orgId, String name, String serialNumber, String status, UUID currentProjectId,
                          String currentSceneKey, Instant lastSeenAt, boolean hasKey, Instant keyCreatedAt,
                          boolean hasDisplay, boolean displayConnected, CurrentProject currentProject) {

    public record CurrentProject(UUID id, String name) {
    }

    public static BoxResponse from(BoxView view) {
        Box box = view.box();
        CurrentProject currentProject = null;
        if (view.currentProject() != null) {
            currentProject = new CurrentProject(view.currentProject().id(), view.currentProject().name());
        }
        UUID currentProjectId = currentProject != null ? currentProject.id() : null;
        return new BoxResponse(box.getId(), box.getOrgId(), box.getName(), box.getSerialNumber(),
                box.getStatus().name(), currentProjectId, box.getCurrentSceneKey(), box.getLastSeenAt(),
                box.getKeyHash() != null, box.getKeyCreatedAt(), view.hasDisplay(), view.displayConnected(),
                currentProject);
    }
}
