package dev.ingressos.comum;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class TratadorDeErros {

    @ExceptionHandler(NegocioException.class)
    ProblemDetail negocio(NegocioException e) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(e.status(), e.getMessage());
        problema.setTitle(e.codigo());
        problema.setProperty("codigo", e.codigo());
        return problema;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validacao(MethodArgumentNotValidException e) {
        Map<String, String> campos = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors()
                .forEach(erro -> campos.putIfAbsent(erro.getField(), erro.getDefaultMessage()));
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Confira os campos destacados.");
        problema.setTitle("VALIDACAO");
        problema.setProperty("codigo", "VALIDACAO");
        problema.setProperty("campos", campos);
        return problema;
    }
}
