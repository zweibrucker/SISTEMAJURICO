package br.com.projetoadv.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * Contrato de honorarios de um cliente (opcionalmente de um processo).
 * FIXO: valor total, a vista ou em parcelas. MENSAL: valor por mes, por N meses. EXITO: so a porcentagem.
 * FIXO e MENSAL tambem podem ter porcentagem de exito. As parcelas viram lancamentos do financeiro.
 */
@Getter @Setter
@Entity
public class ContratoHonorarios {

    public enum Tipo { FIXO, MENSAL, EXITO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    private Processo processo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Tipo tipo;

    /** Ex.: "Reclamação trabalhista contra a empresa X". */
    @Column(nullable = false, length = 200)
    private String descricao;

    /** FIXO: valor total. MENSAL: valor de cada mes. */
    @Column(precision = 15, scale = 2)
    private BigDecimal valor;

    /** FIXO: numero de parcelas. MENSAL: numero de meses. */
    private Integer parcelas;

    private LocalDate primeiroVencimento;

    @Column(precision = 5, scale = 2)
    private BigDecimal percentualExito;

    @ManyToOne(fetch = FetchType.LAZY)
    private Usuario criadoPor;

    @Column(nullable = false, updatable = false)
    private LocalDateTime criadoEm = LocalDateTime.now();
}
