package dev.ingressos.pedidos;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CriarPedido(
        @NotNull(message = "Escolha um ingresso.") Long tipoIngressoId,
        @NotNull @Min(value = 1, message = "Mínimo de 1 ingresso.") @Max(value = 10, message = "Máximo de 10 ingressos.") Integer quantidade,
        @NotBlank(message = "Informe seu nome.") @Size(max = 120, message = "Nome muito longo.") String compradorNome,
        @NotBlank(message = "Informe seu e-mail.") @Email(message = "E-mail inválido.") @Size(max = 160) String compradorEmail) {
}
