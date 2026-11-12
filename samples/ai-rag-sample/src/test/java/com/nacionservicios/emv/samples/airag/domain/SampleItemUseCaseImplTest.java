package com.nacionservicios.emv.samples.airag.domain;

import com.nacionservicios.emv.samples.airag.application.usecase.SampleItemUseCaseImpl;
import com.nacionservicios.emv.samples.airag.domain.exception.SampleItemNotFoundException;
import com.nacionservicios.emv.samples.airag.domain.model.SampleItem;
import com.nacionservicios.emv.samples.airag.domain.port.out.SampleItemRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/** Unit puro, sin Spring context -- 90% cobertura mínima en domain/application. */
class SampleItemUseCaseImplTest {

    private final SampleItemRepository repository = mock(SampleItemRepository.class);
    private final SampleItemUseCaseImpl useCase = new SampleItemUseCaseImpl(repository);

    @Test
    void create_whenValidName_thenSavesAndReturnsItem() {
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        SampleItem created = useCase.create("ejemplo");

        assertThat(created.name()).isEqualTo("ejemplo");
        verify(repository).save(any(SampleItem.class));
    }

    @Test
    void getById_whenNotFound_thenThrowsDomainException() {
        when(repository.findById("no-existe")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.getById("no-existe"))
                .isInstanceOf(SampleItemNotFoundException.class);
    }
}
