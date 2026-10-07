package com.localagent.adapter.in.http;

import org.springframework.data.domain.Pageable;
import com.localagent.application.dto.PageQuery;
import com.localagent.adapter.in.http.dto.response.PageResponse;
import com.localagent.adapter.in.http.dto.request.CreateRestockRequest;
import com.localagent.adapter.in.http.dto.response.RestockOrderResponse;
import com.localagent.application.dto.RestockItemCommand;
import com.localagent.application.port.in.CreateRestockOrderUseCase;
import com.localagent.application.port.in.GetRestockOrdersUseCase;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/restock-orders")
public class RestockHttpAdapter {

    private final CreateRestockOrderUseCase createOrder;
    private final GetRestockOrdersUseCase getOrders;

    public RestockHttpAdapter(CreateRestockOrderUseCase createOrder, GetRestockOrdersUseCase getOrders) {
        this.createOrder = createOrder;
        this.getOrders = getOrders;
    }

    /** Camino tradicional, sin IA: el mismo caso de uso que usa la tool del agente. */
    @Operation(summary = "Crear orden de reposición sin IA (mismo caso de uso que usa el agente)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RestockOrderResponse create(@Valid @RequestBody CreateRestockRequest request) {
        return RestockOrderResponse.from(createOrder.create(request.items().stream()
                .map(i -> new RestockItemCommand(i.productId(), i.quantity())).toList()));
    }

    @Operation(summary = "Listar órdenes de reposición, la más reciente primero (paginado)",
            description = "Parámetros: ?page=0&size=20. El tamaño máximo es 100.")
    @GetMapping
    public PageResponse<RestockOrderResponse> list(Pageable pageable) {
        return PageResponse.from(getOrders.getPage(new PageQuery(pageable.getPageNumber(), pageable.getPageSize())),
                RestockOrderResponse::from);
    }
}
