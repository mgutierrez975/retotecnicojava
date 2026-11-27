package com.challenge.products.exception;

public class DuplicateSkuException extends RuntimeException {

    public DuplicateSkuException(Throwable cause) {
        super("El SKU ya pertenece a otro producto", cause);
    }
}
