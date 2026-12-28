package com.codewalnut.catalog;
import java.util.*;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.data.domain.Sort;

@Service
public class CatalogService {
    private final MongoTemplate mongo;
    public CatalogService(MongoTemplate mongo) { this.mongo=mongo; }
    public SearchResponse search(String q, String category, int page, int size) {
        String normalized = normalizeAndValidate(q, category, page, size);

        Criteria criteria = Criteria.where("active").is(true);
        if (!normalized.isEmpty()) {
            criteria = criteria.and("nameKey").gte(normalized).lt(prefixUpperBound(normalized));
        }
        if (!category.trim().isEmpty()) {
            criteria = criteria.and("category").is(category.trim());
        }
        Query query = Query.query(criteria)
            .with(Sort.by(Sort.Order.asc("nameKey"), Sort.Order.asc("_id")))
            .skip((long) page * size)
            .limit(size);
        query.fields().include("name", "nameKey", "category", "priceCents", "active");

        long total = mongo.count(Query.query(criteria), Product.class);
        long totalPages = total == 0 ? 0 : (total + size - 1) / size;
        List<Product> products = mongo.find(query, Product.class);
        List<CatalogProductView> items = products.stream()
            .map(CatalogProductView::from).toList();
        return new SearchResponse(items, page, size, total, totalPages);
    }
    public void setVisibility(String id, boolean active) {
        if (id == null || id.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Product id is required");
        }
        var result = mongo.updateFirst(
            Query.query(Criteria.where("_id").is(id)),
            new Update().set("active", active),
            Product.class);
        if (result.getMatchedCount() == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found");
        }
    }

    String normalizeAndValidate(String q, String category, int page, int size) {
        if (page < 0 || page > 1000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be between 0 and 1000");
        }
        if (size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "size must be between 1 and 100");
        }
        String normalized = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        if (normalized.length() > 80) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "q must contain at most 80 characters");
        }
        String trimmedCategory = category == null ? "" : category.trim();
        if (!trimmedCategory.isEmpty()
            && !List.of("TOOLS", "OFFICE", "ELECTRONICS").contains(trimmedCategory)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid category");
        }
        return normalized;
    }

    private static String prefixUpperBound(String prefix) {
        char[] chars = prefix.toCharArray();
        for (int i = chars.length - 1; i >= 0; i--) {
            if (chars[i] != Character.MAX_VALUE) {
                chars[i]++;
                return new String(chars, 0, i + 1);
            }
        }
        return "\uffff";
    }
}
