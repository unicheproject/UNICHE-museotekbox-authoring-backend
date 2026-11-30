package com.museotek.box.web.cardset;

import com.museotek.box.application.carddesign.CardDesignInput;
import com.museotek.box.application.cardset.CreateCardSetUseCase;
import com.museotek.box.application.cardset.DeleteCardSetUseCase;
import com.museotek.box.application.cardset.GetCardSetQuery;
import com.museotek.box.application.cardset.ListCardSetsQuery;
import com.museotek.box.application.cardset.UpdateCardSetUseCase;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The platform's set catalogue: ready-made bundles of card designs with quantities, the same for every organisation.
 * Anyone logged in can read it; only platform admins change it. Ordering a set comes later.
 */
@RestController
@RequestMapping("/api/v1/sets")
public class CardSetController {

    // Checked in CardSetRules (400 INVALID_SET), so the message says which item is wrong.
    public record SetRequest(String name, String description, List<CardDesignInput> items) {
    }

    private static final String BODY = "{\"name\", \"description\", \"items\": [{\"kind\", \"name\", \"quantity\", "
            + "\"colour\" | \"imageUrl\" | \"modelRef\"}]}. kind: COLOURED_CARD (with colour: RED, GREEN, YELLOW, WHITE), "
            + "PRINTED_IMAGE (with imageUrl) or THREE_D_PRINTED_OBJECT (with modelRef); quantity 1 to 10000; 1 to 100 "
            + "items, kept in the order sent. 400 INVALID_SET says what's wrong. 409 SET_NAME_TAKEN if another set has "
            + "this name (ignoring case). 403 FORBIDDEN unless platform admin.";

    private final ListCardSetsQuery listCardSetsQuery;
    private final GetCardSetQuery getCardSetQuery;
    private final CreateCardSetUseCase createCardSetUseCase;
    private final UpdateCardSetUseCase updateCardSetUseCase;
    private final DeleteCardSetUseCase deleteCardSetUseCase;

    public CardSetController(
            ListCardSetsQuery listCardSetsQuery,
            GetCardSetQuery getCardSetQuery,
            CreateCardSetUseCase createCardSetUseCase,
            UpdateCardSetUseCase updateCardSetUseCase,
            DeleteCardSetUseCase deleteCardSetUseCase
    ) {
        this.listCardSetsQuery = listCardSetsQuery;
        this.getCardSetQuery = getCardSetQuery;
        this.createCardSetUseCase = createCardSetUseCase;
        this.updateCardSetUseCase = updateCardSetUseCase;
        this.deleteCardSetUseCase = deleteCardSetUseCase;
    }

    @Operation(summary = "List the set catalogue", description = "All sets by name, with their items. Anyone logged in.")
    @GetMapping
    public List<CardSetResponse> list() {
        return listCardSetsQuery.execute().stream().map(CardSetResponse::from).toList();
    }

    @Operation(summary = "Get one set with its items", description = "Anyone logged in. 404 SET_NOT_FOUND.")
    @GetMapping("/{setId}")
    public CardSetResponse get(@PathVariable Long setId) {
        return CardSetResponse.from(getCardSetQuery.execute(setId));
    }

    @Operation(summary = "Add a set to the catalogue", description = "Platform admins only. " + BODY)
    @PostMapping
    public ResponseEntity<CardSetResponse> create(@RequestBody SetRequest request) {
        var set = createCardSetUseCase.execute(request.name(), request.description(), request.items());
        return ResponseEntity.status(HttpStatus.CREATED).body(CardSetResponse.from(set));
    }

    @Operation(summary = "Replace a set", description = "Platform admins only. The whole set is replaced, items included. "
            + "A description left out or empty clears it. " + BODY)
    @PutMapping("/{setId}")
    public CardSetResponse update(@PathVariable Long setId, @RequestBody SetRequest request) {
        return CardSetResponse.from(updateCardSetUseCase.execute(setId, request.name(), request.description(), request.items()));
    }

    @Operation(summary = "Remove a set from the catalogue", description = "Platform admins only. 404 SET_NOT_FOUND.")
    @DeleteMapping("/{setId}")
    public ResponseEntity<Void> delete(@PathVariable Long setId) {
        deleteCardSetUseCase.execute(setId);
        return ResponseEntity.noContent().build();
    }
}
