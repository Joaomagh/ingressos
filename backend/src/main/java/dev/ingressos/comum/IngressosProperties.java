package dev.ingressos.comum;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("ingressos")
public record IngressosProperties(
        Duration prazoReserva,
        List<String> corsOrigens,
        String jwtSecret,
        Credpay credpay) {

    public record Credpay(String baseUrl, String apiKey, String webhookSecret, Duration toleranciaAssinatura) {

        public boolean configurado() {
            return apiKey != null && !apiKey.isBlank();
        }
    }
}
