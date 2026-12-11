package br.com.projetoadv.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter
@Entity
public class Processo {

    /** ATIVO aparece como "Em andamento" nos servicos (tipos diferentes de JUDICIAL). */
    public enum Status { ATIVO, SUSPENSO, ARQUIVADO, ENCERRADO, AGUARDANDO_CLIENTE, CONCLUIDO, CANCELADO }

    /** Processo judicial ou outro servico prestado ao cliente. */
    public enum Tipo {
        JUDICIAL("Processo judicial", "Proc."),
        ANALISE("Análise jurídica", "Análise"),
        REVISAO("Revisão", "Revisão"),
        ADMINISTRATIVO("Processo administrativo", "Proc. adm."),
        CONSULTORIA("Consultoria / extrajudicial", "Consultoria");

        public final String rotulo;
        public final String abreviado;

        Tipo(String rotulo, String abreviado) {
            this.rotulo = rotulo;
            this.abreviado = abreviado;
        }
    }

    /** Situacoes que ainda pedem trabalho (alertas de prazo). */
    public static final List<Status> EM_ANDAMENTO = List.of(Status.ATIVO, Status.AGUARDANDO_CLIENTE);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Tipo tipo = Tipo.JUDICIAL;

    /** Numero CNJ (judicial, ex.: 0001234-56.2026.8.26.0100) ou protocolo (administrativo); vazio nos demais. */
    @Column(unique = true)
    private String numero;

    /** Titulo do servico (ex.: "Revisão do contrato de locação"). No judicial e opcional. */
    @Column(length = 200)
    private String titulo;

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

    public boolean isJudicial() {
        return tipo == Tipo.JUDICIAL;
    }

    /** Como aparece em listas: numero no judicial, titulo nos servicos. */
    public String referencia() {
        if (!isJudicial() && titulo != null && !titulo.isBlank()) return titulo;
        if (numero != null) return numero;
        return titulo != null ? titulo : "#" + id;
    }

    /** Referencia com o tipo na frente, ex.: "Proc. 0001234-56..." ou "Análise: Contrato social". */
    public String referenciaComTipo() {
        return isJudicial() ? "Proc. " + referencia() : tipo.abreviado + ": " + referencia();
    }

    public Processo(String numero, Cliente cliente, Usuario responsavel, String area, String vara) {
        this.numero = numero;
        this.cliente = cliente;
        this.responsavel = responsavel;
        this.area = area;
        this.vara = vara;
    }
}
