package com.museotek.box.application.cardset;

import com.museotek.box.application.authorization.PlatformAdminGuard;
import com.museotek.box.application.carddesign.CardDesignInput;
import com.museotek.box.domain.cardset.CardSet;
import com.museotek.box.domain.cardset.CardSetItem;
import com.museotek.box.domain.cardset.CardSetNameTakenException;
import com.museotek.box.domain.cardset.CardSetNotFoundException;
import com.museotek.box.infrastructure.repository.CardSetRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Replaces a set as a whole: name, description and items, as the admin's edit form saves it. Platform admins only.
 * Everything is checked before anything changes.
 */
@Service
public class UpdateCardSetUseCase {

    private final PlatformAdminGuard platformAdminGuard;
    private final CardSetRepository cardSetRepository;
    private final Clock clock;

    public UpdateCardSetUseCase(PlatformAdminGuard platformAdminGuard, CardSetRepository cardSetRepository, Clock clock) {
        this.platformAdminGuard = platformAdminGuard;
        this.cardSetRepository = cardSetRepository;
        this.clock = clock;
    }

    @Transactional
    public CardSet execute(Long setId, String name, String description, List<CardDesignInput> items) {
        platformAdminGuard.requirePlatformAdmin();

        CardSet set = cardSetRepository.findWithItemsById(setId)
                .orElseThrow(() -> new CardSetNotFoundException("No set " + setId));
        String checkedName = CardSetRules.requireName(name);
        String checkedDescription = CardSetRules.description(description);
        List<CardSetItem> checkedItems = CardSetRules.requireItems(items);
        // Another set with this name; changing only the case of its own name is fine.
        if (cardSetRepository.existsByNameIgnoreCaseAndIdNot(checkedName, setId)) {
            throw new CardSetNameTakenException("A set named " + checkedName + " already exists");
        }

        set.setName(checkedName);
        set.setDescription(checkedDescription);
        set.replaceItems(checkedItems);
        set.setUpdatedAt(Instant.now(clock));
        return cardSetRepository.save(set);
    }
}
