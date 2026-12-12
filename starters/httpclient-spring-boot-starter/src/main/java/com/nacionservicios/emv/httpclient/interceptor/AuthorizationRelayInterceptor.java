package com.nacionservicios.emv.httpclient.interceptor;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Reenvía el {@code Authorization} de la petición entrante a la saliente, para que el servicio llamado vea al mismo
 * usuario. Si no hay petición entrante (un job, un hilo propio) o ya hay un {@code Authorization} puesto a mano, no
 * toca nada. Solo sirve en hilos de la petición: el contexto no viaja a otros hilos.
 */
public class AuthorizationRelayInterceptor implements ClientHttpRequestInterceptor {

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        if (!request.getHeaders().containsHeader(HttpHeaders.AUTHORIZATION)
                && RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest inbound = attributes.getRequest();
            String token = inbound.getHeader(HttpHeaders.AUTHORIZATION);
            if (token != null && !token.isBlank()) {
                request.getHeaders().set(HttpHeaders.AUTHORIZATION, token);
            }
        }
        return execution.execute(request, body);
    }
}
