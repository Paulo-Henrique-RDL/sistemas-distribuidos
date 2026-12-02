package br.edu.ifgoiano.contaspagar.repositorio;

import br.edu.ifgoiano.contaspagar.modelo.ContaPagar;
import br.edu.ifgoiano.contaspagar.modelo.Situacao;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContaPagarRepositorio extends JpaRepository<ContaPagar, Long> {

    /**
     * Consulta com filtros opcionais, a mesma do monolito.
     *
     * Ja nao precisa do EntityGraph: o nome do fornecedor, da categoria e da
     * forma estao na propria linha da conta, entao nao ha relacionamento para
     * carregar nem problema de N+1.
     */
    @Query("""
            select c from ContaPagar c
            where (:situacao is null or c.situacao = :situacao)
              and (:de is null or c.dataVencimento >= :de)
              and (:ate is null or c.dataVencimento <= :ate)
              and (:fornecedorId is null or c.fornecedorId = :fornecedorId)
              and (:categoriaId is null or c.categoriaId = :categoriaId)
            """)
    Page<ContaPagar> buscarComFiltros(@Param("situacao") Situacao situacao,
                                      @Param("de") LocalDate de,
                                      @Param("ate") LocalDate ate,
                                      @Param("fornecedorId") Long fornecedorId,
                                      @Param("categoriaId") Long categoriaId,
                                      Pageable paginacao);

    /** Contas de um periodo de vencimento, para os totais que o servico de relatorios consome. */
    @Query("""
            select c from ContaPagar c
            where (:de is null or c.dataVencimento >= :de)
              and (:ate is null or c.dataVencimento <= :ate)
            """)
    List<ContaPagar> buscarPorPeriodo(@Param("de") LocalDate de, @Param("ate") LocalDate ate);
}
