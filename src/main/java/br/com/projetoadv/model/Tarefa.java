package br.com.projetoadv.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;
import lombok.Getter;
import lombok.Setter;

/** Demanda enviada de um usuario para outro. */
@Getter
@Entity
public class Tarefa {

    public enum Status { PENDENTE, EM_ANDAMENTO, CONCLUIDA }
    public enum Prioridade { BAIXA, MEDIA, ALTA }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    @Setter private String titulo;

    @Column(length = 4000)
    @Setter private String descricao;

    @ManyToOne(fetch = FetchType.LAZY)
    private Usuario criadoPor;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @Setter private Usuario atribuidoA;

    @ManyToOne(fetch = FetchType.LAZY)
    @Setter private Processo processo;

    @ManyToOne(fetch = FetchType.LAZY)
    @Setter private Cliente cliente;

    /** Data de inicio do trabalho. */
    @Setter private LocalDate dataInicio;

    /** Prazo final interno (meta do escritorio). */
    @Setter private LocalDate prazo;

    /** Prazo fatal: limite legal, nao pode ser ultrapassado. */
    @Setter private LocalDate prazoFatal;

    /** Modelo usado (ex.: "Contestação"), apenas informativo. */
    @Column(length = 80)
    @Setter private String modelo;

    /** Demais colaboradores envolvidos (alem do responsavel). */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "tarefa_participante",
            joinColumns = @JoinColumn(name = "tarefa_id"),
            inverseJoinColumns = @JoinColumn(name = "usuario_id"))
    private Set<Usuario> participantes = new LinkedHashSet<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Setter private Prioridade prioridade = Prioridade.MEDIA;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Setter private Status status = Status.PENDENTE;

    @Column(nullable = false, updatable = false)
    private LocalDateTime criadaEm = LocalDateTime.now();
    private LocalDateTime concluidaEm;

    protected Tarefa() {}

    public Tarefa(String titulo, Usuario criadoPor, Usuario atribuidoA, LocalDate prazo, Prioridade prioridade) {
        this.titulo = titulo;
        this.criadoPor = criadoPor;
        this.atribuidoA = atribuidoA;
        this.prazo = prazo;
        this.prioridade = prioridade;
    }

    public void concluir() {
        this.status = Status.CONCLUIDA;
        this.concluidaEm = LocalDateTime.now();
    }

    /** Muda o status, registrando/limpando a data de conclusao. */
    public void mudarStatus(Status novo) {
        if (novo == Status.CONCLUIDA) concluir();
        else { this.status = novo; this.concluidaEm = null; }
    }

    /** Responsavel, criador ou participante. */
    public boolean envolve(Usuario u) {
        if (u == null) return false;
        return u.getId().equals(atribuidoA.getId())
                || (criadoPor != null && u.getId().equals(criadoPor.getId()))
                || participantes.stream().anyMatch(p -> p.getId().equals(u.getId()));
    }
}
