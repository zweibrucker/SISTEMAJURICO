package br.com.projetoadv.config;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Padroniza erros da API como {"erro": "mensagem"} para o frontend exibir. */
@RestControllerAdvice
public class ErroHandler {

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Map<String, String>> status(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode())
                .body(Map.of("erro", e.getReason() == null ? "Erro" : e.getReason()));
    }

    /** Com varios campos invalidos, avisa o primeiro na ordem do formulario (a ordem do record). */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, String>> validacao(MethodArgumentNotValidException e) {
        Class<?> tipo = e.getParameter().getParameterType();
        List<String> ordem = tipo.isRecord()
                ? Arrays.stream(tipo.getRecordComponents()).map(RecordComponent::getName).toList() : List.of();
        String msg = e.getBindingResult().getFieldErrors().stream()
                .min(Comparator.comparingInt(f -> ordem.contains(f.getField()) ? ordem.indexOf(f.getField()) : ordem.size()))
                .map(FieldError::getDefaultMessage)
                .orElse("Dados inválidos.");
        return ResponseEntity.badRequest().body(Map.of("erro", msg));
    }

    /** JSON malformado, data/numero em formato errado ou opcao inexistente. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> ilegivel(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(Map.of("erro", "Dados inválidos: verifique datas, valores e opções."));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<Map<String, String>> arquivoGrande(MaxUploadSizeExceededException e) {
        return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE)
                .body(Map.of("erro", "Arquivo muito grande (máximo de 25 MB)."));
    }
}
