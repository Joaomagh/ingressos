package dev.ingressos.pedidos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import dev.ingressos.Fixtures;
import dev.ingressos.TesteIntegracao;
import dev.ingressos.comum.NegocioException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@TesteIntegracao
class PedidoIT {

    @Autowired MockMvc mvc;
    @Autowired Fixtures fixtures;
    @Autowired PedidoServico servico;
    @Autowired ObjectMapper json;

    private String corpo(long tipoId, int quantidade) {
        return """
                {"tipoIngressoId": %d, "quantidade": %d, "compradorNome": "Maria Teste", "compradorEmail": "Maria@Exemplo.com"}
                """.formatted(tipoId, quantidade);
    }

    private JsonNode criar(long tipoId, int quantidade, String chave) throws Exception {
        var req = post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(corpo(tipoId, quantidade));
        if (chave != null) {
            req = req.header("Idempotency-Key", chave);
        }
        String resposta = mvc.perform(req).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(resposta);
    }

    @Test
    void pedidoGratuitoConfirmaNaHoraEEmiteIngressos() throws Exception {
        var cenario = fixtures.evento(5, new int[] {0, 10});

        JsonNode criado = criar(cenario.tipoId(), 2, null);

        assertThat(criado.path("situacao").asString()).isEqualTo("CONFIRMADO");
        UUID id = UUID.fromString(criado.path("id").asString());
        mvc.perform(get("/api/pedidos/" + id).header("X-Token-Pedido", criado.path("token").asString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ingressos.length()").value(2))
                .andExpect(jsonPath("$.compradorEmail").value("maria@exemplo.com"));
        assertThat(fixtures.ocupados(cenario.lotes()[0])).isEqualTo(2);
    }

    @Test
    void semTokenOuComTokenErradoOPedidoNaoExiste() throws Exception {
        var cenario = fixtures.evento(5, new int[] {0, 10});
        JsonNode criado = criar(cenario.tipoId(), 1, null);
        String id = criado.path("id").asString();

        mvc.perform(get("/api/pedidos/" + id)).andExpect(status().isNotFound());
        mvc.perform(get("/api/pedidos/" + id).param("token", "token-errado")).andExpect(status().isNotFound());
    }

    @Test
    void doisCliquesComAMesmaChaveGeramUmPedidoSo() throws Exception {
        var cenario = fixtures.evento(5, new int[] {5000, 10});
        String chave = UUID.randomUUID().toString();

        JsonNode primeiro = criar(cenario.tipoId(), 2, chave);
        JsonNode segundo = criar(cenario.tipoId(), 2, chave);

        assertThat(segundo.path("id").asString()).isEqualTo(primeiro.path("id").asString());
        assertThat(fixtures.ocupados(cenario.lotes()[0])).isEqualTo(2);
    }

    @Test
    void ultimoIngressoDisputadoNuncaVendeAcimaDaCapacidade() throws Exception {
        var cenario = fixtures.evento(1, new int[] {0, 5});
        int compradores = 40;
        var largada = new CountDownLatch(1);
        List<Future<Boolean>> resultados = new ArrayList<>();

        try (ExecutorService pool = Executors.newFixedThreadPool(compradores)) {
            for (int i = 0; i < compradores; i++) {
                int n = i;
                resultados.add(pool.submit(() -> {
                    largada.await();
                    try {
                        servico.criar(new CriarPedido(cenario.tipoId(), 1, "Comprador " + n, "c" + n + "@ex.com"), null);
                        return true;
                    } catch (NegocioException e) {
                        assertThat(e.codigo()).isEqualTo("ESGOTADO");
                        return false;
                    }
                }));
            }
            largada.countDown();
            int vendidos = 0;
            for (var r : resultados) {
                if (r.get()) {
                    vendidos++;
                }
            }
            assertThat(vendidos).isEqualTo(5);
        }
        assertThat(fixtures.ocupados(cenario.lotes()[0])).isEqualTo(5);
    }

    @Test
    void quandoOLoteEsgotaOPedidoViraParaOProximoLote() throws Exception {
        var cenario = fixtures.evento(5, new int[] {1000, 2}, new int[] {2000, 10});

        var primeiro = servico.criar(new CriarPedido(cenario.tipoId(), 2, "A", "a@ex.com"), null);
        var segundo = servico.criar(new CriarPedido(cenario.tipoId(), 1, "B", "b@ex.com"), null);

        assertThat(primeiro.loteId()).isEqualTo(cenario.lotes()[0]);
        assertThat(primeiro.valorCentavos()).isEqualTo(2000);
        assertThat(segundo.loteId()).isEqualTo(cenario.lotes()[1]);
        assertThat(segundo.valorCentavos()).isEqualTo(2000);
    }

    @Test
    void quantidadeAcimaDoLimiteEhRecusada() throws Exception {
        var cenario = fixtures.evento(2, new int[] {0, 10});
        mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(corpo(cenario.tipoId(), 3)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo").value("LIMITE_POR_PEDIDO"));
    }

    @Test
    void camposInvalidosDevolvem400ComOsCampos() throws Exception {
        mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipoIngressoId\": 1, \"quantidade\": 1, \"compradorNome\": \"\", \"compradorEmail\": \"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.compradorNome").exists())
                .andExpect(jsonPath("$.campos.compradorEmail").exists());
    }
}
