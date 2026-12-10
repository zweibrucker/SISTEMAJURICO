package br.com.projetoadv.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** Registro do historico de atendimentos de um cliente (inclui anotacoes/comentarios). */
@Getter @Setter
@Entity
public class Atendimento {

    public enum Canal { PRESENCIAL, TELEFONE, WHATSAPP, EMAIL, VIDEO, ANOTACAO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    private Processo processo;

    @ManyToOne(fetch = FetchType.LAZY)
    private Usuario autor;

    @Column(nullable = false)
    private LocalDateTime data;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Canal canal;

    @Column(nullable = false)
    private String assunto;

    @Column(length = 4000)
    private String descricao;

    protected Atendimento() {}

    public Atendimento(Cliente cliente, Usuario autor) {
        this.cliente = cliente;
        this.autor = autor;
    }
}
