package dev.ingressos.pagamentos;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

class AssinaturaWebhookTest {

    final AssinaturaWebhook assinatura = new AssinaturaWebhook("whsec_segredo", Duration.ofMinutes(5));
    final Instant agora = Instant.parse("2026-12-13T10:00:00Z");
    final String corpo = "{\"evento\":\"pagamento.aprovado\"}";

    @Test
    void aceitaAssinaturaCorretaDentroDaJanela() {
        String cabecalho = assinatura.assinar(agora.getEpochSecond() - 30, corpo);
        assertThat(assinatura.valida(cabecalho, corpo, agora)).isTrue();
    }

    @Test
    void recusaCorpoAlterado() {
        String cabecalho = assinatura.assinar(agora.getEpochSecond(), corpo);
        assertThat(assinatura.valida(cabecalho, corpo.replace("aprovado", "estornado"), agora)).isFalse();
    }

    @Test
    void recusaOutroSegredo() {
        String cabecalho = new AssinaturaWebhook("whsec_outro", Duration.ofMinutes(5)).assinar(agora.getEpochSecond(), corpo);
        assertThat(assinatura.valida(cabecalho, corpo, agora)).isFalse();
    }

    @Test
    void recusaInstanteForaDaJanela() {
        String cabecalho = assinatura.assinar(agora.getEpochSecond() - 301, corpo);
        assertThat(assinatura.valida(cabecalho, corpo, agora)).isFalse();
    }

    @Test
    void recusaCabecalhoMalFormado() {
        assertThat(assinatura.valida(null, corpo, agora)).isFalse();
        assertThat(assinatura.valida("v1=abc", corpo, agora)).isFalse();
        assertThat(assinatura.valida("t=abc,v1=abc", corpo, agora)).isFalse();
    }

    @Test
    void formatoIgualAoDoCredPay() {
        // t=<epoch>,v1=<64 hex> — HMAC-SHA256 de "t.corpo" com o segredo inteiro (incluindo "whsec_")
        assertThat(assinatura.assinar(1_797_000_000L, corpo)).matches("t=1797000000,v1=[0-9a-f]{64}");
    }
}
