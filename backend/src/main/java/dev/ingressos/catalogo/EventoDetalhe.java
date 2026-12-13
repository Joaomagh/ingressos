package dev.ingressos.catalogo;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

public record EventoDetalhe(
        long id,
        String slug,
        String titulo,
        String resumo,
        String descricao,
        String categoria,
        Formato formato,
        String localNome,
        String cidade,
        String uf,
        Instant inicio,
        Instant fim,
        String produtor,
        boolean cancelado,
        List<Atividade> agenda,
        List<TipoIngresso> ingressos) {

    public record Atividade(Instant inicio, String titulo, String palestrante) {
    }

    /** Tipo de ingresso com o lote que está à venda agora (ou nenhum, se esgotado). */
    public record TipoIngresso(
            long id,
            String nome,
            String descricao,
            int limitePorPedido,
            LoteVigente loteVigente) {

        @JsonProperty("esgotado")
        public boolean esgotado() {
            return loteVigente == null;
        }
    }

    public record LoteVigente(long id, String nome, int precoCentavos, int disponiveis, boolean ultimasVagas) {
    }
}
