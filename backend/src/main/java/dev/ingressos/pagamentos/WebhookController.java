package dev.ingressos.pagamentos;

import java.time.Clock;
import java.time.ZoneOffset;

import dev.ingressos.comum.IngressosProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Receptor do webhook do CredPay. Inbox idempotente: a mesma entrega (CredPay-Entrega) só é aplicada uma vez,
 * e a transição condicional do pedido garante o resto.
 */
@RestController
class WebhookController {

    private static final Logger log = LoggerFactory.getLogger(WebhookController.class);

    private final JdbcClient jdbc;
    private final PagamentoServico pagamentos;
    private final ObjectMapper json;
    private final Clock relogio;
    private final AssinaturaWebhook assinatura;

    WebhookController(JdbcClient jdbc, PagamentoServico pagamentos, ObjectMapper json, Clock relogio,
                      IngressosProperties propriedades) {
        this.jdbc = jdbc;
        this.pagamentos = pagamentos;
        this.json = json;
        this.relogio = relogio;
        String segredo = propriedades.credpay().webhookSecret();
        this.assinatura = segredo == null || segredo.isBlank()
                ? null
                : new AssinaturaWebhook(segredo, propriedades.credpay().toleranciaAssinatura());
    }

    @PostMapping("/api/webhooks/credpay")
    @Transactional
    ResponseEntity<Void> receber(@RequestHeader(value = "CredPay-Assinatura", required = false) String cabecalho,
                                 @RequestHeader(value = "CredPay-Entrega", required = false) String entrega,
                                 @RequestHeader(value = "CredPay-Evento", required = false) String evento,
                                 @RequestBody String corpo) {
        if (assinatura == null) {
            return ResponseEntity.status(503).build();
        }
        if (!assinatura.valida(cabecalho, corpo, relogio.instant())) {
            log.warn("Webhook com assinatura inválida ou fora da janela de tempo");
            return ResponseEntity.status(401).build();
        }
        if (entrega == null || entrega.isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        JsonNode envelope = json.readTree(corpo);
        JsonNode dados = envelope.path("dados");
        String pagamentoId = dados.path("id").asString(null);
        String status = dados.path("status").asString(null);
        String nomeEvento = evento != null ? evento : envelope.path("evento").asString("desconhecido");

        int novas = jdbc.sql("""
                insert into webhook_recebido (entrega_id, evento, pagamento_id, corpo, recebido_em)
                values (:entrega, :evento, :pag, :corpo, :agora)
                on conflict (entrega_id) do nothing
                """)
                .param("entrega", entrega)
                .param("evento", nomeEvento)
                .param("pag", pagamentoId)
                .param("corpo", corpo)
                .param("agora", relogio.instant().atOffset(ZoneOffset.UTC))
                .update();
        if (novas == 0) {
            log.info("Webhook {} ({}) repetido: ignorado", entrega, nomeEvento);
            return ResponseEntity.ok().build(); // entrega repetida: já processada
        }
        log.info("Webhook {} aceito: {} do pagamento {}", entrega, nomeEvento, pagamentoId);
        if (pagamentoId != null && status != null) {
            pagamentos.aplicar(pagamentoId, SituacaoPagamento.de(status), "webhook");
        }
        jdbc.sql("update webhook_recebido set processado_em = :agora where entrega_id = :entrega")
                .param("agora", relogio.instant().atOffset(ZoneOffset.UTC))
                .param("entrega", entrega)
                .update();
        return ResponseEntity.ok().build();
    }
}
