package br.com.projetoadv.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** Pedido de "Esqueci minha senha": link de uso unico com prazo de validade. */
@Getter @Setter
@Entity
public class RedefinicaoSenha {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Usuario usuario;

    /** SHA-256 (hex) do codigo enviado no link; o codigo em si nao fica no banco. */
    @Column(nullable = false, unique = true, length = 64)
    private String codigoHash;

    @Column(nullable = false)
    private LocalDateTime criadoEm = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime expiraEm;

    private LocalDateTime usadoEm;

    public boolean valido(LocalDateTime agora) {
        return usadoEm == null && agora.isBefore(expiraEm);
    }
}
