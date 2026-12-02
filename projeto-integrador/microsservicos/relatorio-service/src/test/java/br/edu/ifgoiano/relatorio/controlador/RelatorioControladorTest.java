package br.edu.ifgoiano.relatorio.controlador;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.edu.ifgoiano.relatorio.excecao.ServicoIndisponivelException;
import br.edu.ifgoiano.relatorio.integracao.ContasClient;
import br.edu.ifgoiano.relatorio.integracao.Totais;
import java.math.BigDecimal;
import java.net.ConnectException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Testes do relatorio, com os dois servicos de contas substituidos por mocks.
 * Cobrem o relatorio completo, a degradacao quando um lado cai e o 503 quando
 * os dois caem.
 */
@SpringBootTest
@AutoConfigureMockMvc
class RelatorioControladorTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean(name = "contasPagarClient")
    private ContasClient contasPagar;

    @MockitoBean(name = "contasReceberClient")
    private ContasClient contasReceber;

    // A pagar: 300 em aberto, 100 vencido, 500 ja pago.
    private static final Totais PAGAR = new Totais(null, null,
            List.of(new Totais.PorSituacao("ABERTA", 1, new BigDecimal("300.00"))),
            new BigDecimal("300.00"), new BigDecimal("100.00"), new BigDecimal("500.00"));

    // A receber: 1000 em aberto, 0 vencido, 800 ja recebido.
    private static final Totais RECEBER = new Totais(null, null,
            List.of(new Totais.PorSituacao("ABERTA", 2, new BigDecimal("1000.00"))),
            new BigDecimal("1000.00"), BigDecimal.ZERO, new BigDecimal("800.00"));

    @BeforeEach
    void nomes() {
        when(contasPagar.getNomeDoServico()).thenReturn("contas-pagar-service");
        when(contasReceber.getNomeDoServico()).thenReturn("contas-receber-service");
    }

    private static ServicoIndisponivelException fora(String servico) {
        return new ServicoIndisponivelException(servico, new ConnectException("Connection refused"));
    }

    @Test
    @DisplayName("Cenario: os dois servicos respondem | Esperado: 200, completo e saldos calculados")
    void relatorioCompleto() throws Exception {
        when(contasPagar.buscarTotais(any(), any())).thenReturn(PAGAR);
        when(contasReceber.buscarTotais(any(), any())).thenReturn(RECEBER);

        mockMvc.perform(get("/api/relatorios/resumo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completo").value(true))
                .andExpect(jsonPath("$.indisponiveis").isEmpty())
                // realizado: 800 recebido - 500 pago
                .andExpect(jsonPath("$.saldoRealizado").value(300.00))
                // previsto: (1000 + 0) a receber - (300 + 100) a pagar
                .andExpect(jsonPath("$.saldoPrevisto").value(600.00));
    }

    @Test
    @DisplayName("Cenario: INDISPONIBILIDADE, contas a receber fora do ar | Esperado: 200 parcial, sem saldos, avisando quem faltou")
    void umServicoForaDevolveParcial() throws Exception {
        when(contasPagar.buscarTotais(any(), any())).thenReturn(PAGAR);
        when(contasReceber.buscarTotais(any(), any())).thenThrow(fora("contas-receber-service"));

        mockMvc.perform(get("/api/relatorios/resumo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completo").value(false))
                .andExpect(jsonPath("$.indisponiveis[0]").value("contas-receber-service"))
                .andExpect(jsonPath("$.contasPagar.totalQuitado").value(500.00))
                .andExpect(jsonPath("$.contasReceber").doesNotExist())
                .andExpect(jsonPath("$.saldoRealizado").doesNotExist());
    }

    @Test
    @DisplayName("Cenario: INDISPONIBILIDADE, os dois servicos fora do ar | Esperado: 503")
    void doisServicosForaRetorna503() throws Exception {
        when(contasPagar.buscarTotais(any(), any())).thenThrow(fora("contas-pagar-service"));
        when(contasReceber.buscarTotais(any(), any())).thenThrow(fora("contas-receber-service"));

        mockMvc.perform(get("/api/relatorios/resumo"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.mensagem").value(
                        "Os servicos contas-pagar-service e contas-receber-service nao responderam. Tente novamente em instantes."));
    }

    @Test
    @DisplayName("Cenario: periodo com data final antes da inicial | Esperado: 400, sem chamar ninguem pela rede")
    void periodoInvertidoRetorna400() throws Exception {
        mockMvc.perform(get("/api/relatorios/resumo").param("de", "2026-12-31").param("ate", "2026-12-01"))
                .andExpect(status().isBadRequest());

        verify(contasPagar, never()).buscarTotais(any(), any());
    }

    @Test
    @DisplayName("Cenario: data invalida na URL | Esperado: 400")
    void dataInvalidaRetorna400() throws Exception {
        mockMvc.perform(get("/api/relatorios/resumo").param("de", "ontem"))
                .andExpect(status().isBadRequest());
    }
}
