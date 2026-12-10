package br.com.projetoadv.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;

/**
 * Registro do historico de alteracoes. Gravado automaticamente pela historico.Auditoria
 * (nunca e criado nem alterado pelas telas).
 */
@Getter
@Entity
public class Historico {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDateTime quando;

    /** Quem fez (vazio = o proprio sistema). Nome guardado a parte: vale mesmo se a pessoa for excluida. */
    private Long usuarioId;
    private String usuarioNome;

    /** CRIOU, ALTEROU ou EXCLUIU. */
    @Column(nullable = false, length = 20)
    private String acao;

    /** CLIENTE, PROCESSO, TAREFA, LANCAMENTO... */
    @Column(nullable = false, length = 30)
    private String entidade;
    private Long entidadeId;

    /** Ex.: "Cliente Maria Silva". */
    @Column(nullable = false, length = 500)
    private String descricao;

    /** Campos alterados, um por linha: "telefone: (11) 9999-0000 → (11) 98888-0000". */
    @Column(length = 4000)
    private String detalhes;

    private Long clienteId;
    private Long processoId;

    protected Historico() {}
}
