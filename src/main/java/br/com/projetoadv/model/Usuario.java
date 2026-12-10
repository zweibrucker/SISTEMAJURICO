package br.com.projetoadv.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Colaborador que usa o sistema: advogado(a) ou administrativo (recepcao). */
@Getter @Setter
@Entity
public class Usuario {

    public enum Perfil { ADVOGADO, ADMIN }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String nome;

    /** Usado como login. Sempre gravado em minusculas. */
    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String senhaHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Perfil perfil;

    /** Somente digitos. */
    private String telefone;

    /** Somente digitos. Obrigatorio para o administrativo. */
    private String cpf;

    /** Sigla do estado (SP, RJ...). Para advogados, e a seccional da OAB. */
    @Column(length = 2)
    private String uf;

    /** Numero de inscricao na OAB (a seccional e a uf). */
    private String oabNumero;

    /** Contas novas ficam inativas ate um gestor aprovar. */
    private boolean ativo;

    /** Gestor pode aprovar cadastros e administrar a equipe. */
    private boolean gestor;

    protected Usuario() {}

    public Usuario(String nome, String email, String senhaHash, Perfil perfil) {
        this.nome = nome;
        this.email = email.trim().toLowerCase();
        this.senhaHash = senhaHash;
        this.perfil = perfil;
    }

    /** Ex.: "OAB/SP 123.456", ou null se nao tiver OAB. */
    public String getOabFormatada() {
        return oabNumero == null ? null : "OAB/" + uf + " " + oabNumero;
    }

    public void setEmail(String email) { this.email = email.trim().toLowerCase(); }
}
