package br.edu.ifgoiano.relatorio.servico;

import br.edu.ifgoiano.relatorio.dto.ResumoFinanceiroDto;
import br.edu.ifgoiano.relatorio.excecao.RequisicaoInvalidaException;
import br.edu.ifgoiano.relatorio.excecao.ServicoIndisponivelException;
import br.edu.ifgoiano.relatorio.integracao.ContasClient;
import br.edu.ifgoiano.relatorio.integracao.Totais;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * Monta o resumo financeiro juntando as respostas dos dois servicos de contas.
 *
 * No monolito, um relatorio assim seria uma consulta com as duas tabelas no
 * mesmo banco. Aqui as tabelas estao em bancos diferentes, entao a juncao
 * acontece neste servico, depois de perguntar a cada dono pela rede. E o padrao
 * conhecido como composicao de API.
 */
@Service
public class RelatorioServico {

    private static final Logger log = LoggerFactory.getLogger(RelatorioServico.class);

    private final ContasClient contasPagar;
    private final ContasClient contasReceber;

    public RelatorioServico(@Qualifier("contasPagarClient") ContasClient contasPagar,
                            @Qualifier("contasReceberClient") ContasClient contasReceber) {
        this.contasPagar = contasPagar;
        this.contasReceber = contasReceber;
    }

    /**
     * Degradacao parcial: a falha de um servico de contas nao derruba o
     * relatorio inteiro. Quem pergunta recebe o lado que respondeu e a lista do
     * que faltou. So quando nenhum dos dois responde a resposta e 503.
     */
    public ResumoFinanceiroDto resumo(LocalDate de, LocalDate ate) {
        // Validado aqui, antes de qualquer chamada de rede.
        if (de != null && ate != null && ate.isBefore(de)) {
            throw new RequisicaoInvalidaException("A data final do periodo nao pode ser anterior a inicial.");
        }

        List<String> indisponiveis = new ArrayList<>();
        Totais pagar = consultar(contasPagar, de, ate, indisponiveis);
        Totais receber = consultar(contasReceber, de, ate, indisponiveis);

        if (pagar == null && receber == null) {
            throw ServicoIndisponivelException.todos(indisponiveis);
        }

        boolean completo = pagar != null && receber != null;
        BigDecimal saldoRealizado = completo ? receber.totalQuitado().subtract(pagar.totalQuitado()) : null;
        BigDecimal saldoPrevisto = completo ? receber.totalPendente().subtract(pagar.totalPendente()) : null;

        return new ResumoFinanceiroDto(de, ate, completo, indisponiveis, pagar, receber,
                saldoRealizado, saldoPrevisto);
    }

    private static Totais consultar(ContasClient cliente, LocalDate de, LocalDate ate, List<String> indisponiveis) {
        try {
            return cliente.buscarTotais(de, ate);
        } catch (ServicoIndisponivelException e) {
            log.warn("Relatorio sem os dados de {}: {}", cliente.getNomeDoServico(), e.getMessage());
            indisponiveis.add(cliente.getNomeDoServico());
            return null;
        }
    }
}
