package ${package}.application.usecase;

import ${package}.domain.exception.SampleItemAlreadyExistsException;
import ${package}.domain.exception.SampleItemNotFoundException;
import ${package}.domain.model.Paged;
import ${package}.domain.model.SampleItem;
import ${package}.domain.model.SampleItemData;
import ${package}.domain.port.in.CreateSampleItemUseCase;
import ${package}.domain.port.in.DeleteSampleItemUseCase;
import ${package}.domain.port.in.GetSampleItemUseCase;
import ${package}.domain.port.in.ListSampleItemsUseCase;
import ${package}.domain.port.in.UpdateSampleItemUseCase;
import ${package}.domain.port.out.SampleItemRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Constructor injection siempre -- nunca @Autowired en campos. */
@Service
public class SampleItemUseCaseImpl implements CreateSampleItemUseCase, GetSampleItemUseCase, ListSampleItemsUseCase,
        UpdateSampleItemUseCase, DeleteSampleItemUseCase {

    private final SampleItemRepository repository;

    public SampleItemUseCaseImpl(SampleItemRepository repository) {
        this.repository = repository;
    }

    @Override
    public SampleItem create(SampleItemData data) {
        var item = SampleItem.create(data);
        ensureNameIsFree(item.name(), item.id());
        return repository.save(item);
    }

    @Override
    public SampleItem createOnce(SampleItemData data, UUID idempotencyKey) {
        var item = SampleItem.create(data, idempotencyKey);
        var existing = repository.findById(item.id());
        if (existing.isPresent()) {
            // La misma clave con otros datos no es un reintento: se rechaza.
            if (!existing.get().equals(item)) {
                throw new SampleItemAlreadyExistsException(item.name());
            }
            return existing.get();
        }
        ensureNameIsFree(item.name(), item.id());
        return repository.save(item);
    }

    @Override
    public SampleItem getById(UUID id) {
        return repository.findById(id).orElseThrow(() -> new SampleItemNotFoundException(id));
    }

    @Override
    public Paged<SampleItem> list(int page, int size) {
        return repository.findAll(page, size);
    }

    @Override
    public SampleItem update(UUID id, SampleItemData data) {
        var updated = getById(id).with(data);
        ensureNameIsFree(updated.name(), id);
        return repository.save(updated);
    }

    @Override
    public void delete(UUID id) {
        if (!repository.deleteById(id)) {
            throw new SampleItemNotFoundException(id);
        }
    }

    private void ensureNameIsFree(String name, UUID ownId) {
        repository.findByName(name).filter(other -> !other.id().equals(ownId)).ifPresent(_ -> {
            throw new SampleItemAlreadyExistsException(name);
        });
    }
}
