package dev.ingressos.produtor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import dev.ingressos.Fixtures;
import dev.ingressos.TesteIntegracao;
import dev.ingressos.pagamentos.GatewayFalso;
import dev.ingressos.pagamentos.PagamentoServico;
import dev.ingressos.pedidos.CriarPedido;
import dev.ingressos.pedidos.PedidoServico;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

@TesteIntegracao
@Import(GatewayFalso.Config.class)
class CancelarEventoIT {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired Fixtures fixtures;
    @Autowired JdbcClient jdbc;
    @Autowired PedidoServico pedidos;
    @Autowired PagamentoServico pagamentos;

    private String token() throws Exception {
        String corpo = mvc.perform(post("/api/auth/demo-produtor")).andReturn().getResponse().getContentAsString();
        return json.readTree(corpo).path("token").asString();
    }

    private ResultActions cancelar(long eventoId, String motivo) throws Exception {
        return mvc.perform(post("/api/produtor/eventos/" + eventoId + "/cancelar")
                .header("Authorization", "Bearer " + token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(java.util.Map.of("motivo", motivo))));
    }

    private UUID pedido(long tipoId) {
        UUID id = pedidos.criar(new CriarPedido(tipoId, 1, "Ana", "ana@ex.com"), null).id();
        pagamentos.iniciar(id);
        return id;
    }

    private UUID pedidoPagoEConfirmado(long tipoId) {
        UUID id = pedido(tipoId);
        pedidos.confirmarPagamento(id);
        return id;
    }

    private int ingressosValidos(UUID pedido) {
        return jdbc.sql("select count(*) from ingresso where pedido_id = :p and situacao = 'VALIDO'")
                .param("p", pedido).query(Integer.class).single();
    }

    @Test
    void cancelarEstornaOsPagosCancelaOsDemaisEFechaAsVendas() throws Exception {
        var pago = fixtures.evento(5, new int[] {5000, 20});
        UUID confirmado1 = pedidoPagoEConfirmado(pago.tipoId());
        UUID confirmado2 = pedidoPagoEConfirmado(pago.tipoId());
        UUID aguardando = pedido(pago.tipoId());
        UUID recusado = pedido(pago.tipoId());
        pedidos.recusarPagamento(recusado);

        cancelar(pago.eventoId(), "Palestrante principal ficou doente.")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estornosAgendados").value(2))
                .andExpect(jsonPath("$.pedidosCancelados").value(1));

        assertThat(fixtures.situacao(confirmado1)).isEqualTo("ESTORNO_PENDENTE");
        assertThat(fixtures.situacao(aguardando)).isEqualTo("CANCELADO");
        assertThat(fixtures.situacao(recusado)).isEqualTo("RECUSADO");
        assertThat(ingressosValidos(confirmado1)).isZero();

        // O job devolve o dinheiro de todos.
        pagamentos.processarEstornos();
        assertThat(fixtures.situacao(confirmado1)).isEqualTo("ESTORNADO");
        assertThat(fixtures.situacao(confirmado2)).isEqualTo("ESTORNADO");

        // Ninguém compra mais, e o painel mostra o andamento dos estornos.
        mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content("""
                        {"tipoIngressoId":%d,"quantidade":1,"compradorNome":"Bia","compradorEmail":"bia@ex.com"}
                        """.formatted(pago.tipoId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("VENDAS_ENCERRADAS"));
        mvc.perform(get("/api/produtor/eventos/" + pago.eventoId()).header("Authorization", "Bearer " + token()))
                .andExpect(jsonPath("$.evento.cancelado").value(true))
                .andExpect(jsonPath("$.evento.estornados").value(2))
                .andExpect(jsonPath("$.evento.estornosPendentes").value(0));
    }

    @Test
    void eventoGratuitoCancelaSemEstorno() throws Exception {
        var gratuito = fixtures.evento(5, new int[] {0, 20});
        UUID inscricao = pedidos.criar(new CriarPedido(gratuito.tipoId(), 2, "Caio", "caio@ex.com"), null).id();

        cancelar(gratuito.eventoId(), "Local indisponível.")
                .andExpect(jsonPath("$.estornosAgendados").value(0))
                .andExpect(jsonPath("$.pedidosCancelados").value(1));
        assertThat(fixtures.situacao(inscricao)).isEqualTo("CANCELADO");
        assertThat(ingressosValidos(inscricao)).isZero();
    }

    @Test
    void pagamentoAprovadoDepoisDoCancelamentoEhEstornado() throws Exception {
        var cenario = fixtures.evento(5, new int[] {5000, 20});
        UUID aguardando = pedido(cenario.tipoId());

        cancelar(cenario.eventoId(), "Evento adiado sem data.").andExpect(status().isOk());
        pedidos.confirmarPagamento(aguardando);

        assertThat(fixtures.situacao(aguardando)).isEqualTo("ESTORNO_PENDENTE");
        assertThat(ingressosValidos(aguardando)).isZero();
        pagamentos.processarEstornos();
        assertThat(fixtures.situacao(aguardando)).isEqualTo("ESTORNADO");
    }

    @Test
    void cancelarDuasVezesOuSemMotivoOuEventoDeOutroProdutor() throws Exception {
        var cenario = fixtures.evento(5, new int[] {5000, 20});
        cancelar(cenario.eventoId(), " ").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.motivo").exists());
        cancelar(cenario.eventoId(), "Motivo").andExpect(status().isOk());
        cancelar(cenario.eventoId(), "Motivo").andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("JA_CANCELADO"));

        long deOutro = jdbc.sql("select id from evento where produtor_id <> 1 limit 1").query(Long.class).single();
        cancelar(deOutro, "Motivo").andExpect(status().isNotFound());
    }
}
