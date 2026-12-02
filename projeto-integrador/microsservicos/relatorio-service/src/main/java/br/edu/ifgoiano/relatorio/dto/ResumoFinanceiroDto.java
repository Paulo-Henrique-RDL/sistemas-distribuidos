package br.edu.ifgoiano.relatorio.dto;

import br.edu.ifgoiano.relatorio.integracao.Totais;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Resumo financeiro de um periodo: o que se pagou e o que se recebeu, o que
 * ainda falta e o saldo entre os dois lados.
 *
 * completo e indisponiveis existem por causa da distribuicao. Se um dos
 * servicos de contas estiver fora do ar, o relatorio ainda devolve o lado que
 * respondeu, avisa qual faltou e deixa os saldos nulos, porque saldo calculado
 * com um lado so seria um numero errado apresentado como certo.
 */
public record ResumoFinanceiroDto(
        LocalDate de,
        LocalDate ate,
        boolean completo,
        List<String> indisponiveis,
        Totais contasPagar,
        Totais contasReceber,
        BigDecimal saldoRealizado,
        BigDecimal saldoPrevisto) {
}
