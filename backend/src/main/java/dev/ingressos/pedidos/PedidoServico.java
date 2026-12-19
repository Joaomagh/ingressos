package dev.ingressos.pedidos;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import dev.ingressos.comum.Codigos;
import dev.ingressos.comum.IngressosProperties;
import dev.ingressos.comum.NegocioException;
import dev.ingressos.ingressos.IngressoServico;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PedidoServico {

    private final PedidoRepositorio pedidos;
    private final LoteRepositorio lotes;
    private final IngressoServico ingressos;
    private final ApplicationEventPublisher eventos;
    private final IngressosProperties propriedades;
    private final Clock relogio;

    PedidoServico(PedidoRepositorio pedidos, LoteRepositorio lotes, IngressoServico ingressos,
                  ApplicationEventPublisher eventos, IngressosProperties propriedades, Clock relogio) {
        this.pedidos = pedidos;
        this.lotes = lotes;
        this.ingressos = ingressos;
        this.eventos = eventos;
        this.propriedades = propriedades;
        this.relogio = relogio;
    }

    /**
     * Cria o pedido e ocupa as vagas na mesma transação. O lote vigente é decidido aqui dentro:
     * se o lote da vez esgotar no meio da disputa, o pedido cai no próximo lote (virada de lote).
     */
    @Transactional
    public Pedido criar(CriarPedido cmd, String chaveIdempotencia) {
        if (chaveIdempotencia != null) {
            Optional<Pedido> existente = pedidos.buscarPorChave(chaveIdempotencia);
            if (existente.isPresent()) {
                return existente.get();
            }
        }
        Instant agora = relogio.instant();
        var tipo = lotes.tipoParaVenda(cmd.tipoIngressoId(), agora)
                .orElseThrow(() -> NegocioException.naoEncontrado("Ingresso não encontrado."));
        if (!tipo.eventoAberto()) {
            throw new NegocioException(HttpStatus.CONFLICT, "VENDAS_ENCERRADAS", "As vendas deste evento estão encerradas.");
        }
        if (cmd.quantidade() > tipo.limitePorPedido()) {
            throw new NegocioException(HttpStatus.UNPROCESSABLE_CONTENT, "LIMITE_POR_PEDIDO",
                    "Este ingresso permite até " + tipo.limitePorPedido() + " por pedido.");
        }

        LoteRepositorio.LoteCandidato escolhido = null;
        for (var candidato : lotes.lotesEmVenda(tipo.tipoId(), agora)) {
            if (lotes.ocupar(candidato.id(), cmd.quantidade())) {
                escolhido = candidato;
                break;
            }
        }
        if (escolhido == null) {
            throw new NegocioException(HttpStatus.CONFLICT, "ESGOTADO",
                    "Não há vagas suficientes para essa quantidade. Tente menos ingressos ou outro tipo.");
        }

        int valor = escolhido.precoCentavos() * cmd.quantidade();
        boolean gratuito = valor == 0;
        Pedido pedido = new Pedido(
                UUID.randomUUID(), Codigos.codigoPedido(), Codigos.token(), tipo.eventoId(), escolhido.id(),
                cmd.quantidade(), valor, cmd.compradorNome().strip(), cmd.compradorEmail().strip().toLowerCase(),
                gratuito ? SituacaoPedido.CONFIRMADO : SituacaoPedido.AGUARDANDO_PAGAMENTO,
                gratuito ? null : agora.plus(propriedades.prazoReserva()),
                null, null, agora);
        pedidos.inserir(pedido, chaveIdempotencia);
        if (gratuito) {
            ingressos.emitir(pedido.id(), pedido.quantidade(), pedido.compradorNome());
        }
        eventos.publishEvent(new PedidoAtualizado(pedido.id()));
        return pedido;
    }

    public Optional<Pedido> buscarPorChave(String chave) {
        return pedidos.buscarPorChave(chave);
    }

    /** Prazo venceu sem pagamento: devolve a vaga. Seguro contra corrida com o webhook. */
    @Transactional
    public boolean expirar(UUID pedidoId) {
        Pedido pedido = pedidos.buscar(pedidoId).orElseThrow();
        boolean mudou = pedidos.transicionar(pedidoId, SituacaoPedido.AGUARDANDO_PAGAMENTO, SituacaoPedido.EXPIRADO,
                "Prazo de pagamento encerrado.", relogio.instant());
        if (mudou) {
            lotes.devolver(pedido.loteId(), pedido.quantidade());
            eventos.publishEvent(new PedidoAtualizado(pedidoId));
        }
        return mudou;
    }

    /** Pagamento aprovado. Se o pedido já expirou, a vaga pode ter sido vendida: estorna em vez de honrar. */
    @Transactional
    public boolean confirmarPagamento(UUID pedidoId) {
        Instant agora = relogio.instant();
        Pedido pedido = pedidos.buscar(pedidoId).orElseThrow();
        if (pedidos.transicionar(pedidoId, SituacaoPedido.AGUARDANDO_PAGAMENTO, SituacaoPedido.CONFIRMADO, null, agora)) {
            ingressos.emitir(pedidoId, pedido.quantidade(), pedido.compradorNome());
            eventos.publishEvent(new PedidoAtualizado(pedidoId));
            return true;
        }
        boolean compensar = pedidos.transicionar(pedidoId, SituacaoPedido.EXPIRADO, SituacaoPedido.ESTORNO_PENDENTE,
                "Pagamento aprovado depois do prazo; valor será estornado.", agora)
                || pedidos.transicionar(pedidoId, SituacaoPedido.RECUSADO, SituacaoPedido.ESTORNO_PENDENTE,
                "Pagamento aprovado depois de recusado; valor será estornado.", agora)
                || pedidos.transicionar(pedidoId, SituacaoPedido.CANCELADO, SituacaoPedido.ESTORNO_PENDENTE,
                "Pagamento aprovado depois do cancelamento do evento; valor será estornado.", agora);
        if (compensar) {
            eventos.publishEvent(new PedidoAtualizado(pedidoId));
        }
        return false;
    }

    @Transactional
    public boolean recusarPagamento(UUID pedidoId) {
        Pedido pedido = pedidos.buscar(pedidoId).orElseThrow();
        if (pedidos.transicionar(pedidoId, SituacaoPedido.AGUARDANDO_PAGAMENTO, SituacaoPedido.RECUSADO,
                "Pagamento recusado pelo gateway.", relogio.instant())) {
            lotes.devolver(pedido.loteId(), pedido.quantidade());
            eventos.publishEvent(new PedidoAtualizado(pedidoId));
            return true;
        }
        return false;
    }

    @Transactional
    public boolean concluirEstorno(UUID pedidoId) {
        if (pedidos.transicionar(pedidoId, SituacaoPedido.ESTORNO_PENDENTE, SituacaoPedido.ESTORNADO,
                "Valor estornado.", relogio.instant())) {
            ingressos.cancelar(pedidoId);
            eventos.publishEvent(new PedidoAtualizado(pedidoId));
            return true;
        }
        return false;
    }
}
