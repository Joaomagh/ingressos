package dev.ingressos.pagamentos;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import dev.ingressos.comum.IngressosProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.web.client.RestClient;

/** Contrato com o CredPay simulado por WireMock: cabeçalhos, corpo, caminhos e tratamento de falha. */
class CredPayGatewayTest {

    @RegisterExtension
    static WireMockExtension credpay = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    CredPayGateway gateway;

    @BeforeEach
    void criar() {
        var config = new IngressosProperties.Credpay(credpay.baseUrl(), "cp_test_chave", "whsec_x", Duration.ofMinutes(5));
        gateway = new CredPayGateway(RestClient.builder(), config);
    }

    @Test
    void criaPagamentoComChaveDeApiEIdempotencia() {
        credpay.stubFor(post("/v1/pagamentos").willReturn(aResponse().withStatus(202)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"id\":\"8f1c\",\"status\":\"PENDENTE\",\"valor\":5000,\"moeda\":\"BRL\"}")));

        var pagamento = gateway.criar("pedido-123", 5000, "pedido-K7Q2-M9XA");

        assertThat(pagamento.id()).isEqualTo("8f1c");
        assertThat(pagamento.situacao()).isEqualTo(SituacaoPagamento.PENDENTE);
        credpay.verify(postRequestedFor(urlEqualTo("/v1/pagamentos"))
                .withHeader("Authorization", equalTo("Bearer cp_test_chave"))
                .withHeader("Idempotency-Key", equalTo("pedido-123"))
                .withHeader("Content-Type", equalTo("application/json"))
                .withRequestBody(equalToJson("{\"valor\":5000,\"referenciaExterna\":\"pedido-K7Q2-M9XA\"}")));
    }

    @Test
    void consultaEEstorna() {
        credpay.stubFor(get("/v1/pagamentos/8f1c").willReturn(aResponse().withHeader("Content-Type", "application/json")
                .withBody("{\"id\":\"8f1c\",\"status\":\"APROVADO\"}")));
        credpay.stubFor(post("/v1/pagamentos/8f1c/estorno").willReturn(aResponse().withHeader("Content-Type", "application/json")
                .withBody("{\"id\":\"8f1c\",\"status\":\"ESTORNADO\"}")));

        assertThat(gateway.consultar("8f1c").situacao()).isEqualTo(SituacaoPagamento.APROVADO);
        assertThat(gateway.estornar("8f1c").situacao()).isEqualTo(SituacaoPagamento.ESTORNADO);
    }

    @Test
    void erro5xxViraIndisponivelParaTentarDeNovo() {
        credpay.stubFor(post("/v1/pagamentos").willReturn(aResponse().withStatus(503)));

        assertThatThrownBy(() -> gateway.criar("pedido-1", 100, "ref"))
                .isInstanceOf(GatewayIndisponivelException.class);
    }
}
