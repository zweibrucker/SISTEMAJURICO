package br.com.projetoadv.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** Andamento de um processo, trazido do DataJud (CNJ). */
@Getter @Setter
@Entity
public class Movimentacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Processo processo;

    @Column(nullable = false)
    private LocalDateTime dataHora;

    /** Codigo do movimento na tabela unificada do CNJ. */
    private Integer codigo;

    @Column(nullable = false, length = 300)
    private String nome;

    @Column(length = 1000)
    private String complemento;

    private boolean lida;

    @Column(nullable = false, updatable = false)
    private LocalDateTime criadoEm = LocalDateTime.now();
}
