package com.museotek.box.web.collection;

import com.museotek.box.application.collection.CreateCollectionUseCase;
import com.museotek.box.application.collection.DeleteCollectionUseCase;
import com.museotek.box.application.collection.GetCollectionQuery;
import com.museotek.box.application.collection.ListCollectionsQuery;
import com.museotek.box.application.collection.RenameCollectionUseCase;
import com.museotek.box.application.collection.SetCollectionCardsUseCase;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * An organisation's collections: named groups of its cards, for finding cards while building experiences. Any member
 * of the organisation can manage them. Experiences, publishing and Boxes never read them.
 */
@RestController
@RequestMapping("/api/v1/organisations/{orgId}/collections")
public class CollectionController {

    // Name and card ids are checked in CollectionRules (400 INVALID_COLLECTION), so the message says what's wrong.
    public record CreateRequest(String name, List<Long> scanObjectIds) {
    }

    public record RenameRequest(String name) {
    }

    public record CardsRequest(List<Long> scanObjectIds) {
    }

    private final ListCollectionsQuery listCollectionsQuery;
    private final GetCollectionQuery getCollectionQuery;
    private final CreateCollectionUseCase createCollectionUseCase;
    private final RenameCollectionUseCase renameCollectionUseCase;
    private final SetCollectionCardsUseCase setCollectionCardsUseCase;
    private final DeleteCollectionUseCase deleteCollectionUseCase;

    public CollectionController(
            ListCollectionsQuery listCollectionsQuery,
            GetCollectionQuery getCollectionQuery,
            CreateCollectionUseCase createCollectionUseCase,
            RenameCollectionUseCase renameCollectionUseCase,
            SetCollectionCardsUseCase setCollectionCardsUseCase,
            DeleteCollectionUseCase deleteCollectionUseCase
    ) {
        this.listCollectionsQuery = listCollectionsQuery;
        this.getCollectionQuery = getCollectionQuery;
        this.createCollectionUseCase = createCollectionUseCase;
        this.renameCollectionUseCase = renameCollectionUseCase;
        this.setCollectionCardsUseCase = setCollectionCardsUseCase;
        this.deleteCollectionUseCase = deleteCollectionUseCase;
    }

    @Operation(summary = "List the organisation's collections", description = "By name, each with its card ids.")
    @GetMapping
    public List<CollectionResponse> list(@PathVariable UUID orgId) {
        return listCollectionsQuery.execute(orgId).stream().map(CollectionResponse::from).toList();
    }

    @Operation(summary = "Get one collection with its card ids")
    @GetMapping("/{collectionId}")
    public CollectionResponse get(@PathVariable UUID orgId, @PathVariable Long collectionId) {
        return CollectionResponse.from(getCollectionQuery.execute(orgId, collectionId));
    }

    @Operation(summary = "Create a collection",
            description = "{\"name\", \"scanObjectIds\"}: scanObjectIds is optional. 400 INVALID_COLLECTION for a blank "
                    + "or too long name, or a card that isn't this organisation's. 409 COLLECTION_NAME_TAKEN if the "
                    + "organisation already has a collection with this name (ignoring case).")
    @PostMapping
    public ResponseEntity<CollectionResponse> create(@PathVariable UUID orgId, @RequestBody CreateRequest request) {
        var collection = createCollectionUseCase.execute(orgId, request.name(), request.scanObjectIds());
        return ResponseEntity.status(HttpStatus.CREATED).body(CollectionResponse.from(collection));
    }

    @Operation(summary = "Rename a collection", description = "{\"name\"}. Same name checks as create.")
    @PatchMapping("/{collectionId}")
    public CollectionResponse rename(
            @PathVariable UUID orgId, @PathVariable Long collectionId, @RequestBody RenameRequest request
    ) {
        return CollectionResponse.from(renameCollectionUseCase.execute(orgId, collectionId, request.name()));
    }

    @Operation(summary = "Replace a collection's cards",
            description = "{\"scanObjectIds\": [...]}: the full list; cards left out are taken out, [] empties it. "
                    + "400 INVALID_COLLECTION for a card that isn't this organisation's.")
    @PutMapping("/{collectionId}/scan-objects")
    public CollectionResponse setCards(
            @PathVariable UUID orgId, @PathVariable Long collectionId, @RequestBody CardsRequest request
    ) {
        return CollectionResponse.from(setCollectionCardsUseCase.execute(orgId, collectionId, request.scanObjectIds()));
    }

    @Operation(summary = "Delete a collection", description = "Its cards stay.")
    @DeleteMapping("/{collectionId}")
    public ResponseEntity<Void> delete(@PathVariable UUID orgId, @PathVariable Long collectionId) {
        deleteCollectionUseCase.execute(orgId, collectionId);
        return ResponseEntity.noContent().build();
    }
}
