package ${package}.api.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ${package}.domain.exception.SampleItemAlreadyExistsException;
import ${package}.domain.exception.SampleItemNotFoundException;
import ${package}.domain.model.Paged;
import ${package}.domain.model.SampleItem;
import ${package}.domain.model.SampleItemData;
import ${package}.domain.port.in.CreateSampleItemUseCase;
import ${package}.domain.port.in.GetSampleItemUseCase;
import ${package}.domain.port.in.ListSampleItemsUseCase;
import com.nacionservicios.emv.graphql.autoconfigure.GraphQlPlatformAutoConfiguration;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Capa GraphQL sin red: el contrato (.graphqls), los casos de uso simulados y el contrato de errores del starter. */
@GraphQlTest(SampleItemGraphQlController.class)
@ImportAutoConfiguration(GraphQlPlatformAutoConfiguration.class)
class SampleItemGraphQlControllerTest {

    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String CREATE = """
            mutation { createSampleItem(input: {name: "nuevo", description: "desc", quantity: 3, price: 12.5}) { id name price } }""";

    @Autowired
    private GraphQlTester tester;

    @MockitoBean
    private CreateSampleItemUseCase createUseCase;

    @MockitoBean
    private GetSampleItemUseCase getUseCase;

    @MockitoBean
    private ListSampleItemsUseCase listUseCase;

    private static SampleItem item(String name) {
        return new SampleItem(ID, name, "desc", 3, new BigDecimal("12.50"));
    }

    @Test
    void sampleItem_whenExists_thenReturnsFields() {
        when(getUseCase.getById(ID)).thenReturn(item("ejemplo"));

        var response = tester.document("{ sampleItem(id: \"" + ID + "\") { id name quantity price } }").execute();

        response.path("sampleItem.name").entity(String.class).isEqualTo("ejemplo");
        response.path("sampleItem.price").entity(Double.class).isEqualTo(12.5);
    }

    @Test
    void sampleItem_whenNotFound_thenErrorWithBusinessCode() {
        when(getUseCase.getById(ID)).thenThrow(new SampleItemNotFoundException(ID));

        tester.document("{ sampleItem(id: \"" + ID + "\") { name } }").execute().errors().satisfy(errors -> {
            assertThat(errors).hasSize(1);
            assertThat(errors.getFirst().getExtensions()).containsEntry("code", "SAMPLE_ITEM_NOT_FOUND");
        });
    }

    @Test
    void sampleItems_whenDefaults_thenReturnsPageWithMetadata() {
        when(listUseCase.list(0, 20)).thenReturn(new Paged<>(List.of(item("a"), item("b")), 0, 20, 2));

        var response = tester.document("{ sampleItems { content { name } totalElements totalPages first last } }")
                .execute();

        response.path("sampleItems.content[*].name").entityList(String.class).containsExactly("a", "b");
        response.path("sampleItems.totalElements").entity(Integer.class).isEqualTo(2);
        response.path("sampleItems.last").entity(Boolean.class).isEqualTo(true);
    }

    @Test
    void sampleItems_whenSizeAboveLimit_thenValidationErrorAndNoUseCaseCall() {
        tester.document("{ sampleItems(size: 101) { totalElements } }").execute().errors().satisfy(errors -> {
            assertThat(errors).hasSize(1);
            assertThat(errors.getFirst().getExtensions()).containsEntry("code", "VALIDATION_ERROR");
        });

        verifyNoInteractions(listUseCase);
    }

    @Test
    void createSampleItem_whenValidInput_thenReturnsCreated() {
        when(createUseCase.create(any(SampleItemData.class))).thenReturn(item("nuevo"));

        tester.document(CREATE).execute().path("createSampleItem.name").entity(String.class).isEqualTo("nuevo");
    }

    @Test
    void createSampleItem_whenInputInvalid_thenValidationErrorAndNoUseCaseCall() {
        var invalid = "mutation { createSampleItem(input: {name: \"\", quantity: -1, price: 1}) { id } }";

        tester.document(invalid).execute().errors().satisfy(errors -> {
            assertThat(errors).hasSize(1);
            assertThat(errors.getFirst().getExtensions()).containsEntry("code", "VALIDATION_ERROR");
        });

        verifyNoInteractions(createUseCase);
    }

    @Test
    void createSampleItem_whenNameAlreadyExists_thenErrorWithBusinessCode() {
        when(createUseCase.create(any(SampleItemData.class))).thenThrow(new SampleItemAlreadyExistsException("nuevo"));

        tester.document(CREATE).execute().errors().satisfy(errors ->
                assertThat(errors.getFirst().getExtensions()).containsEntry("code", "SAMPLE_ITEM_ALREADY_EXISTS"));
    }

    @Test
    void sampleItem_whenUnexpectedFailure_thenGenericInternalErrorWithoutDetail() {
        when(getUseCase.getById(ID)).thenThrow(new IllegalStateException("jdbc://interno password=secreto"));

        tester.document("{ sampleItem(id: \"" + ID + "\") { name } }").execute().errors().satisfy(errors -> {
            assertThat(errors.getFirst().getMessage()).doesNotContain("secreto");
            assertThat(errors.getFirst().getExtensions()).containsEntry("code", "INTERNAL_SERVER_ERROR");
        });
    }
}
