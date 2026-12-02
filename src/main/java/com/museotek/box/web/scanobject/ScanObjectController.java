package com.museotek.box.web.scanobject;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.museotek.box.application.scanobject.CreateScanObjectUseCase;
import com.museotek.box.application.scanobject.DeleteScanObjectUseCase;
import com.museotek.box.application.scanobject.GetScanObjectQuery;
import com.museotek.box.application.scanobject.ListScanObjectsForOrgQuery;
import com.museotek.box.application.scanobject.ScanObjectRules;
import com.museotek.box.application.scanobject.UpdateScanObjectUseCase;
import com.museotek.box.domain.scanobject.ScanObject;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/organisations/{orgId}/scan-objects")
public class ScanObjectController {

    private final ListScanObjectsForOrgQuery listScanObjectsForOrgQuery;
    private final GetScanObjectQuery getScanObjectQuery;
    private final DeleteScanObjectUseCase deleteScanObjectUseCase;
    private final CreateScanObjectUseCase createScanObjectUseCase;
    private final UpdateScanObjectUseCase updateScanObjectUseCase;

    public ScanObjectController(
            ListScanObjectsForOrgQuery listScanObjectsForOrgQuery,
            GetScanObjectQuery getScanObjectQuery,
            DeleteScanObjectUseCase deleteScanObjectUseCase,
            CreateScanObjectUseCase createScanObjectUseCase,
            UpdateScanObjectUseCase updateScanObjectUseCase
    ) {
        this.listScanObjectsForOrgQuery = listScanObjectsForOrgQuery;
        this.getScanObjectQuery = getScanObjectQuery;
        this.deleteScanObjectUseCase = deleteScanObjectUseCase;
        this.createScanObjectUseCase = createScanObjectUseCase;
        this.updateScanObjectUseCase = updateScanObjectUseCase;
    }

    @Operation(summary = "List the organisation's cards",
            description = "Optional collectionId: only the cards in that collection. "
                    + "404 COLLECTION_NOT_FOUND if the organisation has no such collection.")
    @GetMapping
    public List<ScanObjectResponse> listScanObjects(
            @PathVariable UUID orgId, @RequestParam(required = false) Long collectionId
    ) {
        List<ScanObject> scanObjects = listScanObjectsForOrgQuery.execute(orgId, collectionId);
        return scanObjects.stream()
                .map(ScanObjectResponse::from)
                .toList();
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record TypeRule(boolean required, List<String> values, String description) {
    }

    public record KindResponse(String kind, TypeRule type) {
    }

    // The same for every organisation; orgId is only there because of the controller's path.
    @Operation(summary = "List the scan object kinds",
            description = "Each kind with its type rule: required, values (the closed list of allowed types, for "
                    + "COLOURED_CARD and ACTION_ROLE) and a description. Built from the same rules that check a scan object.")
    @GetMapping("/kinds")
    public List<KindResponse> listKinds(@PathVariable UUID orgId) {
        return ScanObjectRules.kinds().stream()
                .map(rule -> new KindResponse(rule.kind().name(),
                        new TypeRule(rule.typeRequired(), rule.values(), rule.description())))
                .toList();
    }

    @GetMapping("/{scanObjectId}")
    public ScanObjectResponse getScanObject(@PathVariable UUID orgId, @PathVariable Long scanObjectId) {
        ScanObject scanObject = getScanObjectQuery.execute(orgId, scanObjectId);
        return ScanObjectResponse.from(scanObject);
    }

    @DeleteMapping("/{scanObjectId}")
    public ResponseEntity<Void> deleteScanObject(@PathVariable UUID orgId, @PathVariable Long scanObjectId) {
        deleteScanObjectUseCase.execute(orgId, scanObjectId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Add a scan object",
            description = "kind: COLOURED_CARD, PRINTED_IMAGE, THREE_D_PRINTED_OBJECT, ACTION_ROLE or DRAFT. type must fit the kind: "
                    + "a colour (RED, GREEN, YELLOW, WHITE) for a coloured card, an action role (EXIT, RIGHT, WRONG, A, B, C) for "
                    + "ACTION_ROLE, the image URL or model reference otherwise (never a colour or action role), empty for a draft. "
                    + "400 INVALID_SCAN_OBJECT if not. GET /kinds lists the same rules.")
    @PostMapping
    public ResponseEntity<ScanObjectResponse> createScanObject(@PathVariable UUID orgId, @Valid @RequestBody ScanObjectRequest request) {
        ScanObject created = createScanObjectUseCase.execute(orgId, request.kind(), request.type(), request.rfidTag(), request.scanObjectTypeId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ScanObjectResponse.from(created));
    }

    @Operation(summary = "Replace a scan object",
            description = "Every field is replaced; the kind may change. Same kind/type rules as adding one.")
    @PutMapping("/{scanObjectId}")
    public ScanObjectResponse updateScanObject(@PathVariable UUID orgId, @PathVariable Long scanObjectId,
                                               @Valid @RequestBody ScanObjectRequest request) {
        ScanObject updated = updateScanObjectUseCase.execute(orgId, scanObjectId, request.kind(), request.type(), request.rfidTag(),
                request.scanObjectTypeId());
        return ScanObjectResponse.from(updated);
    }
}
