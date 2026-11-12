package com.nacionservicios.emv.samples.airag.application.usecase;

import com.nacionservicios.emv.samples.airag.domain.exception.SampleItemNotFoundException;
import com.nacionservicios.emv.samples.airag.domain.model.SampleItem;
import com.nacionservicios.emv.samples.airag.domain.port.in.CreateSampleItemUseCase;
import com.nacionservicios.emv.samples.airag.domain.port.in.GetSampleItemUseCase;
import com.nacionservicios.emv.samples.airag.domain.port.out.SampleItemRepository;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Constructor injection siempre -- nunca @Autowired en campos. */
@Service
public class SampleItemUseCaseImpl implements CreateSampleItemUseCase, GetSampleItemUseCase {

    private final SampleItemRepository repository;

    public SampleItemUseCaseImpl(SampleItemRepository repository) {
        this.repository = repository;
    }

    @Override
    public SampleItem create(String name) {
        return repository.save(new SampleItem(UUID.randomUUID().toString(), name));
    }

    @Override
    public SampleItem getById(String id) {
        return repository.findById(id).orElseThrow(() -> new SampleItemNotFoundException(id));
    }
}
