package dev.ingressos.pagamentos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import dev.ingressos.Fixtures;
import dev.ingressos.TesteIntegracao;
import dev.ingressos.pedidos.CriarPedido;
import dev.ingressos.pedidos.Pedido;
import dev.ingressos.pedidos.PedidoRepositorio;
import dev.ingressos.pedidos.PedidoServico;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@TesteIntegracao
@Import(GatewayFalso.Config.class)
class PagamentoIT {

    static final String SEGREDO = "whsec_teste";

    @Autowired MockMvc mvc;
    @Autowired Fixtures fixtures;
    @Autowired PedidoServico pedidoServico;
    @Autowired PedidoRepositorio pedidos;
    @Autowired PagamentoServico pagamentos;
    @Autowired GatewayFalso gateway;
    @Autowired MeterRegistry metricas;

    final AssinaturaWebhook assinatura = new AssinaturaWebhook(SEGREDO, Duration.ofMinutes(5));
    Fixtures.Cenario cenario;

    @BeforeEach
    void preparar() {
        gateway.foraDoAr = false;
        cenario = fixtures.evento(5, new int[] {5000, 10});
    }

    private Pedido pedidoPago(int quantidade) {
        Pedido p = pedidoServico.criar(new CriarPedido(cenario.tipoId(), quantidade, "Ana", "ana@ex.com"), null);
        pagamentos.iniciar(p.id());
        return pedidos.buscar(p.id()).orElseThrow();
    }

    private ResultActions webhook(String entrega, String pagamentoId, String status, String cabecalho) throws Exception {
        String corpo = """
                {"id":"%s","evento":"pagamento.%s","criadoEm":"2026-12-13T10:00:00Z","dados":{"id":"%s","status":"%s","valor":5000,"moeda":"BRL"}}
                """.formatted(entrega, status.toLowerCase(), pagamentoId, status).strip();
        String assinado = cabecalho != null ? cabecalho : assinatura.assinar(Instant.now().getEpochSecond(), corpo);
        return mvc.perform(post("/api/webhooks/credpay")
                .contentType(MediaType.APPLICATION_JSON)
                .header("CredPay-Assinatura", assinado)
                .header("CredPay-Entrega", entrega)
                .header("CredPay-Evento", "pagamento." + status.toLowerCase())
                .content(corpo));
    }

    @Test
    void pedidoPagoCriaPagamentoComChaveDeIdempotenciaDoPedido() {
        Pedido p = pedidoPago(2);

        assertThat(p.pagamentoId()).isNotNull();
        assertThat(gateway.porChave).containsKey("pedido-" + p.id());
        assertThat(p.situacao().name()).isEqualTo("AGUARDANDO_PAGAMENTO");
    }

    @Test
    void webhookAprovadoConfirmaEWebhookRepetidoNaoDuplicaIngressos() throws Exception {
        Pedido p = pedidoPago(2);
        String entrega = UUID.randomUUID().toString();

        webhook(entrega, p.pagamentoId(), "APROVADO", null).andExpect(status().isOk());
        webhook(entrega, p.pagamentoId(), "APROVADO", null).andExpect(status().isOk());
        webhook(UUID.randomUUID().toString(), p.pagamentoId(), "APROVADO", null).andExpect(status().isOk());

        assertThat(fixtures.situacao(p.id())).isEqualTo("CONFIRMADO");
        assertThat(fixtures.ingressos(p.id())).isEqualTo(2);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void logDizPorQualCaminhoOPagamentoFoiConfirmado(CapturedOutput saida) throws Exception {
        Pedido p = pedidoPago(1);
        String entrega = UUID.randomUUID().toString();

        webhook(entrega, p.pagamentoId(), "APROVADO", null).andExpect(status().isOk());

        assertThat(saida.getOut())
                .contains("Webhook " + entrega + " aceito")
                .contains("do pedido " + p.codigo() + ": APROVADO (via webhook)")
                .doesNotContain(p.tokenAcesso());
    }

    @Test
    void webhookComAssinaturaErradaEhRecusado() throws Exception {
        Pedido p = pedidoPago(1);
        webhook(UUID.randomUUID().toString(), p.pagamentoId(), "APROVADO", "t=" + Instant.now().getEpochSecond() + ",v1=abc123")
                .andExpect(status().isUnauthorized());
        assertThat(fixtures.situacao(p.id())).isEqualTo("AGUARDANDO_PAGAMENTO");
    }

    @Test
    void webhookAntigoEhRecusadoContraReenvio() throws Exception {
        Pedido p = pedidoPago(1);
        String entrega = UUID.randomUUID().toString();
        String corpo = """
                {"id":"%s","evento":"pagamento.aprovado","criadoEm":"2026-12-13T10:00:00Z","dados":{"id":"%s","status":"APROVADO","valor":5000,"moeda":"BRL"}}
                """.formatted(entrega, p.pagamentoId()).strip();
        String antigo = assinatura.assinar(Instant.now().minus(Duration.ofMinutes(10)).getEpochSecond(), corpo);

        mvc.perform(post("/api/webhooks/credpay").contentType(MediaType.APPLICATION_JSON)
                        .header("CredPay-Assinatura", antigo).header("CredPay-Entrega", entrega).content(corpo))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void pagamentoRecusadoDevolveAVaga() throws Exception {
        Pedido p = pedidoPago(3);
        assertThat(fixtures.ocupados(cenario.lotes()[0])).isEqualTo(3);

        webhook(UUID.randomUUID().toString(), p.pagamentoId(), "RECUSADO", null).andExpect(status().isOk());

        assertThat(fixtures.situacao(p.id())).isEqualTo("RECUSADO");
        assertThat(fixtures.ocupados(cenario.lotes()[0])).isZero();
    }

    @Test
    void aprovadoDepoisDeExpirarViraEstornoESagaCompensa() throws Exception {
        Pedido p = pedidoPago(1);
        fixtures.vencerPrazo(p.id());
        pedidos.vencidos(Instant.now(), 100).forEach(pedidoServico::expirar);
        assertThat(fixtures.situacao(p.id())).isEqualTo("EXPIRADO");
        assertThat(fixtures.ocupados(cenario.lotes()[0])).isZero();

        gateway.decidir(p.pagamentoId(), SituacaoPagamento.APROVADO);
        webhook(UUID.randomUUID().toString(), p.pagamentoId(), "APROVADO", null).andExpect(status().isOk());
        assertThat(fixtures.situacao(p.id())).isEqualTo("ESTORNO_PENDENTE");
        assertThat(fixtures.ingressos(p.id())).isZero();

        pagamentos.processarEstornos();
        assertThat(gateway.estornos).contains(p.pagamentoId());

        webhook(UUID.randomUUID().toString(), p.pagamentoId(), "ESTORNADO", null).andExpect(status().isOk());
        assertThat(fixtures.situacao(p.id())).isEqualTo("ESTORNADO");
        assertThat(fixtures.ocupados(cenario.lotes()[0])).isZero();
    }

    @Test
    void reconciliacaoAplicaDecisaoQuandoOWebhookSePerde() {
        Pedido p = pedidoPago(1);
        gateway.decidir(p.pagamentoId(), SituacaoPagamento.APROVADO);

        fixtures.envelhecer(p.id()); // parado há mais de 1 minuto, sem webhook

        pagamentos.reconciliar();

        assertThat(fixtures.situacao(p.id())).isEqualTo("CONFIRMADO");
    }

    @Test
    void gatewayForaDoArNaCriacaoTentaDeNovoComAMesmaChave() {
        gateway.foraDoAr = true;
        Pedido p = pedidoPago(1);
        assertThat(p.pagamentoId()).isNull();
        assertThat(fixtures.situacao(p.id())).isEqualTo("AGUARDANDO_PAGAMENTO");

        gateway.foraDoAr = false;
        pagamentos.criarPendentes();

        assertThat(pedidos.buscar(p.id()).orElseThrow().pagamentoId()).isNotNull();
        assertThat(gateway.porChave).containsKey("pedido-" + p.id());
    }

    @Test
    void expiracaoEAprovacaoAoMesmoTempoNuncaLiberamAVagaDuasVezes() throws Exception {
        int rodadas = 15;
        // Uma vaga por rodada: se a aprovação ganhar sempre, o lote não pode esgotar no meio do teste.
        cenario = fixtures.evento(5, new int[] {5000, rodadas});
        int confirmadas = 0;
        for (int rodada = 0; rodada < rodadas; rodada++) {
            Pedido p = pedidoPago(1);
            fixtures.vencerPrazo(p.id());
            var largada = new CountDownLatch(1);
            try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
                pool.submit(() -> { largada.await(); return pedidoServico.expirar(p.id()); });
                pool.submit(() -> { largada.await(); pedidoServico.confirmarPagamento(p.id()); return null; });
                largada.countDown();
            }
            String situacao = fixtures.situacao(p.id());
            assertThat(situacao).isIn("CONFIRMADO", "ESTORNO_PENDENTE");
            if (situacao.equals("CONFIRMADO")) {
                confirmadas++;
                assertThat(fixtures.ingressos(p.id())).isEqualTo(1);
            } else {
                assertThat(fixtures.ingressos(p.id())).isZero();
            }
        }
        // Cada vaga ocupada corresponde a um pedido confirmado: nenhuma liberada duas vezes, nenhuma perdida.
        assertThat(fixtures.ocupados(cenario.lotes()[0])).isEqualTo(confirmadas);
    }

    private double contados(String metrica) {
        return metricas.find(metrica).tag("situacao", "aprovado").counters().stream().mapToDouble(c -> c.count()).sum();
    }

    @Test
    void metricaContaCadaPagamentoUmaVezMesmoComAvisosRepetidos() throws Exception {
        Pedido p = pedidoPago(2);
        double antes = contados("ingressos.pagamentos");
        double centavosAntes = contados("ingressos.pagamentos.centavos");

        webhook(UUID.randomUUID().toString(), p.pagamentoId(), "APROVADO", null).andExpect(status().isOk());
        webhook(UUID.randomUUID().toString(), p.pagamentoId(), "APROVADO", null).andExpect(status().isOk());
        pagamentos.aplicar(p.pagamentoId(), SituacaoPagamento.APROVADO, "reconciliação");

        assertThat(contados("ingressos.pagamentos") - antes).isEqualTo(1);
        assertThat(contados("ingressos.pagamentos.centavos") - centavosAntes).isEqualTo(p.valorCentavos());
    }
}
