package br.edu.ifgoiano.contasreceber.controlador;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.edu.ifgoiano.contasreceber.excecao.ServicoIndisponivelException;
import br.edu.ifgoiano.contasreceber.integracao.CadastroClient;
import br.edu.ifgoiano.contasreceber.integracao.CadastroClient.Cadastro;
import br.edu.ifgoiano.contasreceber.repositorio.ContaReceberRepositorio;
import br.edu.ifgoiano.contasreceber.repositorio.RequisicaoProcessadaRepositorio;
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
    private ContaReceberRepositorio contaReceberRepositorio;
    @Autowired
    private RequisicaoProcessadaRepositorio requisicoes;

    @MockitoBean
    private CadastroClient cadastro;

    private static final LocalDate HOJE = LocalDate.now();

    private static final String CONTA = """
            {"descricao":"Venda de mercadorias","clienteId":1,"categoriaId":1,
             "valor":500.00,"dataEmissao":"%s","dataVencimento":"%s"}
            """.formatted(HOJE.minusDays(10), HOJE.plusDays(30));

    private static final String RECEBIMENTO = """
            {"dataRecebimento":"%s","valorRecebido":500.00,"formaRecebimentoId":1}
            """.formatted(HOJE);

    @BeforeEach
    void prepararDados() {
        requisicoes.deleteAll();
        contaReceberRepositorio.deleteAll();

        when(cadastro.buscarPessoa(1L)).thenReturn(new Cadastro(1L, "Cliente Teste", true));
        when(cadastro.buscarCategoria(1L)).thenReturn(new Cadastro(1L, "Vendas de produtos", true));
        when(cadastro.buscarFormaPagamento(1L)).thenReturn(new Cadastro(1L, "Boleto", true));
    }

    private Long criarConta() throws Exception {
        String corpo = mockMvc.perform(post("/api/contas-receber")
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

        mockMvc.perform(post("/api/contas-receber")
                        .contentType(MediaType.APPLICATION_JSON).content(CONTA))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.mensagem").value(
                        "O servico cadastro-service nao respondeu. Tente novamente em instantes."));

        // A chamada de rede vem antes de gravar: a falha nao deixa nada pela metade.
        assertThat(contaReceberRepositorio.count()).isZero();
    }

    @Test
    @DisplayName("Cenario: INDISPONIBILIDADE, cadastro fora do ar ao receber | Esperado: 503 e a conta continua ABERTA")
    void cadastroForaDoArAoReceberRetorna503() throws Exception {
        Long id = criarConta();
        cadastroForaDoAr();

        mockMvc.perform(post("/api/contas-receber/" + id + "/receber")
                        .contentType(MediaType.APPLICATION_JSON).content(RECEBIMENTO))
                .andExpect(status().isServiceUnavailable());

        mockMvc.perform(get("/api/contas-receber/" + id))
                .andExpect(jsonPath("$.situacao").value("ABERTA"));
    }

    @Test
    @DisplayName("Cenario: INDISPONIBILIDADE, consultar com o cadastro fora do ar | Esperado: 200, a leitura nao depende dele")
    void leituraFuncionaComCadastroForaDoAr() throws Exception {
        Long id = criarConta();
        cadastroForaDoAr();

        mockMvc.perform(get("/api/contas-receber/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cliente.nome").value("Cliente Teste"));

        mockMvc.perform(get("/api/contas-receber"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("Cenario: cliente inativado no cadastro | Esperado: 409")
    void clienteInativoRetorna409() throws Exception {
        when(cadastro.buscarPessoa(1L)).thenReturn(new Cadastro(1L, "Cliente Teste", false));

        mockMvc.perform(post("/api/contas-receber")
                        .contentType(MediaType.APPLICATION_JSON).content(CONTA))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensagem").value("O cliente Cliente Teste esta inativo(a) no cadastro."));
    }

    @Test
    @DisplayName("Cenario: editar conta antiga cujo cliente foi inativado depois | Esperado: 200")
    void editarContaDeClienteInativadoDepois() throws Exception {
        Long id = criarConta();
        when(cadastro.buscarPessoa(1L)).thenReturn(new Cadastro(1L, "Cliente Teste", false));

        mockMvc.perform(put("/api/contas-receber/" + id)
                        .contentType(MediaType.APPLICATION_JSON).content(CONTA))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------- idempotencia

    @Test
    @DisplayName("Cenario: OPERACAO DUPLICADA, criar duas vezes com a mesma chave | Esperado: 201, depois 200 com o mesmo id e uma conta so")
    void criarRepetidoComMesmaChave() throws Exception {
        String primeira = mockMvc.perform(post("/api/contas-receber")
                        .header("Idempotency-Key", "venda-001")
                        .contentType(MediaType.APPLICATION_JSON).content(CONTA))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(primeira, "$.id");

        mockMvc.perform(post("/api/contas-receber")
                        .header("Idempotency-Key", "venda-001")
                        .contentType(MediaType.APPLICATION_JSON).content(CONTA))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotency-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(id));

        assertThat(contaReceberRepositorio.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("Cenario: OPERACAO DUPLICADA, criar duas vezes sem chave | Esperado: duas contas, como no monolito")
    void criarRepetidoSemChave() throws Exception {
        criarConta();
        criarConta();

        assertThat(contaReceberRepositorio.count()).isEqualTo(2);
    }

    @Test
    @DisplayName("Cenario: OPERACAO DUPLICADA, receber duas vezes com a mesma chave | Esperado: 200 nas duas, sem 409")
    void receberRepetidoComMesmaChave() throws Exception {
        Long id = criarConta();

        mockMvc.perform(post("/api/contas-receber/" + id + "/receber")
                        .header("Idempotency-Key", "recebimento-001")
                        .contentType(MediaType.APPLICATION_JSON).content(RECEBIMENTO))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Idempotency-Replayed"));

        mockMvc.perform(post("/api/contas-receber/" + id + "/receber")
                        .header("Idempotency-Key", "recebimento-001")
                        .contentType(MediaType.APPLICATION_JSON).content(RECEBIMENTO))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotency-Replayed", "true"))
                .andExpect(jsonPath("$.situacao").value("RECEBIDA"));
    }

    @Test
    @DisplayName("Cenario: mesma chave usada para receber outra conta | Esperado: 409")
    void chaveReaproveitadaEmOutraContaRetorna409() throws Exception {
        Long primeira = criarConta();
        Long segunda = criarConta();

        mockMvc.perform(post("/api/contas-receber/" + primeira + "/receber")
                        .header("Idempotency-Key", "recebimento-002")
                        .contentType(MediaType.APPLICATION_JSON).content(RECEBIMENTO))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/contas-receber/" + segunda + "/receber")
                        .header("Idempotency-Key", "recebimento-002")
                        .contentType(MediaType.APPLICATION_JSON).content(RECEBIMENTO))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Cenario: chave em branco | Esperado: 400")
    void chaveEmBrancoRetorna400() throws Exception {
        mockMvc.perform(post("/api/contas-receber")
                        .header("Idempotency-Key", " ")
                        .contentType(MediaType.APPLICATION_JSON).content(CONTA))
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------ totais

    @Test
    @DisplayName("Cenario: totais por situacao | Esperado: uma ABERTA e uma RECEBIDA, com o valor recebido somado")
    void totaisPorSituacao() throws Exception {
        criarConta();
        Long recebida = criarConta();
        mockMvc.perform(post("/api/contas-receber/" + recebida + "/receber")
                .contentType(MediaType.APPLICATION_JSON).content(RECEBIMENTO));

        mockMvc.perform(get("/api/contas-receber/totais"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.porSituacao[?(@.situacao=='ABERTA')].quantidade").value(1))
                .andExpect(jsonPath("$.porSituacao[?(@.situacao=='RECEBIDA')].quantidade").value(1))
                .andExpect(jsonPath("$.totalEmAberto").value(500.00))
                .andExpect(jsonPath("$.totalQuitado").value(500.00));
    }

    @Test
    @DisplayName("Cenario: totais com periodo invertido | Esperado: 400")
    void totaisComPeriodoInvertidoRetorna400() throws Exception {
        mockMvc.perform(get("/api/contas-receber/totais").param("de", "2026-12-31").param("ate", "2026-12-01"))
                .andExpect(status().isBadRequest());
    }
}
