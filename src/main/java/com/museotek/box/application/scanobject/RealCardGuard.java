package com.museotek.box.application.scanobject;

import com.museotek.box.application.authorization.PlatformAdminGuard;
import com.museotek.box.domain.carddesign.CardKind;
import org.springframework.stereotype.Component;

/**
 * Managers and curators work with drafts only. A real card (any kind but DRAFT) arrives through an order, and creating,
 * changing or deleting one is for platform admins: it changes what the organisation's Boxes recognise at once.
 * Turning a draft into a real card counts as creating one.
 */
@Component
public class RealCardGuard {

    private final PlatformAdminGuard platformAdminGuard;

    public RealCardGuard(PlatformAdminGuard platformAdminGuard) {
        this.platformAdminGuard = platformAdminGuard;
    }

    /** Passes when every kind involved (before and after a change) is DRAFT, or the caller is a platform admin. */
    public void requireAllowed(CardKind... kinds) {
        for (CardKind kind : kinds) {
            if (kind != CardKind.DRAFT) {
                platformAdminGuard.requirePlatformAdmin("Only a platform admin can create, change or delete a card that "
                        + "isn't a draft; real cards arrive through orders");
                return;
            }
        }
    }
}
