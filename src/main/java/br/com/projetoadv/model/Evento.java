package br.com.projetoadv.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** Atividade da agenda (audiencia, reuniao, prazo, tarefa do dia...). */
@Getter @Setter
@Entity
public class Evento {

    public enum Tipo { AUDIENCIA, REUNIAO, PRAZO, DILIGENCIA, TAREFA, OUTRO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String titulo;

    @Column(length = 2000)
    private String descricao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Tipo tipo = Tipo.OUTRO;

    @Column(nullable = false)
    private LocalDateTime inicio;
    private LocalDateTime fim;
    private String local;

    /** Marcada como feita na agenda do dia. */
    private boolean concluido;

    @ManyToOne(fetch = FetchType.LAZY)
    private Usuario responsavel;

    @ManyToOne(fetch = FetchType.LAZY)
    private Processo processo;

    /** Cliente envolvido (ex.: "Reuniao com Joao"). Se houver processo, e o cliente do processo. */
    @ManyToOne(fetch = FetchType.LAZY)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    private Usuario criadoPor;

    protected Evento() {}

    public Evento(String titulo, Tipo tipo, LocalDateTime inicio, LocalDateTime fim, Usuario responsavel) {
        this.titulo = titulo;
        this.tipo = tipo;
        this.inicio = inicio;
        this.fim = fim;
        this.responsavel = responsavel;
    }
}
