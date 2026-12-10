package br.com.projetoadv.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter
@Entity
public class Processo {

    public enum Status { ATIVO, SUSPENSO, ARQUIVADO, ENCERRADO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Numero CNJ, ex.: 0001234-56.2026.8.26.0100 */
    @Column(nullable = false, unique = true)
    private String numero;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    private Usuario responsavel;

    /** Ex.: Trabalhista, Civel, Familia, Tributario... */
    private String area;
    /** Vara / tribunal / comarca. */
    private String vara;
    private String parteContraria;

    @Column(length = 2000)
    private String descricao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.ATIVO;

    /** Proximo prazo processual - base para os alertas. */
    private LocalDate proximoPrazo;
    private String descricaoPrazo;

    /** Posicao do cliente no processo (Autor, Reu, Reclamante...). */
    private String posicao;

    @Column(precision = 15, scale = 2)
    private BigDecimal valorCausa;

    @Column(nullable = false, updatable = false)
    private LocalDateTime criadoEm = LocalDateTime.now();

    protected Processo() {}

    public Processo(String numero, Cliente cliente, Usuario responsavel, String area, String vara) {
        this.numero = numero;
        this.cliente = cliente;
        this.responsavel = responsavel;
        this.area = area;
        this.vara = vara;
    }
}
