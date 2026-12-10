package br.com.projetoadv.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** Arquivo anexado a um cliente (e opcionalmente a um processo). O conteudo fica em disco. */
@Getter
@Entity
public class Anexo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    @Setter private Processo processo;

    /** Nome do arquivo como enviado (apenas para exibir/baixar). */
    @Column(nullable = false)
    private String nomeOriginal;

    /** Nome gerado (UUID) usado no disco - nunca vem do usuario. */
    @Column(nullable = false, unique = true)
    private String nomeArmazenado;

    private String tipoConteudo;
    private long tamanho;
    @Setter private String descricao;

    @ManyToOne(fetch = FetchType.LAZY)
    private Usuario enviadoPor;

    @Column(nullable = false, updatable = false)
    private LocalDateTime enviadoEm = LocalDateTime.now();

    protected Anexo() {}

    public Anexo(Cliente cliente, String nomeOriginal, String nomeArmazenado, String tipoConteudo, long tamanho, Usuario enviadoPor) {
        this.cliente = cliente;
        this.nomeOriginal = nomeOriginal;
        this.nomeArmazenado = nomeArmazenado;
        this.tipoConteudo = tipoConteudo;
        this.tamanho = tamanho;
        this.enviadoPor = enviadoPor;
    }
}
