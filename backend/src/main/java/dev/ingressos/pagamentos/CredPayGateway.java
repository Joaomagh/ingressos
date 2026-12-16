package dev.ingressos.pagamentos;

import java.time.Duration;

import dev.ingressos.comum.IngressosProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * Adaptador do CredPay (API pública /v1). A chave fica só aqui no backend, vinda de variável de ambiente.
 */
public class CredPayGateway implements GatewayPagamento {

    record Resposta(String id, String status) {
    }

    private final RestClient http;

    public CredPayGateway(RestClient.Builder builder, IngressosProperties.Credpay config) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofSeconds(3));
        fabrica.setReadTimeout(Duration.ofSeconds(10));
        this.http = builder
                .baseUrl(config.baseUrl())
                .requestFactory(fabrica)
                .defaultHeader("Authorization", "Bearer " + config.apiKey())
                .build();
    }

    @Override
    public Pagamento criar(String chaveIdempotencia, int valorCentavos, String referenciaExterna) {
        return chamar(() -> http.post()
                .uri("/v1/pagamentos")
                .header("Idempotency-Key", chaveIdempotencia)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new CorpoCriacao(valorCentavos, referenciaExterna))
                .retrieve()
                .body(Resposta.class));
    }

    @Override
    public Pagamento consultar(String pagamentoId) {
        return chamar(() -> http.get().uri("/v1/pagamentos/{id}", pagamentoId).retrieve().body(Resposta.class));
    }

    @Override
    public Pagamento estornar(String pagamentoId) {
        return chamar(() -> http.post().uri("/v1/pagamentos/{id}/estorno", pagamentoId).retrieve().body(Resposta.class));
    }

    record CorpoCriacao(long valor, String referenciaExterna) {
    }

    private Pagamento chamar(java.util.function.Supplier<Resposta> chamada) {
        try {
            Resposta r = chamada.get();
            return new Pagamento(r.id(), SituacaoPagamento.de(r.status()));
        } catch (ResourceAccessException | HttpServerErrorException e) {
            throw new GatewayIndisponivelException("CredPay indisponível: " + e.getMessage(), e);
        }
    }
}
