package com.nacionservicios.emv.testing.fixtures.cache.good;

import org.springframework.cache.annotation.Cacheable;

class GoodCache {

    @Cacheable(cacheNames = "products", key = "#id")
    String byId(String id) {
        return id;
    }

    @Cacheable(cacheNames = "profiles", keyGenerator = "scopedKeyGenerator")
    String mine() {
        return "me";
    }

    String notCached() {
        return "plain";
    }
}
