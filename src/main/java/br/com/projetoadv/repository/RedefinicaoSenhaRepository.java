package br.com.projetoadv.repository;

import br.com.projetoadv.model.RedefinicaoSenha;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RedefinicaoSenhaRepository extends JpaRepository<RedefinicaoSenha, Long> {

    Optional<RedefinicaoSenha> findByCodigoHash(String codigoHash);

    List<RedefinicaoSenha> findByUsuarioIdAndUsadoEmIsNull(Long usuarioId);
}
