package com.museotek.box.web.order;

import com.museotek.box.application.order.OrderSetUseCase;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** An organisation orders a whole set by its id. The order then shows up with the others: {@link OrgOrderController}. */
@RestController
@RequestMapping("/api/v1/organisations/{orgId}/sets")
public class SetOrderController {

    private final OrderSetUseCase orderSetUseCase;

    public SetOrderController(OrderSetUseCase orderSetUseCase) {
        this.orderSetUseCase = orderSetUseCase;
    }

    @Operation(summary = "Order a set",
            description = "Managers only. No body. Places a PENDING order with the set's items (a copy: editing the set "
                    + "later doesn't change the order); the answer has setId and setName. Fulfilling it names the new "
                    + "collection after the set. 404 SET_NOT_FOUND; 400 INVALID_ORDER if the set has more than 1000 cards.")
    @PostMapping("/{setId}/order")
    public ResponseEntity<CardOrderResponse> order(@PathVariable UUID orgId, @PathVariable Long setId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(CardOrderResponse.from(orderSetUseCase.execute(orgId, setId)));
    }
}
