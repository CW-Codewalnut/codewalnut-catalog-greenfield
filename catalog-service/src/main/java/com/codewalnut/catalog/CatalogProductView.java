package com.codewalnut.catalog;

public record CatalogProductView(
    String id,
    String name,
    String category,
    long priceCents
) {
    public static CatalogProductView from(Product product) {
        return new CatalogProductView(
            product.id(),
            product.name(),
            product.category(),
            product.priceCents()
        );
    }
}
