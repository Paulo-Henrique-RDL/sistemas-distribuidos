package br.edu.ifgoiano.contaspagar.controlador;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.edu.ifgoiano.contaspagar.excecao.ServicoIndisponivelException;
import br.edu.ifgoiano.contaspagar.integracao.CadastroClient;
import br.edu.ifgoiano.contaspagar.integracao.CadastroClient.Cadastro;
import br.edu.ifgoiano.contaspagar.repositorio.ContaPagarRepositorio;
import br.edu.ifgoiano.contaspagar.repositorio.RequisicaoProcessadaRepositorio;
import com.jayway.jsonpath.JsonPath;
import java.net.ConnectException;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Cenarios que so existem porque o sistema agora e distribuido: o servico de
 * cadastros fora do ar, um cadastro inativado, a mesma requisicao chegando
 * duas vezes e os totais que o relatorio consome.
 *
 * Cobrem os itens do enunciado "testes de indisponibilidade de um servico" e
 * "testes de operacoes repetidas ou duplicadas".
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DistribuicaoTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ContaPagarRepositorio contaPagarRepositorio;
    @Autowired
    private RequisicaoProcessadaRepositorio requisicoes;

    @MockitoBean
    private CadastroClient cadastro;

    private static final LocalDate HOJE = LocalDate.now();

    private static final String CONTA = """
            {"descricao":"Compra de material","fornecedorId":1,"categoriaId":1,
             "valor":500.00,"dataEmissao":"%s","dataVencimento":"%s"}
            """.formatted(HOJE.minusDays(10), HOJE.plusDays(30));

    private static final String PAGAMENTO = """
            {"dataPagamento":"%s","valorPago":500.00,"formaPagamentoId":1}
            """.formatted(HOJE);

    @BeforeEach
    void prepararDados() {
        requisicoes.deleteAll();
        contaPagarRepositorio.deleteAll();

        when(cadastro.buscarPessoa(1L)).thenReturn(new Cadastro(1L, "Fornecedor Teste", true));
        when(cadastro.buscarCategoria(1L)).thenReturn(new Cadastro(1L, "Despesas gerais", true));
        when(cadastro.buscarFormaPagamento(1L)).thenReturn(new Cadastro(1L, "Boleto", true));
    }

    private Long criarConta() throws Exception {
        String corpo = mockMvc.perform(post("/api/contas-pagar")
                        .contentType(MediaType.APPLICATION_JSON).content(CONTA))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(corpo, "$.id")).longValue();
    }

    private void cadastroForaDoAr() {
        ServicoIndisponivelException falha =
                new ServicoIndisponivelException("cadastro-service", new ConnectException("Connection refused"));
        when(cadastro.buscarPessoa(1L)).thenThrow(falha);
        when(cadastro.buscarFormaPagamento(1L)).thenThrow(falha);
    }

    // ------------------------------------------------------------------ falhas

    @Test
    @DisplayName("Cenario: INDISPONIBILIDADE, cadastro fora do ar ao criar | Esperado: 503 e nenhuma conta gravada")
    void cadastroForaDoArAoCriarRetorna503() throws Exception {
        cadastroForaDoAr();

        mockMvc.perform(post("/api/contas-pagar")
                        .contentType(MediaType.APPLICATION_JSON).content(CONTA))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.mensagem").value(
                        "O servico cadastro-service nao respondeu. Tente novamente em instantes."));

        // A chamada de rede vem antes de gravar: a falha nao deixa nada pela metade.
        assertThat(contaPagarRepositorio.count()).isZero();
    }

    @Test
    @DisplayName("Cenario: INDISPONIBILIDADE, cadastro fora do ar ao pagar | Esperado: 503 e a conta continua ABERTA")
    void cadastroForaDoArAoPagarRetorna503() throws Exception {
        Long id = criarConta();
        cadastroForaDoAr();

        mockMvc.perform(post("/api/contas-pagar/" + id + "/pagar")
                        .contentType(MediaType.APPLICATION_JSON).content(PAGAMENTO))
                .andExpect(status().isServiceUnavailable());

        mockMvc.perform(get("/api/contas-pagar/" + id))
                .andExpect(jsonPath("$.situacao").value("ABERTA"));
    }

    @Test
    @DisplayName("Cenario: INDISPONIBILIDADE, consultar com o cadastro fora do ar | Esperado: 200, a leitura nao depende dele")
    void leituraFuncionaComCadastroForaDoAr() throws Exception {
        Long id = criarConta();
        cadastroForaDoAr();

        mockMvc.perform(get("/api/contas-pagar/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fornecedor.nome").value("Fornecedor Teste"));

        mockMvc.perform(get("/api/contas-pagar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("Cenario: fornecedor inativado no cadastro | Esperado: 409")
    void fornecedorInativoRetorna409() throws Exception {
        when(cadastro.buscarPessoa(1L)).thenReturn(new Cadastro(1L, "Fornecedor Teste", false));

        mockMvc.perform(post("/api/contas-pagar")
                        .contentType(MediaType.APPLICATION_JSON).content(CONTA))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensagem").value("O fornecedor Fornecedor Teste esta inativo(a) no cadastro."));
    }

    @Test
    @DisplayName("Cenario: editar conta antiga cujo fornecedor foi inativado depois | Esperado: 200")
    void editarContaDeFornecedorInativadoDepois() throws Exception {
        Long id = criarConta();
        when(cadastro.buscarPessoa(1L)).thenReturn(new Cadastro(1L, "Fornecedor Teste", false));

        mockMvc.perform(put("/api/contas-pagar/" + id)
                        .contentType(MediaType.APPLICATION_JSON).content(CONTA))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------- idempotencia

    @Test
    @DisplayName("Cenario: OPERACAO DUPLICADA, criar duas vezes com a mesma chave | Esperado: 201, depois 200 com o mesmo id e uma conta so")
    void criarRepetidoComMesmaChave() throws Exception {
        String primeira = mockMvc.perform(post("/api/contas-pagar")
                        .header("Idempotency-Key", "compra-papel-001")
                        .contentType(MediaType.APPLICATION_JSON).content(CONTA))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(primeira, "$.id");

        mockMvc.perform(post("/api/contas-pagar")
                        .header("Idempotency-Key", "compra-papel-001")
                        .contentType(MediaType.APPLICATION_JSON).content(CONTA))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotency-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(id));

        assertThat(contaPagarRepositorio.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("Cenario: OPERACAO DUPLICADA, criar duas vezes sem chave | Esperado: duas contas, como no monolito")
    void criarRepetidoSemChave() throws Exception {
        criarConta();
        criarConta();

        assertThat(contaPagarRepositorio.count()).isEqualTo(2);
    }

    @Test
    @DisplayName("Cenario: OPERACAO DUPLICADA, pagar duas vezes com a mesma chave | Esperado: 200 nas duas, sem 409")
    void pagarRepetidoComMesmaChave() throws Exception {
        Long id = criarConta();

        mockMvc.perform(post("/api/contas-pagar/" + id + "/pagar")
                        .header("Idempotency-Key", "pagamento-001")
                        .contentType(MediaType.APPLICATION_JSON).content(PAGAMENTO))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Idempotency-Replayed"));

        mockMvc.perform(post("/api/contas-pagar/" + id + "/pagar")
                        .header("Idempotency-Key", "pagamento-001")
                        .contentType(MediaType.APPLICATION_JSON).content(PAGAMENTO))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotency-Replayed", "true"))
                .andExpect(jsonPath("$.situacao").value("PAGA"));
    }

    @Test
    @DisplayName("Cenario: mesma chave usada para pagar outra conta | Esperado: 409")
    void chaveReaproveitadaEmOutraContaRetorna409() throws Exception {
        Long primeira = criarConta();
        Long segunda = criarConta();

        mockMvc.perform(post("/api/contas-pagar/" + primeira + "/pagar")
                        .header("Idempotency-Key", "pagamento-002")
                        .contentType(MediaType.APPLICATION_JSON).content(PAGAMENTO))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/contas-pagar/" + segunda + "/pagar")
                        .header("Idempotency-Key", "pagamento-002")
                        .contentType(MediaType.APPLICATION_JSON).content(PAGAMENTO))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Cenario: chave em branco | Esperado: 400")
    void chaveEmBrancoRetorna400() throws Exception {
        mockMvc.perform(post("/api/contas-pagar")
                        .header("Idempotency-Key", " ")
                        .contentType(MediaType.APPLICATION_JSON).content(CONTA))
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------ totais

    @Test
    @DisplayName("Cenario: totais por situacao | Esperado: uma ABERTA e uma PAGA, com o valor pago somado")
    void totaisPorSituacao() throws Exception {
        criarConta();
        Long paga = criarConta();
        mockMvc.perform(post("/api/contas-pagar/" + paga + "/pagar")
                .contentType(MediaType.APPLICATION_JSON).content(PAGAMENTO));

        mockMvc.perform(get("/api/contas-pagar/totais"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.porSituacao[?(@.situacao=='ABERTA')].quantidade").value(1))
                .andExpect(jsonPath("$.porSituacao[?(@.situacao=='PAGA')].quantidade").value(1))
                .andExpect(jsonPath("$.totalEmAberto").value(500.00))
                .andExpect(jsonPath("$.totalQuitado").value(500.00));
    }

    @Test
    @DisplayName("Cenario: totais com periodo invertido | Esperado: 400")
    void totaisComPeriodoInvertidoRetorna400() throws Exception {
        mockMvc.perform(get("/api/contas-pagar/totais").param("de", "2026-12-31").param("ate", "2026-12-01"))
                .andExpect(status().isBadRequest());
    }
}
