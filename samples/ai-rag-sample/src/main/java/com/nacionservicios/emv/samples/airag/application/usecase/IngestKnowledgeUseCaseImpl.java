package com.nacionservicios.emv.samples.airag.application.usecase;

import com.nacionservicios.emv.rag.ingest.IngestionResult;
import com.nacionservicios.emv.rag.ingest.IngestionService;
import com.nacionservicios.emv.samples.airag.application.config.SampleProperties;
import com.nacionservicios.emv.samples.airag.domain.model.IngestionSummary;
import com.nacionservicios.emv.samples.airag.domain.port.in.IngestKnowledgeUseCase;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class IngestKnowledgeUseCaseImpl implements IngestKnowledgeUseCase {

    private final IngestionService ingestion;
    private final SampleProperties properties;

    public IngestKnowledgeUseCaseImpl(IngestionService ingestion, SampleProperties properties) {
        this.ingestion = ingestion;
        this.properties = properties;
    }

    @Override
    public IngestionSummary ingestAll() {
        Path dir = Path.of(properties.docsDir());
        if (!Files.isDirectory(dir)) {
            throw new IllegalStateException("app.sample.docs-dir no es un directorio: " + dir);
        }
        int ingested = 0;
        int skipped = 0;
        int chunks = 0;
        for (Path file : markdownFiles(dir)) {
            try {
                var result = ingestion.ingest(file.getFileName().toString(), Files.readString(file));
                if (result.status() == IngestionResult.Status.INGESTED) {
                    ingested++;
                    chunks += result.chunks();
                } else {
                    skipped++;
                }
            } catch (IOException e) {
                throw new UncheckedIOException("No se pudo leer " + file, e);
            }
        }
        return new IngestionSummary(ingested, skipped, chunks);
    }

    private static List<Path> markdownFiles(Path dir) {
        try (var stream = Files.list(dir)) {
            return stream.filter(p -> p.toString().endsWith(".md")).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo listar " + dir, e);
        }
    }
}
