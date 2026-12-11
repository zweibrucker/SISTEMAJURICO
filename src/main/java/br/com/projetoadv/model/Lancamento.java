package br.com.projetoadv.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** Lancamento financeiro de um cliente: entrada (receita) ou saida (despesa), pago ou pendente. */
@Getter
@Entity
public class Lancamento {

    public enum Tipo { ENTRADA, SAIDA }
    public enum Categoria { HONORARIOS, ACORDO, SUCUMBENCIA, CUSTAS, PERICIA, REEMBOLSO, REPASSE, OUTROS }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    @Setter private Processo processo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    @Setter private Tipo tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Setter private Categoria categoria;

    @Column(nullable = false)
    @Setter private String descricao;

    @Column(nullable = false, precision = 15, scale = 2)
    @Setter private BigDecimal valor;

    @Column(nullable = false)
    @Setter private LocalDate vencimento;

    /** Preenchido quando foi pago/recebido. */
    @Setter private LocalDate pagoEm;

    /** Conta/forma utilizada (ex.: "PIX - conta do escritorio"). */
    @Setter private String conta;

    /** Contrato de honorarios de que esta parcela faz parte (vazio = lancamento avulso). */
    @ManyToOne(fetch = FetchType.LAZY)
    @Setter private ContratoHonorarios contrato;

    @ManyToOne(fetch = FetchType.LAZY)
    private Usuario criadoPor;

    @Column(nullable = false, updatable = false)
    private LocalDateTime criadoEm = LocalDateTime.now();

    protected Lancamento() {}

    public Lancamento(Cliente cliente, Usuario criadoPor) {
        this.cliente = cliente;
        this.criadoPor = criadoPor;
    }

    /** PAGO, ATRASADO (vencido e nao pago) ou PENDENTE. */
    public String getSituacao() {
        if (pagoEm != null) return "PAGO";
        return vencimento.isBefore(LocalDate.now()) ? "ATRASADO" : "PENDENTE";
    }
}
