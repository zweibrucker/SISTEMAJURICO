package br.com.projetoadv.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** Intimacao/comunicacao publicada no DJEN em nome de um advogado do escritorio. */
@Getter @Setter
@Entity
public class Publicacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Id da comunicacao no DJEN (evita gravar a mesma duas vezes). */
    @Column(nullable = false, unique = true)
    private Long djenId;

    /** Data de disponibilizacao no diario. */
    @Column(nullable = false)
    private LocalDate data;

    @Column(length = 20)
    private String tribunal;
    /** Ex.: Intimação, Citação, Edital. */
    @Column(length = 100)
    private String tipo;
    @Column(length = 300)
    private String orgao;
    /** Numero CNJ com mascara, como veio do diario. */
    @Column(length = 30)
    private String numeroProcesso;

    /** Processo do escritorio com o mesmo numero (vazio se ainda nao cadastrado). */
    @ManyToOne(fetch = FetchType.LAZY)
    private Processo processo;

    /** Advogado(a) do escritorio pela OAB de quem a publicacao foi encontrada. */
    @ManyToOne(fetch = FetchType.LAZY)
    private Usuario advogado;

    /** Tarefa de prazo criada a partir desta intimacao (botao "Criar prazo"). */
    @ManyToOne(fetch = FetchType.LAZY)
    private Tarefa tarefa;

    @Column(length = 20000)
    private String texto;
    @Column(length = 1000)
    private String link;

    private boolean lida;

    @Column(nullable = false, updatable = false)
    private LocalDateTime criadoEm = LocalDateTime.now();
}
