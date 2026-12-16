package dev.ingressos.produtor;

import java.util.List;

import dev.ingressos.comum.NegocioException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Painel do produtor. Toda rota daqui exige o JWT e só enxerga eventos do próprio produtor. */
@RestController
@RequestMapping("/api/produtor")
class PainelController {

    record Resumo(String produtor, List<PainelRepositorio.EventoPainel> eventos,
                  List<PainelRepositorio.PedidoRecente> pedidosRecentes) {
    }

    record DetalheEvento(PainelRepositorio.EventoPainel evento, List<PainelRepositorio.LotePainel> lotes,
                         List<PainelRepositorio.Participante> participantes) {
    }

    record Cancelamento(@NotBlank(message = "Conte aos participantes o motivo.") @Size(max = 300, message = "Motivo de até 300 caracteres.") String motivo) {
    }

    record LeituraQr(@NotBlank(message = "Leia ou digite o código.") String codigo) {
    }

    private final PainelRepositorio painel;
    private final CheckinServico checkins;
    private final CriacaoEventoServico criacao;
    private final CancelamentoServico cancelamento;

    PainelController(PainelRepositorio painel, CheckinServico checkins, CriacaoEventoServico criacao,
                     CancelamentoServico cancelamento) {
        this.cancelamento = cancelamento;
        this.painel = painel;
        this.checkins = checkins;
        this.criacao = criacao;
    }

    @PostMapping("/eventos")
    @ResponseStatus(HttpStatus.CREATED)
    CriacaoEventoServico.Criado criarEvento(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody NovoEvento novo) {
        return criacao.criar(produtorId(jwt), novo);
    }

    @GetMapping("/resumo")
    Resumo resumo(@AuthenticationPrincipal Jwt jwt) {
        long produtor = produtorId(jwt);
        return new Resumo(painel.nomeProdutor(produtor), painel.eventos(produtor), painel.pedidosRecentes(produtor, 12));
    }

    @GetMapping("/eventos/{eventoId}")
    DetalheEvento evento(@AuthenticationPrincipal Jwt jwt, @PathVariable long eventoId) {
        long produtor = produtorId(jwt);
        exigirDono(produtor, eventoId);
        var evento = painel.eventos(produtor).stream().filter(e -> e.id() == eventoId).findFirst().orElseThrow();
        return new DetalheEvento(evento, painel.lotes(eventoId), painel.participantes(eventoId));
    }

    @PostMapping("/eventos/{eventoId}/cancelar")
    CancelamentoServico.Resultado cancelar(@AuthenticationPrincipal Jwt jwt, @PathVariable long eventoId,
                                          @Valid @RequestBody Cancelamento pedido) {
        long produtor = produtorId(jwt);
        exigirDono(produtor, eventoId);
        return cancelamento.cancelar(produtor, eventoId, pedido.motivo());
    }

    @PostMapping("/eventos/{eventoId}/checkin")
    CheckinServico.Checkin checkin(@AuthenticationPrincipal Jwt jwt, @PathVariable long eventoId,
                                   @Valid @RequestBody LeituraQr leitura) {
        long produtor = produtorId(jwt);
        exigirDono(produtor, eventoId);
        return checkins.registrar(produtor, eventoId, leitura.codigo());
    }

    private void exigirDono(long produtor, long eventoId) {
        if (!painel.produtorDoEvento(eventoId).map(p -> p == produtor).orElse(false)) {
            throw NegocioException.naoEncontrado("Evento não encontrado.");
        }
    }

    private static long produtorId(Jwt jwt) {
        Object id = jwt.getClaim("produtor_id");
        return id instanceof Number n ? n.longValue() : Long.parseLong(String.valueOf(id));
    }
}
