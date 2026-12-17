package com.nacionservicios.emv.mongo.readmodel;

import static com.mongodb.client.model.Filters.and;
import static com.mongodb.client.model.Filters.eq;
import static com.mongodb.client.model.Filters.lt;

import com.mongodb.MongoWriteException;
import com.nacionservicios.emv.core.paging.PageResponse;
import com.nacionservicios.emv.core.readmodel.ReadModelRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.bson.Document;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

/**
 * {@link ReadModelRepository} sobre una coleccion de Mongo. La version de la proyeccion vive en el campo {@code _pv} del
 * documento; reemplazar y comparar es una sola operacion del servidor, y la primera insercion compite por la clave unica.
 */
public class MongoReadModelRepository<T> implements ReadModelRepository<T> {

    private static final String VERSION_FIELD = "_pv";
    private static final int DUPLICATE_KEY = 11000;

    private final MongoTemplate template;
    private final Class<T> type;

    public MongoReadModelRepository(MongoTemplate template, Class<T> type) {
        this.template = template;
        this.type = type;
    }

    @Override
    public Optional<T> findById(String id) {
        return Optional.ofNullable(template.findById(id, type));
    }

    @Override
    public List<T> findByIds(Collection<String> ids) {
        return ids.isEmpty() ? List.of() : template.find(new Query(Criteria.where("_id").in(ids)), type);
    }

    @Override
    public PageResponse<T> findPage(int page, int size) {
        long total = template.count(new Query(), type);
        var query = new Query().with(PageRequest.of(page, size, Sort.by("_id")));
        return PageResponse.of(template.find(query, type), page, size, total);
    }

    @Override
    public boolean upsertIfNewer(String id, long version, T document) {
        var bson = new Document();
        template.getConverter().write(document, bson);
        bson.put("_id", id);
        bson.put(VERSION_FIELD, version);
        var collection = template.getCollection(template.getCollectionName(type));
        if (collection.replaceOne(and(eq("_id", id), lt(VERSION_FIELD, version)), bson).getMatchedCount() == 1) {
            return true;
        }
        try {
            collection.insertOne(bson);
            return true;
        } catch (MongoWriteException e) {
            if (e.getError().getCode() == DUPLICATE_KEY) {
                return false;
            }
            throw e;
        }
    }

    @Override
    public void delete(String id) {
        template.remove(new Query(Criteria.where("_id").is(id)), type);
    }
}
