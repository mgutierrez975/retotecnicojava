package com.challenge.products.exception;

public class ProductNotFoundException extends RuntimeException {

    public ProductNotFoundException() {
        super("El producto no existe");
    }
}
