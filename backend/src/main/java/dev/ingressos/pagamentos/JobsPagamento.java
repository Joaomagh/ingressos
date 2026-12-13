package dev.ingressos.pagamentos;

import dev.ingressos.pedidos.PedidoRepositorio;
import dev.ingressos.pedidos.PedidoServico;
import java.time.Clock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Jobs que mantêm pedidos e pagamentos coerentes mesmo se um webhook se perder. */
@Component
class JobsPagamento {

    private final PagamentoServico pagamentos;
    private final PedidoRepositorio pedidos;
    private final PedidoServico pedidoServico;
    private final Clock relogio;

    JobsPagamento(PagamentoServico pagamentos, PedidoRepositorio pedidos, PedidoServico pedidoServico, Clock relogio) {
        this.pagamentos = pagamentos;
        this.pedidos = pedidos;
        this.pedidoServico = pedidoServico;
        this.relogio = relogio;
    }

    @Scheduled(fixedDelayString = "${ingressos.jobs.intervalo-expiracao}", initialDelayString = "${ingressos.jobs.intervalo-expiracao}")
    void expirarPedidos() {
        pedidos.vencidos(relogio.instant(), 100).forEach(pedidoServico::expirar);
    }

    @Scheduled(fixedDelayString = "${ingressos.jobs.intervalo-pagamentos-pendentes}", initialDelayString = "${ingressos.jobs.intervalo-pagamentos-pendentes}")
    void criarPagamentosPendentes() {
        pagamentos.criarPendentes();
    }

    @Scheduled(fixedDelayString = "${ingressos.jobs.intervalo-reconciliacao}", initialDelayString = "${ingressos.jobs.intervalo-reconciliacao}")
    void reconciliar() {
        pagamentos.reconciliar();
    }

    @Scheduled(fixedDelayString = "${ingressos.jobs.intervalo-estornos}", initialDelayString = "${ingressos.jobs.intervalo-estornos}")
    void estornar() {
        pagamentos.processarEstornos();
    }
}
