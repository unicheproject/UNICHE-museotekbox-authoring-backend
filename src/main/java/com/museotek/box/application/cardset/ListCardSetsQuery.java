package com.museotek.box.application.cardset;

import com.museotek.box.domain.cardset.CardSet;
import com.museotek.box.infrastructure.repository.CardSetRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/** All sets by name, with their items. Any logged-in user: the catalogue is the same for every organisation. */
@Service
public class ListCardSetsQuery {

    private final CardSetRepository cardSetRepository;

    public ListCardSetsQuery(CardSetRepository cardSetRepository) {
        this.cardSetRepository = cardSetRepository;
    }

    public List<CardSet> execute() {
        return cardSetRepository.findAllByOrderByNameAsc();
    }
}
