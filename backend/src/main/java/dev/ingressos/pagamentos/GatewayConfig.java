package dev.ingressos.pagamentos;

import dev.ingressos.comum.IngressosProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
class GatewayConfig {

    private static final Logger log = LoggerFactory.getLogger(GatewayConfig.class);

    @Bean
    GatewayPagamento gatewayPagamento(IngressosProperties propriedades,
                                      ApplicationEventPublisher eventos) {
        var credpay = propriedades.credpay();
        if (credpay.configurado()) {
            log.info("Gateway de pagamento: CredPay em {}", credpay.baseUrl());
            return new CredPayGateway(RestClient.builder(), credpay);
        }
        log.warn("CREDPAY_API_KEY ausente: usando o gateway SIMULADO (aprova até R$ 1.000, recusa acima).");
        return new GatewaySimulado(eventos, 2_500);
    }
}
