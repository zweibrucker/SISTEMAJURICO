package br.com.projetoadv.config;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Erros da API com a mensagem que aparece para o usuario (o ErroHandler devolve {"erro": "..."}).
 * Uso: {@code throw Erro.invalido("CPF inválido.");}
 */
public final class Erro {

    private Erro() {}

    /** 400: dado enviado errado. */
    public static ResponseStatusException invalido(String mensagem) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensagem);
    }

    /** 404: registro nao existe. */
    public static ResponseStatusException naoEncontrado(String mensagem) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, mensagem);
    }

    /** 403: a pessoa nao tem permissao. */
    public static ResponseStatusException proibido(String mensagem) {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, mensagem);
    }

    /** 409: conflito com o que ja existe (duplicado, choque de horario, registros vinculados). */
    public static ResponseStatusException conflito(String mensagem) {
        return new ResponseStatusException(HttpStatus.CONFLICT, mensagem);
    }
}
