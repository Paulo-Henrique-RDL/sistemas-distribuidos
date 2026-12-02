package br.edu.ifgoiano.cadastro.servico;

import br.edu.ifgoiano.cadastro.dto.CategoriaDto;
import br.edu.ifgoiano.cadastro.excecao.RecursoNaoEncontradoException;
import br.edu.ifgoiano.cadastro.excecao.RegraDeNegocioException;
import br.edu.ifgoiano.cadastro.modelo.Categoria;
import br.edu.ifgoiano.cadastro.repositorio.CategoriaRepositorio;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Regras de categoria. Mesma decisao da pessoa: excluir e inativar. */
@Service
public class CategoriaServico {

    private final CategoriaRepositorio categoriaRepositorio;

    public CategoriaServico(CategoriaRepositorio categoriaRepositorio) {
        this.categoriaRepositorio = categoriaRepositorio;
    }

    @Transactional
    public CategoriaDto.Resposta criar(CategoriaDto.Requisicao requisicao) {
        // IgnoreCase evita cadastrar "Aluguel" e "aluguel" como categorias distintas.
        if (categoriaRepositorio.existsByNomeIgnoreCase(requisicao.nome())) {
            throw new RegraDeNegocioException("Ja existe a categoria " + requisicao.nome() + ".");
        }

        Categoria categoria = new Categoria(requisicao.nome(), requisicao.descricao());
        return CategoriaDto.Resposta.de(categoriaRepositorio.save(categoria));
    }

    @Transactional(readOnly = true)
    public Page<CategoriaDto.Resposta> listar(Pageable paginacao) {
        return categoriaRepositorio.findAll(paginacao).map(CategoriaDto.Resposta::de);
    }

    @Transactional(readOnly = true)
    public CategoriaDto.Resposta buscarPorId(Long id) {
        return CategoriaDto.Resposta.de(buscarEntidade(id));
    }

    @Transactional
    public CategoriaDto.Resposta atualizar(Long id, CategoriaDto.Requisicao requisicao) {
        Categoria categoria = buscarEntidade(id);

        if (categoriaRepositorio.existsByNomeIgnoreCaseAndIdNot(requisicao.nome(), id)) {
            throw new RegraDeNegocioException("O nome " + requisicao.nome() + " ja pertence a outra categoria.");
        }

        categoria.setNome(requisicao.nome());
        categoria.setDescricao(requisicao.descricao());
        return CategoriaDto.Resposta.de(categoria);
    }

    @Transactional
    public void excluir(Long id) {
        Categoria categoria = buscarEntidade(id);

        if (!categoria.isAtivo()) {
            throw new RegraDeNegocioException("A categoria ja esta inativa.");
        }

        categoria.inativar();
    }

    private Categoria buscarEntidade(Long id) {
        return categoriaRepositorio.findById(id)
                .orElseThrow(() -> RecursoNaoEncontradoException.de("Categoria", id));
    }
}
