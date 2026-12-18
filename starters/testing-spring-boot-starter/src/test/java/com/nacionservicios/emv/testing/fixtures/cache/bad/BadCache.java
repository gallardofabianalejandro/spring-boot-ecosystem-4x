package com.nacionservicios.emv.testing.fixtures.cache.bad;

import org.springframework.cache.annotation.Cacheable;

class BadCache {

    @Cacheable("products")
    String byId(String id) {
        return id;
    }
}
