package dev.ingressos.produtor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import dev.ingressos.Fixtures;
import dev.ingressos.TesteIntegracao;
import dev.ingressos.ingressos.IngressoServico;
import dev.ingressos.pedidos.CriarPedido;
import dev.ingressos.pedidos.PedidoServico;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

/** Testes pela cadeia REAL de segurança (sem desligar filtros). */
@TesteIntegracao
class PainelIT {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired Fixtures fixtures;
    @Autowired PedidoServico pedidos;
    @Autowired IngressoServico ingressos;
    @Autowired CheckinServico checkins;
    @Autowired JwtEncoder encoder;

    private String tokenDemo() throws Exception {
        String corpo = mvc.perform(post("/api/auth/demo-produtor")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(corpo).path("token").asString();
    }

    private String tokenDoProdutor(long produtorId) {
        var claims = JwtClaimsSet.builder().subject("produtor:" + produtorId).claim("produtor_id", produtorId)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600)).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private String ingressoEmitido(Fixtures.Cenario cenario) {
        var pedido = pedidos.criar(new CriarPedido(cenario.tipoId(), 1, "Joana Portaria", "joana@ex.com"), null);
        return ingressos.doPedido(pedido.id()).getFirst().codigo();
    }

    @Test
    void painelExigeLogin() throws Exception {
        mvc.perform(get("/api/produtor/resumo")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/produtor/resumo").header("Authorization", "Bearer token.invalido.x"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginDemoDaAcessoAoResumoDoProdutor() throws Exception {
        mvc.perform(get("/api/produtor/resumo").header("Authorization", "Bearer " + tokenDemo()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.produtor").value("Coletivo Byte Nordeste"))
                .andExpect(jsonPath("$.eventos[0].capacidade").isNumber());
    }

    @Test
    void checkinLiberaUmaVezEDepoisAvisaQueJaEntrou() throws Exception {
        var cenario = fixtures.evento(5, new int[] {0, 10});
        String codigo = ingressoEmitido(cenario);
        String token = tokenDemo();
        String url = "/api/produtor/eventos/" + cenario.eventoId() + "/checkin";

        mvc.perform(post(url).header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"" + codigo.toLowerCase() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("LIBERADO"))
                .andExpect(jsonPath("$.titular").value("Joana Portaria"));
        mvc.perform(post(url).header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"" + codigo + "\"}"))
                .andExpect(jsonPath("$.resultado").value("JA_UTILIZADO"));
        mvc.perform(post(url).header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"ING-NAOEXISTE\"}"))
                .andExpect(jsonPath("$.resultado").value("NAO_ENCONTRADO"));
    }

    @Test
    void doisCelularesLendoOMesmoQrSoLiberamUmaEntrada() throws Exception {
        var cenario = fixtures.evento(5, new int[] {0, 10});
        String codigo = ingressoEmitido(cenario);
        var largada = new CountDownLatch(1);
        List<Future<CheckinServico.Resultado>> leituras = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 8; i++) {
                leituras.add(pool.submit(() -> {
                    largada.await();
                    return checkins.registrar(1L, cenario.eventoId(), codigo).resultado();
                }));
            }
            largada.countDown();
            long liberados = 0;
            for (var l : leituras) {
                if (l.get() == CheckinServico.Resultado.LIBERADO) {
                    liberados++;
                }
            }
            assertThat(liberados).isEqualTo(1);
        }
    }

    @Test
    void produtorNaoVeEventoDeOutroProdutor() throws Exception {
        var cenario = fixtures.evento(5, new int[] {0, 10}); // pertence ao produtor 1
        mvc.perform(get("/api/produtor/eventos/" + cenario.eventoId())
                        .header("Authorization", "Bearer " + tokenDoProdutor(2)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/produtor/eventos/" + cenario.eventoId() + "/checkin")
                        .header("Authorization", "Bearer " + tokenDoProdutor(2))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"codigo\":\"ING-X\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void escritaSemTokenEhBloqueadaPelaCadeiaDeSeguranca() throws Exception {
        mvc.perform(post("/api/produtor/eventos/1/checkin").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"ING-X\"}"))
                .andExpect(status().isUnauthorized());
    }
}
