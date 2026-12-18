package com.minishop.product;

public record VersionedProduct(ProductResponse product, long version) {
}
