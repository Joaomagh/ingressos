package dev.ingressos.pagamentos;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.springframework.context.ApplicationEventPublisher;

/**
 * Gateway em memória para a demo local e para quando o CredPay não está configurado.
 * Segue a mesma regra fictícia do CredPay: até R$ 1.000,00 aprova, acima recusa.
 * A decisão chega alguns segundos depois, como um webhook.
 */
public class GatewaySimulado implements GatewayPagamento {

    static final int LIMITE_APROVACAO = 100_000;

    private final Map<String, Pagamento> porChave = new ConcurrentHashMap<>();
    private final Map<String, Pagamento> porId = new ConcurrentHashMap<>();
    private final ApplicationEventPublisher eventos;
    private final long atrasoMillis;
    private final ScheduledExecutorService agendador = Executors.newSingleThreadScheduledExecutor(
            Thread.ofVirtual().name("gateway-simulado").factory());

    public GatewaySimulado(ApplicationEventPublisher eventos, long atrasoMillis) {
        this.eventos = eventos;
        this.atrasoMillis = atrasoMillis;
    }

    @Override
    public Pagamento criar(String chaveIdempotencia, int valorCentavos, String referenciaExterna) {
        return porChave.computeIfAbsent(chaveIdempotencia, chave -> {
            var pagamento = new Pagamento("sim_" + UUID.randomUUID(), SituacaoPagamento.PENDENTE);
            porId.put(pagamento.id(), pagamento);
            var decisao = valorCentavos <= LIMITE_APROVACAO ? SituacaoPagamento.APROVADO : SituacaoPagamento.RECUSADO;
            agendador.schedule(() -> decidir(pagamento.id(), decisao), atrasoMillis, TimeUnit.MILLISECONDS);
            return pagamento;
        });
    }

    @Override
    public Pagamento consultar(String pagamentoId) {
        var pagamento = porId.get(pagamentoId);
        if (pagamento == null) {
            throw new IllegalArgumentException("Pagamento simulado desconhecido: " + pagamentoId);
        }
        return pagamento;
    }

    @Override
    public Pagamento estornar(String pagamentoId) {
        var atual = consultar(pagamentoId);
        if (atual.situacao() == SituacaoPagamento.APROVADO) {
            agendador.schedule(() -> decidir(pagamentoId, SituacaoPagamento.ESTORNADO), atrasoMillis, TimeUnit.MILLISECONDS);
        }
        return atual;
    }

    private void decidir(String id, SituacaoPagamento situacao) {
        porId.put(id, new Pagamento(id, situacao));
        eventos.publishEvent(new DecisaoPagamento(id, situacao));
    }
}
