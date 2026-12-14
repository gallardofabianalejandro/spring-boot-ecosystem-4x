package ${package}.api.grpc;

import ${package}.api.error.SampleItemErrors;
import com.nacionservicios.emv.grpc.error.DomainErrorMapping;
import com.nacionservicios.emv.grpc.error.MappedError;
import io.grpc.Status;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Errores del ejemplo con el mismo codigo de negocio que REST, como Status + ErrorInfo.reason. */
@Component
public class SampleItemGrpcErrorMapping implements DomainErrorMapping {

    @Override
    public Optional<MappedError> map(Throwable error) {
        return SampleItemErrors.resolve(error)
                .map(entry -> new MappedError(Status.Code.valueOf(entry.grpcCode().name()), entry.code(), entry.message()));
    }
}
