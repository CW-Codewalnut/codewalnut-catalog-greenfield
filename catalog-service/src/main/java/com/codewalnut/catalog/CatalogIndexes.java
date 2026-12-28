package com.codewalnut.catalog;

import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexInfo;

@Configuration
public class CatalogIndexes {
    @Bean
    ApplicationRunner createCatalogIndexes(MongoTemplate mongo) {
        return args -> {
            var indexes = mongo.indexOps(Product.class);
            indexes.ensureIndex(
                new Index().on("active", Sort.Direction.ASC)
                    .on("nameKey", Sort.Direction.ASC)
                    .on("_id", Sort.Direction.ASC)
                    .named("active_nameKey_id"));
            indexes.ensureIndex(
                new Index().on("active", Sort.Direction.ASC)
                    .on("category", Sort.Direction.ASC)
                    .on("nameKey", Sort.Direction.ASC)
                    .on("_id", Sort.Direction.ASC)
                    .named("active_category_nameKey_id"));

            for (IndexInfo index : indexes.getIndexInfo()) {
                if (index.getName().equals("active_1_nameKey_1")
                    || index.getName().equals("active_1_category_1_nameKey_1")) {
                    indexes.dropIndex(index.getName());
                }
            }
        };
    }
}
