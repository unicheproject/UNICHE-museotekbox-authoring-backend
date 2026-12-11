package com.museotek.box.application.cardset;

import com.museotek.box.application.authorization.PlatformAdminGuard;
import com.museotek.box.domain.cardset.CardSet;
import com.museotek.box.domain.cardset.CardSetNotFoundException;
import com.museotek.box.infrastructure.repository.CardSetRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Removes a set from the catalogue, with its items. Platform admins only. Orders placed from the set keep their own
 * copy of its lines and its name; the database only clears their link to it ({@code card_orders.set_id}).
 */
@Service
public class DeleteCardSetUseCase {

    private final PlatformAdminGuard platformAdminGuard;
    private final CardSetRepository cardSetRepository;

    public DeleteCardSetUseCase(PlatformAdminGuard platformAdminGuard, CardSetRepository cardSetRepository) {
        this.platformAdminGuard = platformAdminGuard;
        this.cardSetRepository = cardSetRepository;
    }

    @Transactional
    public void execute(Long setId) {
        platformAdminGuard.requirePlatformAdmin();
        CardSet set = cardSetRepository.findWithItemsById(setId)
                .orElseThrow(() -> new CardSetNotFoundException("No set " + setId));
        cardSetRepository.delete(set);
    }
}
