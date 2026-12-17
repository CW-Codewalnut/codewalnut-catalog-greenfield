package com.codewalnut.catalog;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
@Service
public class CatalogService {
    private final MongoTemplate mongo;
    public CatalogService(MongoTemplate mongo) { this.mongo=mongo; }
    public SearchResponse search(String q, String category, int page, int size) {

        throw new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED,"Implement validated indexed search");

    }
    public void setVisibility(String id, boolean active) {

        throw new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED,"Implement visibility update");

    }
}
