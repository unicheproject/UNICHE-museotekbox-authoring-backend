package com.museotek.box.application.cardset;

import com.museotek.box.application.authorization.PlatformAdminGuard;
import com.museotek.box.application.carddesign.CardDesignInput;
import com.museotek.box.domain.cardset.CardSet;
import com.museotek.box.domain.cardset.CardSetNameTakenException;
import com.museotek.box.infrastructure.repository.CardSetRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/** Adds a set to the catalogue. Platform admins only. */
@Service
public class CreateCardSetUseCase {

    private final PlatformAdminGuard platformAdminGuard;
    private final CardSetRepository cardSetRepository;
    private final Clock clock;

    public CreateCardSetUseCase(PlatformAdminGuard platformAdminGuard, CardSetRepository cardSetRepository, Clock clock) {
        this.platformAdminGuard = platformAdminGuard;
        this.cardSetRepository = cardSetRepository;
        this.clock = clock;
    }

    @Transactional
    public CardSet execute(String name, String description, List<CardDesignInput> items) {
        platformAdminGuard.requirePlatformAdmin();

        String checkedName = CardSetRules.requireName(name);
        CardSet set = new CardSet();
        set.setName(checkedName);
        set.setDescription(CardSetRules.description(description));
        set.replaceItems(CardSetRules.requireItems(items));
        if (cardSetRepository.existsByNameIgnoreCase(checkedName)) {
            throw new CardSetNameTakenException("A set named " + checkedName + " already exists");
        }

        Instant now = Instant.now(clock);
        set.setCreatedAt(now);
        set.setUpdatedAt(now);
        return cardSetRepository.save(set);
    }
}
