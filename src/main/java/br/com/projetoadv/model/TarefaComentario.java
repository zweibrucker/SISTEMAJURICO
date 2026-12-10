package br.com.projetoadv.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;

/** Mensagem no "chat" de uma tarefa. */
@Getter
@Entity
public class TarefaComentario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Tarefa tarefa;

    @ManyToOne(fetch = FetchType.LAZY)
    private Usuario autor;

    @Column(nullable = false, length = 4000)
    private String texto;

    @Column(nullable = false, updatable = false)
    private LocalDateTime criadoEm = LocalDateTime.now();

    protected TarefaComentario() {}

    public TarefaComentario(Tarefa tarefa, Usuario autor, String texto) {
        this.tarefa = tarefa;
        this.autor = autor;
        this.texto = texto;
    }
}
