package dev.ingressos.produtor;

import java.time.Instant;
import java.util.List;

import dev.ingressos.catalogo.Formato;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** O que o produtor preenche para publicar um evento. Os lotes vendem em ordem: o próximo abre quando o anterior esgota. */
public record NovoEvento(
        @NotBlank(message = "Dê um título ao evento.") @Size(min = 5, max = 160, message = "O título precisa ter de 5 a 160 caracteres.") String titulo,
        @NotBlank(message = "Escreva um resumo curto.") @Size(max = 300, message = "Resumo de até 300 caracteres.") String resumo,
        @NotBlank(message = "Descreva o evento.") @Size(max = 5000, message = "Descrição de até 5000 caracteres.") String descricao,
        @NotBlank(message = "Escolha a categoria.") @Size(max = 40) String categoria,
        @NotNull(message = "Escolha o formato.") Formato formato,
        @Size(max = 160, message = "Nome do local muito longo.") String localNome,
        @Size(max = 80, message = "Cidade muito longa.") String cidade,
        @Pattern(regexp = "^[A-Z]{2}$", message = "Use a sigla do estado, como CE.") String uf,
        @NotNull(message = "Informe quando começa.") Instant inicio,
        @NotNull(message = "Informe quando termina.") Instant fim,
        @Valid @Size(max = 20, message = "No máximo 20 atividades.") List<Atividade> atividades,
        @Valid @NotEmpty(message = "Crie pelo menos um tipo de ingresso.") @Size(max = 5, message = "No máximo 5 tipos de ingresso.") List<Tipo> tipos) {

    public record Atividade(@NotNull(message = "Informe o horário.") Instant inicio,
                            @NotBlank(message = "Dê um título à atividade.") @Size(max = 160) String titulo,
                            @Size(max = 120) String palestrante) {
    }

    public record Tipo(@NotBlank(message = "Dê um nome ao ingresso.") @Size(max = 80) String nome,
                       @Size(max = 300) String descricao,
                       @NotNull @Min(value = 1, message = "Mínimo de 1 por pedido.") @Max(value = 10, message = "Máximo de 10 por pedido.") Integer limitePorPedido,
                       @Valid @NotEmpty(message = "Crie pelo menos um lote.") @Size(max = 5, message = "No máximo 5 lotes.") List<Lote> lotes) {
    }

    public record Lote(@NotBlank(message = "Dê um nome ao lote.") @Size(max = 60) String nome,
                       @NotNull @Min(value = 0, message = "O preço não pode ser negativo.") @Max(value = 10_000_000, message = "Preço máximo de R$ 100.000.") Integer precoCentavos,
                       @NotNull @Min(value = 1, message = "Pelo menos 1 vaga.") @Max(value = 100_000, message = "Máximo de 100.000 vagas.") Integer quantidade) {
    }

    @AssertTrue(message = "O fim precisa ser depois do início.")
    boolean isFimDepoisDoInicio() {
        return inicio == null || fim == null || fim.isAfter(inicio);
    }

    @AssertTrue(message = "Eventos presenciais e híbridos precisam de cidade e UF.")
    boolean isLocalInformado() {
        return formato == null || formato == Formato.ONLINE
                || (cidade != null && !cidade.isBlank() && uf != null && !uf.isBlank());
    }
}
