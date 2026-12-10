package br.com.projetoadv.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** Memoria de calculo salva (atualizacao de valores com correcao, juros, multa e honorarios). */
@Getter
@Entity
public class Calculo {

    public enum TipoJuros { SIMPLES, COMPOSTO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    @Setter private Processo processo;

    @Column(nullable = false)
    @Setter private String titulo;

    // ----- Parametros -----
    @Column(nullable = false, precision = 15, scale = 2) @Setter private BigDecimal valorBase;
    @Column(nullable = false) @Setter private LocalDate dataBase;
    @Column(nullable = false) @Setter private LocalDate dataFinal;
    /** Correcao monetaria acumulada no periodo, em % (ex.: indice IPCA acumulado). */
    @Column(precision = 9, scale = 4) @Setter private BigDecimal correcaoPercentual;
    /** Juros ao mes, em %. */
    @Column(precision = 9, scale = 4) @Setter private BigDecimal jurosMensal;
    @Enumerated(EnumType.STRING) @Column(length = 10) @Setter private TipoJuros tipoJuros;
    @Column(precision = 9, scale = 4) @Setter private BigDecimal multaPercentual;
    @Column(precision = 9, scale = 4) @Setter private BigDecimal honorariosPercentual;

    // ----- Resultado -----
    @Column(precision = 15, scale = 2) @Setter private BigDecimal valorCorrigido;
    @Column(precision = 15, scale = 2) @Setter private BigDecimal valorJuros;
    @Column(precision = 15, scale = 2) @Setter private BigDecimal valorMulta;
    @Column(precision = 15, scale = 2) @Setter private BigDecimal valorHonorarios;
    @Column(precision = 15, scale = 2) @Setter private BigDecimal total;

    @Column(length = 2000)
    @Setter private String observacoes;

    @ManyToOne(fetch = FetchType.LAZY)
    private Usuario criadoPor;

    @Column(nullable = false, updatable = false)
    private LocalDateTime criadoEm = LocalDateTime.now();

    protected Calculo() {}

    public Calculo(Cliente cliente, Usuario criadoPor) {
        this.cliente = cliente;
        this.criadoPor = criadoPor;
    }
}
