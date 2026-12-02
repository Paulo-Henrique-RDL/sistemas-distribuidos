package br.edu.ifgoiano.contaspagar.controlador;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.edu.ifgoiano.contaspagar.excecao.RecursoNaoEncontradoException;
import br.edu.ifgoiano.contaspagar.integracao.CadastroClient;
import br.edu.ifgoiano.contaspagar.integracao.CadastroClient.Cadastro;
import br.edu.ifgoiano.contaspagar.repositorio.ContaPagarRepositorio;
import br.edu.ifgoiano.contaspagar.repositorio.RequisicaoProcessadaRepositorio;
import com.jayway.jsonpath.JsonPath;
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
 * Os mesmos cenarios do teste de conta a pagar do monolito, agora no servico
 * separado.
 *
 * A unica diferenca de preparacao: no monolito o fornecedor era gravado no
 * mesmo banco. Aqui ele mora no cadastro-service, entao o CadastroClient e
 * substituido por um mock que responde como o cadastro responderia. Assim o
 * teste verifica as regras deste servico sem depender de outro processo no ar.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ContaPagarControladorTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ContaPagarRepositorio contaPagarRepositorio;
    @Autowired
    private RequisicaoProcessadaRepositorio requisicoes;

    @MockitoBean
    private CadastroClient cadastro;

    private static final LocalDate HOJE = LocalDate.now();
    private static final String EMISSAO = HOJE.minusDays(10).toString();
    private static final String VENCIMENTO = HOJE.plusDays(30).toString();
    private static final String PAGAMENTO = HOJE.toString();

    @BeforeEach
    void prepararDados() {
        requisicoes.deleteAll();
        contaPagarRepositorio.deleteAll();

        when(cadastro.buscarPessoa(1L)).thenReturn(new Cadastro(1L, "Fornecedor Teste", true));
        when(cadastro.buscarCategoria(1L)).thenReturn(new Cadastro(1L, "Despesas gerais", true));
        when(cadastro.buscarFormaPagamento(1L)).thenReturn(new Cadastro(1L, "Boleto", true));
        when(cadastro.buscarPessoa(99999L)).thenThrow(RecursoNaoEncontradoException.de("Pessoa", 99999L));
    }

    private String contaValida() {
        return """
                {"descricao":"Compra de material","fornecedorId":1,"categoriaId":1,
                 "valor":500.00,"dataEmissao":"%s","dataVencimento":"%s"}
                """.formatted(EMISSAO, VENCIMENTO);
    }

    private static final String PAGAMENTO_VALIDO = """
            {"dataPagamento":"%s","valorPago":500.00,"formaPagamentoId":1}
            """.formatted(PAGAMENTO);

    private Long criarConta() throws Exception {
        String corpo = mockMvc.perform(post("/api/contas-pagar")
                        .contentType(MediaType.APPLICATION_JSON).content(contaValida()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(corpo, "$.id")).longValue();
    }

    private void pagar(Long id) throws Exception {
        mockMvc.perform(post("/api/contas-pagar/" + id + "/pagar")
                        .contentType(MediaType.APPLICATION_JSON).content(PAGAMENTO_VALIDO))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Cenario: criar conta valida | Esperado: 201, situacao ABERTA e nome do fornecedor vindo do cadastro")
    void criarContaValida() throws Exception {
        mockMvc.perform(post("/api/contas-pagar")
                        .contentType(MediaType.APPLICATION_JSON).content(contaValida()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.situacao").value("ABERTA"))
                .andExpect(jsonPath("$.fornecedor.nome").value("Fornecedor Teste"));
    }

    @Test
    @DisplayName("Cenario: valor zero e descricao vazia | Esperado: 400 com a lista de campos")
    void entradaInvalidaRetorna400() throws Exception {
        String invalida = """
                {"descricao":"","fornecedorId":1,"categoriaId":1,
                 "valor":0,"dataEmissao":"%s","dataVencimento":"%s"}
                """.formatted(EMISSAO, VENCIMENTO);

        mockMvc.perform(post("/api/contas-pagar")
                        .contentType(MediaType.APPLICATION_JSON).content(invalida))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.campos").isArray());
    }

    @Test
    @DisplayName("Cenario: vencimento anterior a emissao | Esperado: 400")
    void vencimentoAnteriorAEmissaoRetorna400() throws Exception {
        String invalida = """
                {"descricao":"Conta torta","fornecedorId":1,"categoriaId":1,
                 "valor":100.00,"dataEmissao":"2026-10-10","dataVencimento":"2026-10-01"}
                """;

        mockMvc.perform(post("/api/contas-pagar")
                        .contentType(MediaType.APPLICATION_JSON).content(invalida))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Cenario: fornecedor inexistente no cadastro | Esperado: 404 repassado")
    void fornecedorInexistenteRetorna404() throws Exception {
        String corpo = """
                {"descricao":"Teste","fornecedorId":99999,"categoriaId":1,
                 "valor":100.00,"dataEmissao":"%s","dataVencimento":"%s"}
                """.formatted(EMISSAO, VENCIMENTO);

        mockMvc.perform(post("/api/contas-pagar")
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("Cenario: buscar id inexistente | Esperado: 404")
    void buscarInexistenteRetorna404() throws Exception {
        mockMvc.perform(get("/api/contas-pagar/99999"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Cenario: registrar pagamento | Esperado: 200, situacao PAGA e forma vinda do cadastro")
    void registrarPagamento() throws Exception {
        Long id = criarConta();

        mockMvc.perform(post("/api/contas-pagar/" + id + "/pagar")
                        .contentType(MediaType.APPLICATION_JSON).content(PAGAMENTO_VALIDO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("PAGA"))
                .andExpect(jsonPath("$.valorPago").value(500.00))
                .andExpect(jsonPath("$.formaPagamento.nome").value("Boleto"));
    }

    @Test
    @DisplayName("Cenario: OPERACAO DUPLICADA, pagar a mesma conta duas vezes sem chave | Esperado: 409")
    void pagarDuasVezesRetorna409() throws Exception {
        Long id = criarConta();
        pagar(id);

        mockMvc.perform(post("/api/contas-pagar/" + id + "/pagar")
                        .contentType(MediaType.APPLICATION_JSON).content(PAGAMENTO_VALIDO))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    @DisplayName("Cenario: pagamento anterior a emissao | Esperado: 409")
    void pagamentoAnteriorAEmissaoRetorna409() throws Exception {
        Long id = criarConta();
        String retroativo = """
                {"dataPagamento":"%s","valorPago":500.00,"formaPagamentoId":1}
                """.formatted(HOJE.minusDays(40));

        mockMvc.perform(post("/api/contas-pagar/" + id + "/pagar")
                        .contentType(MediaType.APPLICATION_JSON).content(retroativo))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Cenario: alterar conta ja paga | Esperado: 409")
    void alterarContaPagaRetorna409() throws Exception {
        Long id = criarConta();
        pagar(id);

        mockMvc.perform(put("/api/contas-pagar/" + id)
                        .contentType(MediaType.APPLICATION_JSON).content(contaValida()))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Cenario: excluir conta ja paga | Esperado: 409 e a conta permanece")
    void excluirContaPagaRetorna409() throws Exception {
        Long id = criarConta();
        pagar(id);

        mockMvc.perform(delete("/api/contas-pagar/" + id))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/contas-pagar/" + id)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Cenario: excluir conta aberta | Esperado: 204 e depois 404")
    void excluirContaAberta() throws Exception {
        Long id = criarConta();

        mockMvc.perform(delete("/api/contas-pagar/" + id)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/contas-pagar/" + id)).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Cenario: cancelar conta e tentar cancelar de novo | Esperado: 200 e depois 409")
    void cancelarDuasVezes() throws Exception {
        Long id = criarConta();

        mockMvc.perform(post("/api/contas-pagar/" + id + "/cancelar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("CANCELADA"));

        mockMvc.perform(post("/api/contas-pagar/" + id + "/cancelar"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Cenario: consulta por situacao PAGA | Esperado: 200 e so a conta paga")
    void consultaPorSituacao() throws Exception {
        Long paga = criarConta();
        criarConta();
        pagar(paga);

        mockMvc.perform(get("/api/contas-pagar").param("situacao", "PAGA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].situacao").value("PAGA"));
    }

    @Test
    @DisplayName("Cenario: consulta por periodo de vencimento | Esperado: so as contas do intervalo")
    void consultaPorPeriodo() throws Exception {
        criarConta();

        mockMvc.perform(get("/api/contas-pagar")
                        .param("de", HOJE.plusDays(25).toString()).param("ate", HOJE.plusDays(35).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/contas-pagar")
                        .param("de", "2026-01-01").param("ate", "2026-01-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @DisplayName("Cenario: situacao RECEBIDA, que nao existe neste servico | Esperado: 400")
    void situacaoDeOutroServicoRetorna400() throws Exception {
        mockMvc.perform(get("/api/contas-pagar").param("situacao", "RECEBIDA"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Cenario: parametro de data invalido na URL | Esperado: 400")
    void dataInvalidaNaUrlRetorna400() throws Exception {
        mockMvc.perform(get("/api/contas-pagar").param("de", "ontem"))
                .andExpect(status().isBadRequest());
    }
}
