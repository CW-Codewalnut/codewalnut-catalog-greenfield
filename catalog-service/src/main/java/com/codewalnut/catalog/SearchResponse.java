package com.codewalnut.catalog;
import java.util.List;
public record SearchResponse(
    List<CatalogProductView> items,
    int page,
    int size,
    long total,
    long totalPages
) {}
