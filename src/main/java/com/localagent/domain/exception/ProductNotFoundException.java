package com.localagent.domain.exception;

public class ProductNotFoundException extends DomainException {

    public ProductNotFoundException(String message) {
        super(message);
    }

    public static ProductNotFoundException withId(long id) {
        return new ProductNotFoundException("No existe un producto con id " + id);
    }

    public static ProductNotFoundException withName(String name) {
        return new ProductNotFoundException("No existe un producto que coincida con '" + name + "'");
    }
}
