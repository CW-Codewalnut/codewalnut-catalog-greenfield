package com.codewalnut.catalog;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogServiceTest {
    @Mock MongoTemplate mongo;

    @Test
    void validatesSearchParameters() {
        var service = new CatalogService(mongo);
        assertEquals("alpha", service.normalizeAndValidate(" ALPHA ", "TOOLS", 0, 20));
        assertBadRequest(() -> service.normalizeAndValidate("x".repeat(81), "", 0, 20));
        assertBadRequest(() -> service.normalizeAndValidate("", "", -1, 20));
        assertBadRequest(() -> service.normalizeAndValidate("", "", 1001, 20));
        assertBadRequest(() -> service.normalizeAndValidate("", "", 0, 0));
        assertBadRequest(() -> service.normalizeAndValidate("", "", 0, 101));
        assertBadRequest(() -> service.normalizeAndValidate("", "to", 0, 20));
    }

    @Test
    void returnsExactCountAndPublicViews() {
        var service = new CatalogService(mongo);
        when(mongo.count(any(Query.class), eq(Product.class))).thenReturn(1L);
        when(mongo.find(any(Query.class), eq(Product.class))).thenReturn(
            List.of(new Product("FIX-001", "Alpha Drill", "alpha drill", "TOOLS", 10000, true)));

        var response = service.search(" alpha ", "TOOLS", 0, 20);

        assertEquals(1, response.items().size());
        assertEquals("FIX-001", response.items().get(0).id());
        assertEquals(10000, response.items().get(0).priceCents());
        assertEquals(1L, response.total());
        assertEquals(1L, response.totalPages());
    }

    private static void assertBadRequest(org.junit.jupiter.api.function.Executable executable) {
        var exception = assertThrows(ResponseStatusException.class, executable);
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }
}
