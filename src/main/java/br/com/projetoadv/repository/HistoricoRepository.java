package br.com.projetoadv.repository;

import br.com.projetoadv.model.Historico;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface HistoricoRepository extends JpaRepository<Historico, Long> {

    /** Mais recentes primeiro; filtros vazios sao ignorados. "antes" = id do ultimo item ja exibido (paginacao). */
    @Query("""
            select h from Historico h
            where (:clienteId is null or h.clienteId = :clienteId)
              and (:processoId is null or h.processoId = :processoId)
              and (:usuarioId is null or h.usuarioId = :usuarioId)
              and (:entidade is null or h.entidade = :entidade)
              and (:antes is null or h.id < :antes)
            order by h.id desc""")
    List<Historico> buscar(Long clienteId, Long processoId, Long usuarioId, String entidade, Long antes, Pageable pagina);
}
