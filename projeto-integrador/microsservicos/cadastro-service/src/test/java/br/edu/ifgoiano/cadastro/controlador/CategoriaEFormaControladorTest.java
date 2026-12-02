package br.edu.ifgoiano.cadastro.controlador;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.edu.ifgoiano.cadastro.repositorio.CategoriaRepositorio;
import br.edu.ifgoiano.cadastro.repositorio.FormaPagamentoRepositorio;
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

/** Testes dos endpoints de categoria e de forma de pagamento. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CategoriaEFormaControladorTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private CategoriaRepositorio categoriaRepositorio;
    @Autowired
    private FormaPagamentoRepositorio formaPagamentoRepositorio;

    @BeforeEach
    void limpar() {
        categoriaRepositorio.deleteAll();
        formaPagamentoRepositorio.deleteAll();
    }

    @Test
    @DisplayName("Cenario: OPERACAO DUPLICADA, categoria com o mesmo nome em outra caixa | Esperado: 201 e depois 409")
    void categoriaDuplicadaIgnorandoCaixa() throws Exception {
        mockMvc.perform(post("/api/categorias")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nome\":\"Aluguel\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/categorias")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nome\":\"aluguel\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Cenario: excluir forma de pagamento | Esperado: 204 e a forma continua com ativo=false")
    void excluirFormaInativa() throws Exception {
        String corpo = mockMvc.perform(post("/api/formas-pagamento")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nome\":\"PIX\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long id = ((Number) JsonPath.read(corpo, "$.id")).longValue();

        mockMvc.perform(delete("/api/formas-pagamento/" + id)).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/formas-pagamento/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativo").value(false));
    }

    @Test
    @DisplayName("Cenario: categoria sem nome | Esperado: 400")
    void categoriaSemNomeRetorna400() throws Exception {
        mockMvc.perform(post("/api/categorias")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nome\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos[0].campo").value("nome"));
    }
}
