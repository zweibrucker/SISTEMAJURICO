package br.com.projetoadv.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * Documento da biblioteca do escritorio: papel timbrado, contratos, peticoes, declaracoes...
 * O arquivo fica em disco (app.arquivos.dir). Arquivos .docx podem ter campos {{assim}},
 * preenchidos automaticamente com os dados do cliente/processo.
 */
@Getter
@Entity
public class Documento {

    public enum Categoria { PAPEL_TIMBRADO, CONTRATO, PETICAO, PROCURACAO, DECLARACAO, RECIBO, NOTIFICACAO, OUTRO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Setter private Categoria categoria;

    @Column(length = 1000)
    @Setter private String descricao;

    @Column(nullable = false)
    private String nomeOriginal;

    @Column(nullable = false, unique = true)
    private String nomeArmazenado;

    private String tipoConteudo;
    private long tamanho;

    @ManyToOne(fetch = FetchType.LAZY)
    private Usuario enviadoPor;

    @Column(nullable = false, updatable = false)
    private LocalDateTime enviadoEm = LocalDateTime.now();

    private LocalDateTime atualizadoEm = LocalDateTime.now();

    /** Aumenta a cada arquivo novo (edição no navegador ou envio de nova versão). */
    @Column(nullable = false)
    private int versao = 1;

    // Arquivo da versão anterior (para voltar atrás uma vez)
    private String anteriorNomeOriginal;
    private String anteriorNomeArmazenado;
    private String anteriorTipoConteudo;
    private Long anteriorTamanho;
    private LocalDateTime anteriorEm;

    protected Documento() {}

    public Documento(String nome, Categoria categoria, Usuario enviadoPor) {
        this.nome = nome;
        this.categoria = categoria;
        this.enviadoPor = enviadoPor;
    }

    /** Troca o arquivo (nova versao do modelo). */
    public void definirArquivo(String nomeOriginal, String nomeArmazenado, String tipoConteudo, long tamanho) {
        this.nomeOriginal = nomeOriginal;
        this.nomeArmazenado = nomeArmazenado;
        this.tipoConteudo = tipoConteudo;
        this.tamanho = tamanho;
        this.atualizadoEm = LocalDateTime.now();
    }

    /**
     * Nova versão do arquivo: o atual passa a ser a versão anterior.
     * @return nome armazenado da versão anterior que deixou de ser guardada (apagar do disco), ou null
     */
    public String novaVersao(String nomeOriginal, String nomeArmazenado, String tipoConteudo, long tamanho) {
        String descartar = this.anteriorNomeArmazenado;
        this.anteriorNomeOriginal = this.nomeOriginal;
        this.anteriorNomeArmazenado = this.nomeArmazenado;
        this.anteriorTipoConteudo = this.tipoConteudo;
        this.anteriorTamanho = this.tamanho;
        this.anteriorEm = this.atualizadoEm;
        definirArquivo(nomeOriginal, nomeArmazenado, tipoConteudo, tamanho);
        this.versao++;
        return descartar;
    }

    /** Volta para a versão anterior; a atual vira a "anterior" (dá para desfazer a volta). */
    public void trocarComAnterior() {
        if (anteriorNomeArmazenado == null) throw new IllegalStateException("Sem versão anterior");
        String no = nomeOriginal, na = nomeArmazenado, tc = tipoConteudo;
        long t = tamanho;
        LocalDateTime em = atualizadoEm;
        definirArquivo(anteriorNomeOriginal, anteriorNomeArmazenado, anteriorTipoConteudo, anteriorTamanho);
        anteriorNomeOriginal = no;
        anteriorNomeArmazenado = na;
        anteriorTipoConteudo = tc;
        anteriorTamanho = t;
        anteriorEm = em;
        versao++;
    }

    public boolean isDocx() {
        return nomeOriginal != null && nomeOriginal.toLowerCase().endsWith(".docx");
    }

    public void setNome(String nome) { this.nome = nome; this.atualizadoEm = LocalDateTime.now(); }
}
