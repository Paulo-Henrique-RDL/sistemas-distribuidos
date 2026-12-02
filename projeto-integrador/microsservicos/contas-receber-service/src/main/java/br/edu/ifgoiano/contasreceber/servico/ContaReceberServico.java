package br.edu.ifgoiano.contasreceber.servico;

import br.edu.ifgoiano.contasreceber.dto.ContaReceberDto;
import br.edu.ifgoiano.contasreceber.dto.TotaisDto;
import br.edu.ifgoiano.contasreceber.excecao.RecursoNaoEncontradoException;
import br.edu.ifgoiano.contasreceber.excecao.RegraDeNegocioException;
import br.edu.ifgoiano.contasreceber.excecao.RequisicaoInvalidaException;
import br.edu.ifgoiano.contasreceber.integracao.CadastroClient;
import br.edu.ifgoiano.contasreceber.integracao.CadastroClient.Cadastro;
import br.edu.ifgoiano.contasreceber.modelo.ContaReceber;
import br.edu.ifgoiano.contasreceber.modelo.RequisicaoProcessada;
import br.edu.ifgoiano.contasreceber.modelo.RequisicaoProcessada.Operacao;
import br.edu.ifgoiano.contasreceber.modelo.Situacao;
import br.edu.ifgoiano.contasreceber.repositorio.ContaReceberRepositorio;
import br.edu.ifgoiano.contasreceber.repositorio.RequisicaoProcessadaRepositorio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Regras de negocio da conta a receber.
 *
 * As regras sao as mesmas do monolito. O que muda e de onde vem o cliente,
 * a categoria e a forma de pagamento: em vez de outros servicos Java no mesmo
 * processo, eles vem do servico de cadastros, pela rede, atraves do
 * CadastroClient.
 */
@Service
public class ContaReceberServico {

    private static final int TAMANHO_MAXIMO_CHAVE = 100;

    private final ContaReceberRepositorio repositorio;
    private final RequisicaoProcessadaRepositorio requisicoes;
    private final CadastroClient cadastro;

    public ContaReceberServico(ContaReceberRepositorio repositorio,
                             RequisicaoProcessadaRepositorio requisicoes,
                             CadastroClient cadastro) {
        this.repositorio = repositorio;
        this.requisicoes = requisicoes;
        this.cadastro = cadastro;
    }

    /** Resultado de uma operacao que aceita Idempotency-Key: a conta e se a chamada era repeticao. */
    public record Resultado(ContaReceberDto.Resposta conta, boolean repetida) {
    }

    @Transactional
    public Resultado criar(ContaReceberDto.Requisicao requisicao, String chave) {
        Optional<ContaReceberDto.Resposta> anterior = buscarRepeticao(chave, Operacao.CRIAR, null);
        if (anterior.isPresent()) {
            return new Resultado(anterior.get(), true);
        }

        ContaReceber conta = new ContaReceber();
        aplicar(conta, requisicao);
        // Nasce sempre aberta: a quitacao e uma operacao separada e explicita.
        conta.setSituacao(Situacao.ABERTA);
        repositorio.save(conta);

        registrar(chave, Operacao.CRIAR, conta.getId());
        return new Resultado(ContaReceberDto.Resposta.de(conta), false);
    }

    /**
     * Consulta por periodo e situacao, igual ao monolito. Nao chama nenhum outro
     * servico: os nomes estao gravados na conta, entao a consulta funciona
     * mesmo com o cadastro fora do ar.
     */
    @Transactional(readOnly = true)
    public Page<ContaReceberDto.Resposta> buscar(Situacao situacao, LocalDate de, LocalDate ate,
                                               Long clienteId, Long categoriaId, Pageable paginacao) {
        LocalDate hoje = LocalDate.now();
        Situacao situacaoNoBanco = situacao;
        LocalDate deEfetivo = de;
        LocalDate ateEfetivo = ate;

        // VENCIDA nao existe no banco: vira ABERTA com vencimento antes de hoje.
        if (situacao == Situacao.VENCIDA) {
            situacaoNoBanco = Situacao.ABERTA;
            LocalDate ontem = hoje.minusDays(1);
            ateEfetivo = (ate == null || ate.isAfter(ontem)) ? ontem : ate;
        } else if (situacao == Situacao.ABERTA) {
            deEfetivo = (de == null || de.isBefore(hoje)) ? hoje : de;
        }

        return repositorio.buscarComFiltros(situacaoNoBanco, deEfetivo, ateEfetivo,
                clienteId, categoriaId, paginacao).map(ContaReceberDto.Resposta::de);
    }

    @Transactional(readOnly = true)
    public ContaReceberDto.Resposta buscarPorId(Long id) {
        return ContaReceberDto.Resposta.de(buscarEntidade(id));
    }

    @Transactional
    public ContaReceberDto.Resposta atualizar(Long id, ContaReceberDto.Requisicao requisicao) {
        ContaReceber conta = buscarEntidade(id);

        if (conta.estaQuitada()) {
            throw new RegraDeNegocioException("A conta ja foi recebida e nao pode ser alterada.");
        }
        if (conta.estaCancelada()) {
            throw new RegraDeNegocioException("A conta esta cancelada e nao pode ser alterada.");
        }

        aplicar(conta, requisicao);
        return ContaReceberDto.Resposta.de(conta);
    }

    /**
     * Registro do recebimento.
     *
     * Sem chave, receber duas vezes da 409, como no monolito. Com a mesma chave,
     * a segunda chamada e reconhecida como repeticao da primeira e recebe a
     * mesma resposta de sucesso: o cliente que repetiu por nao ter recebido
     * resposta nao ve um erro por algo que deu certo.
     */
    @Transactional
    public Resultado receber(Long id, ContaReceberDto.Recebimento recebimento, String chave) {
        Optional<ContaReceberDto.Resposta> anterior = buscarRepeticao(chave, Operacao.RECEBER, id);
        if (anterior.isPresent()) {
            return new Resultado(anterior.get(), true);
        }

        ContaReceber conta = buscarEntidade(id);

        // As regras locais vem antes da chamada de rede: se a conta ja esta recebida,
        // nao ha por que perguntar nada ao cadastro.
        if (conta.estaQuitada()) {
            throw new RegraDeNegocioException("A conta ja foi recebida em " + conta.getDataRecebimento() + ".");
        }
        if (conta.estaCancelada()) {
            throw new RegraDeNegocioException("A conta esta cancelada e nao pode ser recebida.");
        }
        if (recebimento.dataRecebimento().isBefore(conta.getDataEmissao())) {
            throw new RegraDeNegocioException("A data do recebimento nao pode ser anterior a emissao da conta.");
        }

        Cadastro forma = cadastro.buscarFormaPagamento(recebimento.formaRecebimentoId());
        exigirAtivo(forma, "A forma de recebimento");

        conta.registrarRecebimento(recebimento.dataRecebimento(), recebimento.valorRecebido(), forma.id(), forma.nome());
        registrar(chave, Operacao.RECEBER, id);
        return new Resultado(ContaReceberDto.Resposta.de(conta), false);
    }

    @Transactional
    public ContaReceberDto.Resposta cancelar(Long id) {
        ContaReceber conta = buscarEntidade(id);

        if (conta.estaQuitada()) {
            throw new RegraDeNegocioException("A conta ja foi recebida e nao pode ser cancelada.");
        }
        if (conta.estaCancelada()) {
            throw new RegraDeNegocioException("A conta ja esta cancelada.");
        }

        conta.cancelar();
        return ContaReceberDto.Resposta.de(conta);
    }

    @Transactional
    public void excluir(Long id) {
        ContaReceber conta = buscarEntidade(id);

        // Conta recebida permanece: apagar destruiria o historico financeiro.
        if (conta.estaQuitada()) {
            throw new RegraDeNegocioException("A conta ja foi recebida e nao pode ser excluida.");
        }

        repositorio.delete(conta);
    }

    /**
     * Totais por situacao para o servico de relatorios.
     *
     * Agrupa pela situacao calculada, nao pela gravada, entao as contas vencidas
     * aparecem como VENCIDA, pela mesma regra usada em toda leitura.
     */
    @Transactional(readOnly = true)
    public TotaisDto totais(LocalDate de, LocalDate ate) {
        if (de != null && ate != null && ate.isBefore(de)) {
            throw new RequisicaoInvalidaException("A data final do periodo nao pode ser anterior a inicial.");
        }

        List<ContaReceber> contas = repositorio.buscarPorPeriodo(de, ate);

        List<TotaisDto.PorSituacao> porSituacao = Arrays.stream(Situacao.values())
                .map(situacao -> {
                    List<ContaReceber> doGrupo = contas.stream()
                            .filter(c -> c.getSituacaoAtual() == situacao)
                            .toList();
                    return new TotaisDto.PorSituacao(situacao, doGrupo.size(),
                            somar(doGrupo.stream().map(ContaReceber::getValor).toList()));
                })
                .toList();

        BigDecimal quitado = somar(contas.stream()
                .filter(ContaReceber::estaQuitada)
                .map(ContaReceber::getValorRecebido)
                .toList());

        return new TotaisDto(de, ate, porSituacao,
                valorDe(porSituacao, Situacao.ABERTA),
                valorDe(porSituacao, Situacao.VENCIDA),
                quitado);
    }

    private static BigDecimal somar(List<BigDecimal> valores) {
        return valores.stream().filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal valorDe(List<TotaisDto.PorSituacao> grupos, Situacao situacao) {
        return grupos.stream().filter(g -> g.situacao() == situacao)
                .findFirst().map(TotaisDto.PorSituacao::valor).orElse(BigDecimal.ZERO);
    }

    private ContaReceber buscarEntidade(Long id) {
        return repositorio.findById(id)
                .orElseThrow(() -> RecursoNaoEncontradoException.de("Conta a receber", id));
    }

    /**
     * Copia os dados da requisicao para a conta, confirmando cliente e
     * categoria no servico de cadastros.
     *
     * O registro inativo so e recusado quando e escolhido agora. Editar a
     * descricao de uma conta antiga, cujo cliente foi inativado depois, e
     * permitido: a conta ja existia quando ele estava ativo.
     */
    private void aplicar(ContaReceber conta, ContaReceberDto.Requisicao requisicao) {
        Cadastro cliente = cadastro.buscarPessoa(requisicao.clienteId());
        if (!cliente.id().equals(conta.getClienteId())) {
            exigirAtivo(cliente, "O cliente");
        }

        Cadastro categoria = cadastro.buscarCategoria(requisicao.categoriaId());
        if (!categoria.id().equals(conta.getCategoriaId())) {
            exigirAtivo(categoria, "A categoria");
        }

        conta.setDescricao(requisicao.descricao());
        conta.setNumeroDocumento(requisicao.numeroDocumento());
        conta.definirCliente(cliente.id(), cliente.nome());
        conta.definirCategoria(categoria.id(), categoria.nome());
        conta.setValor(requisicao.valor());
        conta.setDataEmissao(requisicao.dataEmissao());
        conta.setDataVencimento(requisicao.dataVencimento());
        conta.setObservacao(requisicao.observacao());
    }

    private static void exigirAtivo(Cadastro registro, String descricao) {
        if (!registro.ativo()) {
            throw new RegraDeNegocioException(descricao + " " + registro.nome() + " esta inativo(a) no cadastro.");
        }
    }

    /**
     * Procura uma execucao anterior com a mesma chave.
     *
     * A chave so vale para a operacao em que foi usada: reaproveitar a chave de
     * um recebimento para criar uma conta, ou para receber outra conta, indica erro
     * de quem chamou, e e recusado em vez de devolver a conta errada.
     */
    private Optional<ContaReceberDto.Resposta> buscarRepeticao(String chave, Operacao operacao, Long contaId) {
        if (chave == null) {
            return Optional.empty();
        }
        if (chave.isBlank() || chave.length() > TAMANHO_MAXIMO_CHAVE) {
            throw new RequisicaoInvalidaException(
                    "O cabecalho Idempotency-Key deve ter entre 1 e " + TAMANHO_MAXIMO_CHAVE + " caracteres.");
        }

        return requisicoes.findById(chave).map(anterior -> {
            boolean mesmaOperacao = anterior.getOperacao() == operacao
                    && (contaId == null || contaId.equals(anterior.getContaId()));
            if (!mesmaOperacao) {
                throw new RegraDeNegocioException("A chave " + chave + " ja foi usada em outra operacao.");
            }
            return ContaReceberDto.Resposta.de(buscarEntidade(anterior.getContaId()));
        });
    }

    /**
     * Grava a chave na mesma transacao da conta: ou as duas ficam gravadas, ou
     * nenhuma. O saveAndFlush envia o INSERT na hora, para que duas repeticoes
     * simultaneas esbarrem na chave primaria ainda dentro do metodo.
     */
    private void registrar(String chave, Operacao operacao, Long contaId) {
        if (chave != null) {
            requisicoes.saveAndFlush(new RequisicaoProcessada(chave, operacao, contaId));
        }
    }
}
