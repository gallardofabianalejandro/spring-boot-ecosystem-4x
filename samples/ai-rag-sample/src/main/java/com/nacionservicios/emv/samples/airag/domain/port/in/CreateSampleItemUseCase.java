package com.nacionservicios.emv.samples.airag.domain.port.in;

import com.nacionservicios.emv.samples.airag.domain.model.SampleItem;

public interface CreateSampleItemUseCase {

    SampleItem create(String name);
}
