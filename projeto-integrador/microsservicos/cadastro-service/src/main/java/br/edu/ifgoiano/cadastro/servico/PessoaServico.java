package br.edu.ifgoiano.cadastro.servico;

import br.edu.ifgoiano.cadastro.dto.PessoaDto;
import br.edu.ifgoiano.cadastro.excecao.RecursoNaoEncontradoException;
import br.edu.ifgoiano.cadastro.excecao.RegraDeNegocioException;
import br.edu.ifgoiano.cadastro.modelo.Pessoa;
import br.edu.ifgoiano.cadastro.repositorio.PessoaRepositorio;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Regras de negocio de pessoa.
 *
 * Diferenca para o monolito: la, este servico consultava os repositorios de
 * contas para impedir a exclusao de quem tinha conta lancada. Aqui as contas
 * moram em outros servicos, com outros bancos, e este servico nao enxerga
 * nenhum deles. Por isso a exclusao virou inativacao: o registro continua
 * existindo, as contas antigas continuam validas, e so novos lancamentos sao
 * recusados.
 */
@Service
public class PessoaServico {

    private final PessoaRepositorio pessoaRepositorio;

    public PessoaServico(PessoaRepositorio pessoaRepositorio) {
        this.pessoaRepositorio = pessoaRepositorio;
    }

    @Transactional
    public PessoaDto.Resposta criar(PessoaDto.Requisicao requisicao) {
        // O documento identifica a pessoa, entao duplicata e barrada antes de gravar.
        if (pessoaRepositorio.existsByDocumento(requisicao.documento())) {
            throw new RegraDeNegocioException("Ja existe pessoa cadastrada com o documento " + requisicao.documento() + ".");
        }

        Pessoa pessoa = new Pessoa(requisicao.nome(), requisicao.documento(), requisicao.tipo());
        pessoa.setEmail(requisicao.email());
        pessoa.setTelefone(requisicao.telefone());

        return PessoaDto.Resposta.de(pessoaRepositorio.save(pessoa));
    }

    @Transactional(readOnly = true)
    public Page<PessoaDto.Resposta> listar(String nome, Pageable paginacao) {
        Page<Pessoa> pagina = (nome == null || nome.isBlank())
                ? pessoaRepositorio.findAll(paginacao)
                : pessoaRepositorio.findByNomeContainingIgnoreCase(nome, paginacao);

        return pagina.map(PessoaDto.Resposta::de);
    }

    /**
     * Devolve a pessoa mesmo inativa. E o que os servicos de contas consultam:
     * quem decide se uma pessoa inativa pode ou nao ser usada e quem vai usar.
     */
    @Transactional(readOnly = true)
    public PessoaDto.Resposta buscarPorId(Long id) {
        return PessoaDto.Resposta.de(buscarEntidade(id));
    }

    @Transactional
    public PessoaDto.Resposta atualizar(Long id, PessoaDto.Requisicao requisicao) {
        Pessoa pessoa = buscarEntidade(id);

        // A checagem ignora a propria pessoa: manter o documento ao editar e valido.
        if (pessoaRepositorio.existsByDocumentoAndIdNot(requisicao.documento(), id)) {
            throw new RegraDeNegocioException("O documento " + requisicao.documento() + " ja pertence a outra pessoa.");
        }

        pessoa.setNome(requisicao.nome());
        pessoa.setDocumento(requisicao.documento());
        pessoa.setTipo(requisicao.tipo());
        pessoa.setEmail(requisicao.email());
        pessoa.setTelefone(requisicao.telefone());

        return PessoaDto.Resposta.de(pessoa);
    }

    /** Exclusao logica: a pessoa sai de uso, mas o historico financeiro continua apontando para ela. */
    @Transactional
    public void excluir(Long id) {
        Pessoa pessoa = buscarEntidade(id);

        if (!pessoa.isAtivo()) {
            throw new RegraDeNegocioException("A pessoa ja esta inativa.");
        }

        pessoa.inativar();
    }

    private Pessoa buscarEntidade(Long id) {
        return pessoaRepositorio.findById(id)
                .orElseThrow(() -> RecursoNaoEncontradoException.de("Pessoa", id));
    }
}
