package dev.ingressos.produtor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import dev.ingressos.TesteIntegracao;
import dev.ingressos.pedidos.CriarPedido;
import dev.ingressos.pedidos.PedidoServico;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

@TesteIntegracao
class CriarEventoIT {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcClient jdbc;
    @Autowired PedidoServico pedidos;

    private String token() throws Exception {
        String corpo = mvc.perform(post("/api/auth/demo-produtor")).andReturn().getResponse().getContentAsString();
        return json.readTree(corpo).path("token").asString();
    }

    private static Map<String, Object> evento(String titulo, Object tipos) {
        Instant inicio = Instant.now().plus(Duration.ofDays(20)).truncatedTo(ChronoUnit.HOURS);
        return Map.ofEntries(
                Map.entry("titulo", titulo), Map.entry("resumo", "Uma noite de palestras curtas."),
                Map.entry("descricao", "Descrição completa do evento."), Map.entry("categoria", "Meetup"),
                Map.entry("formato", "PRESENCIAL"), Map.entry("localNome", "Auditório fictício"),
                Map.entry("cidade", "Fortaleza"), Map.entry("uf", "CE"),
                Map.entry("inicio", inicio.toString()), Map.entry("fim", inicio.plus(Duration.ofHours(3)).toString()),
                Map.entry("atividades", List.of(Map.of("inicio", inicio.toString(), "titulo", "Abertura"))),
                Map.entry("tipos", tipos));
    }

    private static Object tipoComDoisLotes() {
        return List.of(Map.of("nome", "Inscrição", "limitePorPedido", 2, "lotes", List.of(
                Map.of("nome", "1º lote", "precoCentavos", 5000, "quantidade", 2),
                Map.of("nome", "2º lote", "precoCentavos", 8000, "quantidade", 10))));
    }

    @Test
    void produtorCriaEventoQueApareceNaVitrineEVendeNaOrdemDosLotes() throws Exception {
        String resposta = mvc.perform(post("/api/produtor/eventos").header("Authorization", "Bearer " + token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(evento("Café & Código: Edição #3", tipoComDoisLotes()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value("cafe-codigo-edicao-3"))
                .andReturn().getResponse().getContentAsString();
        long eventoId = json.readTree(resposta).path("id").asLong();

        mvc.perform(get("/api/eventos/cafe-codigo-edicao-3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agenda.length()").value(1))
                .andExpect(jsonPath("$.ingressos[0].loteVigente.precoCentavos").value(5000));

        long tipoId = jdbc.sql("select id from tipo_ingresso where evento_id = :e").param("e", eventoId).query(Long.class).single();
        pedidos.criar(new CriarPedido(tipoId, 2, "Ana", "ana@ex.com"), null);
        mvc.perform(get("/api/eventos/cafe-codigo-edicao-3"))
                .andExpect(jsonPath("$.ingressos[0].loteVigente.precoCentavos").value(8000));

        // O evento novo entra no painel do produtor.
        mvc.perform(get("/api/produtor/resumo").header("Authorization", "Bearer " + token()))
                .andExpect(jsonPath("$.eventos[?(@.id == " + eventoId + ")].capacidade").value(12));
    }

    @Test
    void tituloRepetidoGanhaSlugNumerado() throws Exception {
        String token = token();
        for (String esperado : List.of("noite-de-lightning-talks", "noite-de-lightning-talks-2")) {
            mvc.perform(post("/api/produtor/eventos").header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(evento("Noite de Lightning Talks", tipoComDoisLotes()))))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.slug").value(esperado));
        }
    }

    @Test
    void validaCamposEDatas() throws Exception {
        var semIngresso = new java.util.HashMap<>(evento("Evento sem ingresso", List.of()));
        semIngresso.put("fim", semIngresso.get("inicio"));
        semIngresso.put("uf", "ceará");
        mvc.perform(post("/api/produtor/eventos").header("Authorization", "Bearer " + token())
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(semIngresso)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.tipos").value("Crie pelo menos um tipo de ingresso."))
                .andExpect(jsonPath("$.campos.uf").exists())
                .andExpect(jsonPath("$.campos.fimDepoisDoInicio").value("O fim precisa ser depois do início."));

        var passado = new java.util.HashMap<>(evento("Evento no passado", tipoComDoisLotes()));
        passado.put("inicio", Instant.now().minus(Duration.ofDays(1)).toString());
        passado.put("fim", Instant.now().toString());
        mvc.perform(post("/api/produtor/eventos").header("Authorization", "Bearer " + token())
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(passado)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo").value("DATA_INVALIDA"));
    }

    @Test
    void criarEventoExigeLogin() throws Exception {
        mvc.perform(post("/api/produtor/eventos").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(evento("Sem login", tipoComDoisLotes()))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void slugRemoveAcentosESimbolos() {
        assertThat(CriacaoEventoServico.slug("  Imersão: IA & Java — 2027!  ")).isEqualTo("imersao-ia-java-2027");
        assertThat(CriacaoEventoServico.slug("!!!")).isEqualTo("evento");
    }
}
