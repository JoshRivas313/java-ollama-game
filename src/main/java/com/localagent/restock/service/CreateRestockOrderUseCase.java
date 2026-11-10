package com.localagent.restock.service;


import java.util.List;

public interface CreateRestockOrderUseCase {

    /** Crea una orden con las cantidades indicadas. */
    RestockOrderResult create(List<RestockItemCommand> items);

    /**
     * Crea una orden que lleva cada producto hasta su stock objetivo. El servidor calcula las unidades
     * (objetivo menos stock actual) y rechaza la orden completa si algún producto ya alcanza el objetivo.
     */
    RestockOrderResult createToTarget(List<RestockTargetCommand> targets);
}
