package dev.ingressos.pagamentos;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import dev.ingressos.pedidos.Pedido;
import dev.ingressos.pedidos.PedidoRepositorio;
import dev.ingressos.pedidos.PedidoServico;
import dev.ingressos.pedidos.SituacaoPedido;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

/**
 * Liga pedidos ao gateway. Nunca confia num único caminho: a decisão pode chegar pelo webhook,
 * pela reconciliação (GET no gateway) ou pelo gateway simulado, e todos passam por {@link #aplicar}.
 */
@Service
public class PagamentoServico {

    private static final Logger log = LoggerFactory.getLogger(PagamentoServico.class);

    private final GatewayPagamento gateway;
    private final PedidoRepositorio pedidos;
    private final PedidoServico pedidoServico;
    private final Clock relogio;
    private final MeterRegistry metricas;

    PagamentoServico(GatewayPagamento gateway, PedidoRepositorio pedidos, PedidoServico pedidoServico, Clock relogio,
                     MeterRegistry metricas) {
        this.gateway = gateway;
        this.pedidos = pedidos;
        this.pedidoServico = pedidoServico;
        this.relogio = relogio;
        this.metricas = metricas;
        // Nascem em zero: sem isso o Prometheus só veria o contador já em 1 e perderia o primeiro pagamento.
        for (String origem : List.of("criação", "gateway simulado", "webhook", "reconciliação")) {
            contar(SituacaoPagamento.APROVADO, origem, 0, 0);
            contar(SituacaoPagamento.RECUSADO, origem, 0, 0);
        }
        for (String origem : List.of("estorno", "webhook", "reconciliação", "gateway simulado")) {
            contar(SituacaoPagamento.ESTORNADO, origem, 0, 0);
        }
    }

    /** Chave de idempotência estável: repetir a criação nunca gera um segundo pagamento. */
    static String chaveCriacao(UUID pedidoId) {
        return "pedido-" + pedidoId;
    }

    /** Cria o pagamento no gateway. O pedido já está gravado; se o gateway cair, um job tenta de novo. */
    public void iniciar(UUID pedidoId) {
        Pedido pedido = pedidos.buscar(pedidoId).orElseThrow();
        if (pedido.situacao() != SituacaoPedido.AGUARDANDO_PAGAMENTO || pedido.pagamentoId() != null || pedido.gratuito()) {
            return;
        }
        try {
            var pagamento = gateway.criar(chaveCriacao(pedidoId), pedido.valorCentavos(), "pedido-" + pedido.codigo());
            pedidos.registrarPagamento(pedidoId, pagamento.id(), relogio.instant());
            if (pagamento.situacao() != SituacaoPagamento.PENDENTE) {
                aplicar(pagamento.id(), pagamento.situacao(), "criação");
            }
        } catch (GatewayIndisponivelException e) {
            pedidos.registrarFalhaPagamento(pedidoId, relogio.instant());
            log.warn("Gateway indisponível ao criar pagamento do pedido {}: vai tentar de novo", pedidoId);
        }
    }

    @EventListener
    void aoDecidir(DecisaoPagamento decisao) {
        aplicar(decisao.pagamentoId(), decisao.situacao(), "gateway simulado");
    }

    /**
     * Aplica uma decisão do gateway. Idempotente: decisões repetidas não mudam nada.
     * A origem (webhook, reconciliação...) vai para o log, para saber por qual caminho o pedido andou.
     */
    public void aplicar(String pagamentoId, SituacaoPagamento situacao, String origem) {
        var pedido = pedidos.buscarPorPagamento(pagamentoId);
        if (pedido.isEmpty()) {
            log.warn("Decisão para pagamento desconhecido {} (via {})", pagamentoId, origem);
            return;
        }
        UUID id = pedido.get().id();
        if (situacao != SituacaoPagamento.PENDENTE) {
            // Só o código público do pedido: o id e o token dão acesso à página do pedido.
            log.info("Pagamento {} do pedido {}: {} (via {})", pagamentoId, pedido.get().codigo(), situacao, origem);
        }
        boolean mudou = switch (situacao) {
            case APROVADO -> pedidoServico.confirmarPagamento(id);
            case RECUSADO -> pedidoServico.recusarPagamento(id);
            case ESTORNADO -> pedidoServico.concluirEstorno(id);
            case PENDENTE -> false;
        };
        if (mudou) {
            contar(situacao, origem, 1, pedido.get().valorCentavos());
        }
    }

    /** Só conta quando o pedido mudou de fato: aviso repetido não vira venda em dobro no painel. */
    private void contar(SituacaoPagamento situacao, String origem, int pagamentos, long valorCentavos) {
        String rotulo = situacao.name().toLowerCase(Locale.ROOT);
        metricas.counter("ingressos.pagamentos", "situacao", rotulo, "origem", origem).increment(pagamentos);
        metricas.counter("ingressos.pagamentos.centavos", "situacao", rotulo, "origem", origem).increment(valorCentavos);
    }

    /** Pedidos sem pagamento criado (gateway estava fora): repete com a mesma chave. */
    public void criarPendentes() {
        pedidos.semPagamentoCriado(relogio.instant(), 50).forEach(this::iniciar);
    }

    /** Não confia só no webhook: consulta o gateway para pedidos parados. */
    public void reconciliar() {
        Instant agora = relogio.instant();
        for (Pedido pedido : pedidos.paraReconciliar(agora.minus(Duration.ofMinutes(1)), agora.minus(Duration.ofHours(24)), 50)) {
            try {
                var atual = gateway.consultar(pedido.pagamentoId());
                aplicar(atual.id(), atual.situacao(), "reconciliação");
            } catch (RuntimeException e) {
                log.warn("Falha ao reconciliar pedido {}: {}", pedido.id(), e.getMessage());
            }
        }
    }

    /** Compensação da saga: estorna pagamentos aprovados de pedidos que não podem ser honrados. */
    public void processarEstornos() {
        for (Pedido pedido : pedidos.comEstornoPendente(50)) {
            try {
                var resultado = gateway.estornar(pedido.pagamentoId());
                if (resultado.situacao() == SituacaoPagamento.ESTORNADO) {
                    aplicar(resultado.id(), SituacaoPagamento.ESTORNADO, "estorno");
                }
            } catch (RuntimeException e) {
                log.warn("Falha ao estornar pedido {}: {}", pedido.id(), e.getMessage());
            }
        }
    }
}
