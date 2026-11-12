package com.nacionservicios.emv.samples.airag.domain.port.out;

import com.nacionservicios.emv.samples.airag.domain.model.SampleItem;

import java.util.Optional;

/** Puerto de salida -- la implementación real va en infrastructure/persistence/. */
public interface SampleItemRepository {

    SampleItem save(SampleItem item);

    Optional<SampleItem> findById(String id);
}
