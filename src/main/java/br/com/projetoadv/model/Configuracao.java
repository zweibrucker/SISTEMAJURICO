package br.com.projetoadv.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Configuracao geral do escritorio, no formato chave = valor (ex.: "prazos.carnaval" = "true"). */
@Getter @Setter
@Entity
public class Configuracao {

    @Id
    @Column(length = 60)
    private String chave;

    @Column(length = 500)
    private String valor;

    protected Configuracao() {}

    public Configuracao(String chave, String valor) {
        this.chave = chave;
        this.valor = valor;
    }
}
