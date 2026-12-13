package dev.ingressos.pedidos;

import java.net.URI;
import java.util.UUID;

import dev.ingressos.comum.NegocioException;
import dev.ingressos.pagamentos.PagamentoServico;
import jakarta.validation.Valid;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/pedidos")
class PedidoController {

    record PedidoCriado(UUID id, String codigo, String token, SituacaoPedido situacao) {
    }

    private final PedidoServico servico;
    private final PagamentoServico pagamentos;
    private final PedidoConsulta consulta;
    private final PedidoSse sse;

    PedidoController(PedidoServico servico, PagamentoServico pagamentos, PedidoConsulta consulta, PedidoSse sse) {
        this.servico = servico;
        this.pagamentos = pagamentos;
        this.consulta = consulta;
        this.sse = sse;
    }

    /**
     * Cria o pedido e, se for pago, pede o pagamento ao gateway (fora da transação do pedido).
     * O frontend manda Idempotency-Key: dois cliques em "Pagar" geram um pedido só.
     */
    @PostMapping
    ResponseEntity<PedidoCriado> criar(@Valid @RequestBody CriarPedido cmd,
                                       @RequestHeader(value = "Idempotency-Key", required = false) String chave) {
        if (chave != null && (chave.isBlank() || chave.length() > 80)) {
            throw new NegocioException(org.springframework.http.HttpStatus.BAD_REQUEST, "IDEMPOTENCIA_INVALIDA",
                    "Idempotency-Key deve ter entre 1 e 80 caracteres.");
        }
        Pedido pedido;
        try {
            pedido = servico.criar(cmd, chave);
        } catch (DuplicateKeyException corrida) {
            // Dois cliques simultâneos com a mesma chave: o segundo perdeu a corrida e devolve o do primeiro
            pedido = servico.buscarPorChave(chave).orElseThrow(() -> corrida);
        }
        if (pedido.situacao() == SituacaoPedido.AGUARDANDO_PAGAMENTO && pedido.pagamentoId() == null) {
            pagamentos.iniciar(pedido.id());
        }
        return ResponseEntity.created(URI.create("/api/pedidos/" + pedido.id()))
                .body(new PedidoCriado(pedido.id(), pedido.codigo(), pedido.tokenAcesso(), pedido.situacao()));
    }

    @GetMapping("/{id}")
    PedidoVisao ver(@PathVariable UUID id,
                    @RequestHeader(value = "X-Token-Pedido", required = false) String tokenCabecalho,
                    @RequestParam(value = "token", required = false) String tokenQuery) {
        return visaoOu404(id, tokenCabecalho != null ? tokenCabecalho : tokenQuery);
    }

    /** EventSource do navegador não manda cabeçalhos, por isso o token vem na query. */
    @GetMapping(path = "/{id}/eventos", produces = "text/event-stream")
    SseEmitter acompanhar(@PathVariable UUID id, @RequestParam("token") String token) {
        return sse.assinar(id, visaoOu404(id, token));
    }

    private PedidoVisao visaoOu404(UUID id, String token) {
        return consulta.visaoComToken(id, token)
                .orElseThrow(() -> NegocioException.naoEncontrado("Pedido não encontrado."));
    }
}
