package com.museotek.box.web.order;

import com.museotek.box.application.order.FulfilOrderUseCase;
import com.museotek.box.application.order.GetOrderQuery;
import com.museotek.box.application.order.ListAllOrdersQuery;
import com.museotek.box.domain.order.CardOrderStatus;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Every organisation's card orders, for the platform admins who fulfil them. */
@RestController
@RequestMapping("/api/v1/orders")
public class AdminOrderController {

    // One entry per order line, in the order's line order; each holds one RFID tag per card of that line.
    public record FulfilRequest(List<FulfilLine> items) {
    }

    public record FulfilLine(List<String> rfidTags) {
    }

    private final ListAllOrdersQuery listAllOrdersQuery;
    private final GetOrderQuery getOrderQuery;
    private final FulfilOrderUseCase fulfilOrderUseCase;

    public AdminOrderController(ListAllOrdersQuery listAllOrdersQuery, GetOrderQuery getOrderQuery,
                                FulfilOrderUseCase fulfilOrderUseCase) {
        this.listAllOrdersQuery = listAllOrdersQuery;
        this.getOrderQuery = getOrderQuery;
        this.fulfilOrderUseCase = fulfilOrderUseCase;
    }

    @Operation(summary = "List every organisation's orders",
            description = "Platform admins only. Newest first. Optional status: PENDING, FULFILLED, CANCELLED.")
    @GetMapping
    public List<CardOrderResponse> list(@RequestParam(required = false) CardOrderStatus status) {
        return listAllOrdersQuery.execute(status).stream().map(CardOrderResponse::from).toList();
    }

    @Operation(summary = "Get any order", description = "Platform admins only. 404 ORDER_NOT_FOUND.")
    @GetMapping("/{orderId}")
    public CardOrderResponse get(@PathVariable Long orderId) {
        return CardOrderResponse.from(getOrderQuery.execute(orderId));
    }

    @Operation(summary = "Mark an order as sent",
            description = "Platform admins only. Creates the organisation's cards, one per ordered card, with the "
                    + "ordered kind and type and its RFID tag, and a collection holding them (collectionId in the answer), named "
                    + "after the set or \"Order {id}\". Body {\"items\": [{\"rfidTags\": [\"04A1...\", ...]}, ...]}: one entry "
                    + "per order line, in the order's line order, with one tag per card. 400 INVALID_ORDER if the lines or tag "
                    + "counts don't match, or a tag is blank, over 255 characters or sent twice; 409 DUPLICATE_RFID_TAG if a "
                    + "tag is already on a card; 409 ORDER_NOT_PENDING if already fulfilled or cancelled.")
    @PostMapping("/{orderId}/fulfil")
    public CardOrderResponse fulfil(@PathVariable Long orderId, @RequestBody FulfilRequest request) {
        List<List<String>> tags = request.items() == null ? null
                : request.items().stream().map(line -> line == null ? null : line.rfidTags()).toList();
        return CardOrderResponse.from(fulfilOrderUseCase.execute(orderId, tags));
    }
}
