package br.com.projetoadv.repository;

import br.com.projetoadv.model.Movimentacao;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface MovimentacaoRepository extends JpaRepository<Movimentacao, Long> {

    List<Movimentacao> findByProcessoIdOrderByDataHoraDescIdDesc(Long processoId);

    boolean existsByProcessoId(Long processoId);

    List<Movimentacao> findByLidaFalse();

    @Modifying
    @Query("update Movimentacao m set m.lida = true where m.processo.id = ?1 and m.lida = false")
    int marcarLidas(Long processoId);

    @Modifying
    @Query("delete from Movimentacao m where m.processo.id = ?1")
    void excluirDoProcesso(Long processoId);
}
