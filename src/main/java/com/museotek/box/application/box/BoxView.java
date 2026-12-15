package com.museotek.box.application.box;

import com.museotek.box.domain.box.Box;

import java.util.UUID;

/**
 * A Box as the CMS shows it.
 * <ul>
 *   <li>{@code hasDisplay}: a display is paired with it (a display session that is not revoked or expired), whether or
 *       not that screen is on right now.</li>
 *   <li>{@code displayConnected}: a display is connected to it right now.</li>
 *   <li>{@code currentProject}: what the Box last said it plays, with the experience's current name; null when
 *       idle.</li>
 * </ul>
 */
public record BoxView(Box box, boolean hasDisplay, boolean displayConnected, CurrentProject currentProject) {

    public record CurrentProject(UUID id, String name) {
    }
}
