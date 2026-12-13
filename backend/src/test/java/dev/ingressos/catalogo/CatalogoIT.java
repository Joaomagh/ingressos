package dev.ingressos.catalogo;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.ingressos.TesteIntegracao;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

@TesteIntegracao
class CatalogoIT {

    @Autowired
    MockMvc mvc;

    @Test
    void vitrineListaEventosPublicadosSemAutenticacao() throws Exception {
        mvc.perform(get("/api/eventos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(6))))
                .andExpect(jsonPath("$[*].slug", hasItem("meetup-java-e-cafe-12")));
    }

    @Test
    void eventoGratuitoApareceComoGratuito() throws Exception {
        mvc.perform(get("/api/eventos"))
                .andExpect(jsonPath("$[?(@.slug == 'meetup-java-e-cafe-12')].gratuito").value(true));
    }

    @Test
    void detalheMostraLoteVigenteDepoisDaViradaDeLote() throws Exception {
        // O 1º lote do workshop está esgotado: o vigente é o 2º lote
        mvc.perform(get("/api/eventos/workshop-spring-boot-do-zero-ao-deploy"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ingressos[0].loteVigente.nome").value("2º lote"))
                .andExpect(jsonPath("$.ingressos[0].loteVigente.precoCentavos").value(14900))
                .andExpect(jsonPath("$.ingressos[0].esgotado").value(false));
    }

    @Test
    void detalheTrazAgenda() throws Exception {
        mvc.perform(get("/api/eventos/conferencia-arquitetura-em-producao"))
                .andExpect(jsonPath("$.agenda", hasSize(6)))
                .andExpect(jsonPath("$.ingressos[0].loteVigente.nome").value("1º lote"));
    }

    @Test
    void eventoInexistenteDevolve404ComProblemDetail() throws Exception {
        mvc.perform(get("/api/eventos/nao-existe"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("NAO_ENCONTRADO"));
    }

    @Test
    void rotaForaDaListaExigeAutenticacao() throws Exception {
        mvc.perform(get("/api/produtor/resumo"))
                .andExpect(status().isUnauthorized());
    }
}
