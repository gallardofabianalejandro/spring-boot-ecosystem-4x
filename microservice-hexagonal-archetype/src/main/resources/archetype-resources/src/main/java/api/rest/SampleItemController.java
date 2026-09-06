package ${package}.api.rest;

import ${package}.api.request.CreateSampleItemRequest;
import ${package}.api.response.SampleItemResponse;
import ${package}.application.dto.SampleItemDto;
import ${package}.domain.port.in.CreateSampleItemUseCase;
import ${package}.domain.port.in.GetSampleItemUseCase;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Ejemplo de endpoint hexagonal -- reemplazar por los controllers reales.
 * Nunca poner lógica de negocio acá, solo mapeo request/response y llamado
 * al use case.
 */
@RestController
@RequestMapping("/api/v1/sample-items")
public class SampleItemController {

    private final CreateSampleItemUseCase createUseCase;
    private final GetSampleItemUseCase getUseCase;

    public SampleItemController(CreateSampleItemUseCase createUseCase, GetSampleItemUseCase getUseCase) {
        this.createUseCase = createUseCase;
        this.getUseCase = getUseCase;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SampleItemResponse create(@Valid @RequestBody CreateSampleItemRequest request) {
        var item = createUseCase.create(request.name());
        return SampleItemResponse.from(SampleItemDto.from(item));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SampleItemResponse> getById(@PathVariable String id) {
        var item = getUseCase.getById(id);
        return ResponseEntity.ok(SampleItemResponse.from(SampleItemDto.from(item)));
    }
}
