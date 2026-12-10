package br.com.projetoadv.repository;

import br.com.projetoadv.model.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    List<Usuario> findByAtivoTrueOrderByNome();
    List<Usuario> findAllByOrderByAtivoAscNomeAsc();
    Optional<Usuario> findByEmail(String email);
    boolean existsByEmail(String email);
    boolean existsByGestorTrueAndAtivoTrue();
}
