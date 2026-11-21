package com.nacionservicios.emv.gcp.bigquery.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.cloud.storage.Blob;
import com.google.cloud.storage.Storage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

class AbstractGcsJsonLoaderTest {

    record Cfg(String name, int limit) {}

    static class Loader extends AbstractGcsJsonLoader {
        Loader(Storage storage) {
            super(JsonMapper.builder().build(), storage);
        }

        Cfg object(String name) throws IOException {
            return loadObject("bucket", name, Cfg.class);
        }

        List<Cfg> list(String name) throws IOException {
            return loadList("bucket", name, Cfg.class);
        }

        Map<String, Integer> map(String name) throws IOException {
            return load("bucket", name, new TypeReference<Map<String, Integer>>() {});
        }

        Optional<Cfg> safe(String name) {
            return loadObjectSafe("bucket", name, Cfg.class);
        }

        Optional<Cfg> ifContentType(String name, String type) {
            return loadIfContentType("bucket", name, Cfg.class, type);
        }
    }

    private final Storage storage = mock(Storage.class);
    private final Loader loader = new Loader(storage);

    private void givenBlob(String name, String json, String contentType) {
        var blob = mock(Blob.class);
        when(blob.exists()).thenReturn(true);
        when(blob.getContent()).thenReturn(json.getBytes(StandardCharsets.UTF_8));
        when(blob.getContentType()).thenReturn(contentType);
        when(storage.get("bucket", name)).thenReturn(blob);
    }

    @Test
    void loadObject_whenValidJson_thenDeserializes() throws IOException {
        givenBlob("a.json", "{\"name\":\"x\",\"limit\":3}", "application/json");

        assertThat(loader.object("a.json")).isEqualTo(new Cfg("x", 3));
    }

    @Test
    void loadList_whenJsonArray_thenDeserializesEveryElement() throws IOException {
        givenBlob("l.json", "[{\"name\":\"a\",\"limit\":1},{\"name\":\"b\",\"limit\":2}]", "application/json");

        assertThat(loader.list("l.json")).containsExactly(new Cfg("a", 1), new Cfg("b", 2));
    }

    @Test
    void load_whenTypeReference_thenKeepsGenericTypes() throws IOException {
        givenBlob("m.json", "{\"a\":1,\"b\":2}", "application/json");

        assertThat(loader.map("m.json")).containsEntry("a", 1).containsEntry("b", 2);
    }

    @Test
    void loadObject_whenObjectMissing_thenThrowsGcsLoadException() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> loader.object("nada.json"))
                .isInstanceOf(AbstractGcsJsonLoader.GcsLoadException.class);
    }

    @Test
    void loadObjectSafe_whenInvalidJson_thenEmpty() {
        givenBlob("roto.json", "{no es json", "application/json");

        assertThat(loader.safe("roto.json")).isEmpty();
    }

    @Test
    void loadIfContentType_whenTypeDiffers_thenEmptyAndWhenMatchesThenValue() {
        givenBlob("t.json", "{\"name\":\"x\",\"limit\":1}", "text/plain");

        assertThat(loader.ifContentType("t.json", "application/json")).isEmpty();
        assertThat(loader.ifContentType("t.json", "text/plain")).contains(new Cfg("x", 1));
    }
}
