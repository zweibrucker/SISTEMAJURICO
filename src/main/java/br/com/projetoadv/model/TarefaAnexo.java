package br.com.projetoadv.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;

/** Arquivo anexado a uma tarefa. O conteudo fica em disco (mesma pasta dos anexos de cliente). */
@Getter
@Entity
public class TarefaAnexo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Tarefa tarefa;

    @Column(nullable = false)
    private String nomeOriginal;

    @Column(nullable = false, unique = true)
    private String nomeArmazenado;

    private String tipoConteudo;
    private long tamanho;

    @ManyToOne(fetch = FetchType.LAZY)
    private Usuario enviadoPor;

    @Column(nullable = false, updatable = false)
    private LocalDateTime enviadoEm = LocalDateTime.now();

    protected TarefaAnexo() {}

    public TarefaAnexo(Tarefa tarefa, String nomeOriginal, String nomeArmazenado, String tipoConteudo, long tamanho, Usuario enviadoPor) {
        this.tarefa = tarefa;
        this.nomeOriginal = nomeOriginal;
        this.nomeArmazenado = nomeArmazenado;
        this.tipoConteudo = tipoConteudo;
        this.tamanho = tamanho;
        this.enviadoPor = enviadoPor;
    }
}
