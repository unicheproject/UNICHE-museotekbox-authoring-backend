package com.museotek.box.application.cardset;

import com.museotek.box.domain.cardset.CardSet;
import com.museotek.box.domain.cardset.CardSetNotFoundException;
import com.museotek.box.infrastructure.repository.CardSetRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** One set with its items. Any logged-in user. */
@Service
public class GetCardSetQuery {

    private final CardSetRepository cardSetRepository;

    public GetCardSetQuery(CardSetRepository cardSetRepository) {
        this.cardSetRepository = cardSetRepository;
    }

    @Transactional(readOnly = true)
    public CardSet execute(Long setId) {
        return cardSetRepository.findWithItemsById(setId)
                .orElseThrow(() -> new CardSetNotFoundException("No set " + setId));
    }
}
