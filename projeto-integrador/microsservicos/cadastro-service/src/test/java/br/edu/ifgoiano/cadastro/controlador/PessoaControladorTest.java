package br.edu.ifgoiano.cadastro.controlador;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.edu.ifgoiano.cadastro.repositorio.PessoaRepositorio;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Testes dos endpoints de pessoa no servico de cadastros.
 *
 * Sobe o servico inteiro com banco em memoria e chama a API pelo MockMvc:
 * controlador, regra e banco testados juntos, como o cliente os enxerga.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PessoaControladorTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private PessoaRepositorio pessoaRepositorio;

    private static final String PESSOA_VALIDA = """
            {"nome":"Empresa Exemplo","documento":"33.333.333/0001-33","tipo":"FORNECEDOR",
             "email":"contato@exemplo.com.br","telefone":"64 3333-0000"}
            """;

    @BeforeEach
    void limpar() {
        // Aqui nao ha tabela de conta para limpar antes: ela nem existe neste banco.
        pessoaRepositorio.deleteAll();
    }

    private Long cadastrar() throws Exception {
        String corpo = mockMvc.perform(post("/api/pessoas")
                        .contentType(MediaType.APPLICATION_JSON).content(PESSOA_VALIDA))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(corpo, "$.id")).longValue();
    }

    @Test
    @DisplayName("Cenario: cadastrar pessoa valida | Esperado: 201, id gerado e ativo=true")
    void cadastrarPessoa() throws Exception {
        mockMvc.perform(post("/api/pessoas")
                        .contentType(MediaType.APPLICATION_JSON).content(PESSOA_VALIDA))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.nome").value("Empresa Exemplo"))
                .andExpect(jsonPath("$.ativo").value(true));
    }

    @Test
    @DisplayName("Cenario: OPERACAO DUPLICADA, mesmo documento duas vezes | Esperado: 409")
    void documentoDuplicadoRetorna409() throws Exception {
        cadastrar();

        mockMvc.perform(post("/api/pessoas")
                        .contentType(MediaType.APPLICATION_JSON).content(PESSOA_VALIDA))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    @DisplayName("Cenario: nome vazio e e-mail invalido | Esperado: 400 com os dois campos")
    void entradaInvalidaRetorna400() throws Exception {
        String invalida = """
                {"nome":"","documento":"123","tipo":"CLIENTE","email":"nao-e-email"}
                """;

        mockMvc.perform(post("/api/pessoas")
                        .contentType(MediaType.APPLICATION_JSON).content(invalida))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.length()").value(2));
    }

    @Test
    @DisplayName("Cenario: tipo inexistente no enum | Esperado: 400")
    void tipoInvalidoRetorna400() throws Exception {
        String invalida = """
                {"nome":"Teste","documento":"44.444.444/0001-44","tipo":"SOCIO"}
                """;

        mockMvc.perform(post("/api/pessoas")
                        .contentType(MediaType.APPLICATION_JSON).content(invalida))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Cenario: buscar e alterar pessoa | Esperado: 200 e 200 com o tipo novo")
    void buscarEAlterar() throws Exception {
        Long id = cadastrar();

        mockMvc.perform(get("/api/pessoas/" + id)).andExpect(status().isOk());

        String alterada = """
                {"nome":"Empresa Exemplo LTDA","documento":"33.333.333/0001-33","tipo":"AMBOS"}
                """;
        mockMvc.perform(put("/api/pessoas/" + id)
                        .contentType(MediaType.APPLICATION_JSON).content(alterada))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("AMBOS"));
    }

    @Test
    @DisplayName("Cenario: excluir pessoa | Esperado: 204, e a pessoa continua consultavel com ativo=false")
    void excluirInativa() throws Exception {
        Long id = cadastrar();

        mockMvc.perform(delete("/api/pessoas/" + id)).andExpect(status().isNoContent());

        // Continua existindo: contas antigas em outros servicos ainda apontam para ela.
        mockMvc.perform(get("/api/pessoas/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativo").value(false));
    }

    @Test
    @DisplayName("Cenario: OPERACAO DUPLICADA, excluir duas vezes | Esperado: 204 e depois 409")
    void excluirDuasVezesRetorna409() throws Exception {
        Long id = cadastrar();

        mockMvc.perform(delete("/api/pessoas/" + id)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/pessoas/" + id)).andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Cenario: buscar id inexistente | Esperado: 404")
    void buscarInexistenteRetorna404() throws Exception {
        mockMvc.perform(get("/api/pessoas/99999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
