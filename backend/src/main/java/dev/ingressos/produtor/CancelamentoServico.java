package dev.ingressos.produtor;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import dev.ingressos.comum.NegocioException;
import dev.ingressos.pedidos.PedidoAtualizado;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cancela o evento e todos os pedidos dele em uma transação. O dinheiro volta em segundo plano:
 * os pedidos pagos ficam em ESTORNO_PENDENTE e o job de estornos chama o gateway em lotes,
 * repetindo até conseguir (o estorno no CredPay é idempotente pela situação do pagamento).
 */
@Service
class CancelamentoServico {

    record Resultado(int estornosAgendados, int pedidosCancelados) {
    }

    private final JdbcClient jdbc;
    private final ApplicationEventPublisher eventos;
    private final Clock relogio;

    CancelamentoServico(JdbcClient jdbc, ApplicationEventPublisher eventos, Clock relogio) {
        this.jdbc = jdbc;
        this.eventos = eventos;
        this.relogio = relogio;
    }

    @Transactional
    Resultado cancelar(long produtorId, long eventoId, String motivo) {
        var agora = relogio.instant().atOffset(ZoneOffset.UTC);
        // Espera as compras em andamento (que travam o evento em modo compartilhado) e impede as novas.
        int mudou = jdbc.sql("""
                update evento set situacao = 'CANCELADO', cancelado_em = :agora, motivo_cancelamento = :motivo
                 where id = :evento and produtor_id = :produtor and situacao = 'PUBLICADO'
                """)
                .param("agora", agora).param("motivo", motivo.strip())
                .param("evento", eventoId).param("produtor", produtorId)
                .update();
        if (mudou == 0) {
            throw new NegocioException(HttpStatus.CONFLICT, "JA_CANCELADO", "Este evento já foi cancelado.");
        }

        List<UUID> estornar = jdbc.sql("""
                update pedido set situacao = 'ESTORNO_PENDENTE', atualizado_em = :agora,
                       motivo = 'Evento cancelado pelo produtor; o valor será estornado.'
                 where evento_id = :evento and situacao = 'CONFIRMADO' and valor_centavos > 0
                returning id
                """)
                .param("agora", agora).param("evento", eventoId).query(UUID.class).list();

        // Gratuitos confirmados e reservas ainda sem pagamento. Se um pagamento dessas reservas
        // for aprovado depois, o pedido vai para ESTORNO_PENDENTE (ver PedidoServico.confirmarPagamento).
        List<UUID> cancelados = jdbc.sql("""
                update pedido set situacao = 'CANCELADO', atualizado_em = :agora,
                       motivo = 'Evento cancelado pelo produtor.'
                 where evento_id = :evento and situacao in ('CONFIRMADO', 'AGUARDANDO_PAGAMENTO')
                returning id
                """)
                .param("agora", agora).param("evento", eventoId).query(UUID.class).list();

        jdbc.sql("""
                update ingresso set situacao = 'CANCELADO'
                 where situacao = 'VALIDO' and pedido_id in (select id from pedido where evento_id = :evento)
                """)
                .param("evento", eventoId).update();

        estornar.forEach(id -> eventos.publishEvent(new PedidoAtualizado(id)));
        cancelados.forEach(id -> eventos.publishEvent(new PedidoAtualizado(id)));
        return new Resultado(estornar.size(), cancelados.size());
    }
}
