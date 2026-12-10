package br.com.projetoadv.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Item de checklist dentro de uma tarefa. */
@Getter @Setter
@Entity
public class SubTarefa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Tarefa tarefa;

    @Column(nullable = false, length = 200)
    private String titulo;

    private boolean concluida;

    private int ordem;

    protected SubTarefa() {}

    public SubTarefa(Tarefa tarefa, String titulo, int ordem) {
        this.tarefa = tarefa;
        this.titulo = titulo;
        this.ordem = ordem;
    }
}
