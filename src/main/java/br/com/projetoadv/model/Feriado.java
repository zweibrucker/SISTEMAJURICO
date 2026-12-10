package br.com.projetoadv.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

/**
 * Feriado local (estadual/municipal) ou suspensao de expediente cadastrada pelo gestor.
 * Pode ser um dia so (ate vazio) ou um periodo. Os feriados nacionais sao calculados.
 */
@Getter @Setter
@Entity
public class Feriado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate data;

    /** Ultimo dia do periodo (vazio = so o dia "data"). */
    private LocalDate ate;

    @Column(nullable = false, length = 200)
    private String descricao;

    /** Ultimo dia efetivo do feriado/periodo. */
    public LocalDate fim() {
        return ate == null ? data : ate;
    }
}
