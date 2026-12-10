package br.com.projetoadv.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** Cliente do escritorio: pessoa fisica (PF) ou juridica (PJ). */
@Getter @Setter
@Entity
public class Cliente {

    public enum Tipo { PF, PJ }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** PF: nome completo. PJ: razao social. */
    @Column(nullable = false)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Tipo tipo = Tipo.PF;

    /** CPF (PF) ou CNPJ (PJ), somente digitos. */
    private String documento;

    // ----- Pessoa fisica -----
    private String rg;
    private String rgOrgao;
    private LocalDate dataNascimento;
    private String nacionalidade;
    private String estadoCivil;
    private String profissao;
    private String nomeMae;

    // ----- Pessoa juridica -----
    private String nomeFantasia;
    private String inscricaoEstadual;
    private String representanteLegal;

    // ----- Contato -----
    private String email;
    /** Somente digitos. */
    private String telefone;
    /** Somente digitos (WhatsApp). */
    private String celular;

    // ----- Endereco -----
    private String cep;
    private String logradouro;
    private String numero;
    private String complemento;
    private String bairro;
    private String cidade;
    @Column(length = 2)
    private String uf;

    // ----- Dados bancarios (repasses) -----
    private String banco;
    private String agencia;
    private String conta;
    private String tipoConta;
    private String pix;

    @Column(length = 4000)
    private String observacoes;

    @Column(nullable = false, updatable = false)
    private LocalDateTime criadoEm = LocalDateTime.now();

    protected Cliente() {}

    public Cliente(String nome, Tipo tipo, String documento, String email, String telefone) {
        this.nome = nome;
        this.tipo = tipo;
        this.documento = documento;
        this.email = email;
        this.telefone = telefone;
    }

    /** Cadastro rapido (so o nome) ainda nao tem documento nem contato. */
    public boolean isIncompleto() {
        return documento == null || (telefone == null && celular == null && email == null);
    }
}
