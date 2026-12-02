package br.edu.ifgoiano.contasreceber.integracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.edu.ifgoiano.contasreceber.excecao.RecursoNaoEncontradoException;
import br.edu.ifgoiano.contasreceber.excecao.ServicoIndisponivelException;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/**
 * Teste de comunicacao entre servicos, com rede de verdade.
 *
 * Em vez de um mock, sobe um servidor HTTP minimo (o que vem no proprio JDK)
 * fazendo o papel do cadastro-service, e o CadastroClient conversa com ele por
 * HTTP. Assim se testa o que um mock nao alcanca: a leitura do JSON, o
 * tratamento do 404, a conexao recusada e o limite de espera.
 */
class CadastroClientTest {

    private static final int TIMEOUT_SEGUNDOS = 1;

    private HttpServer servidor;

    @AfterEach
    void desligar() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    /** Sobe um cadastro falso que responde sempre com o status e o corpo dados, apos a espera dada. */
    private CadastroClient clienteApontandoPara(int status, String corpo, long esperaMillis) throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        servidor.createContext("/", troca -> {
            try {
                Thread.sleep(esperaMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = corpo.getBytes(StandardCharsets.UTF_8);
            troca.getResponseHeaders().add("Content-Type", "application/json");
            troca.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                try (OutputStream saida = troca.getResponseBody()) {
                    saida.write(bytes);
                }
            }
            troca.close();
        });
        servidor.start();
        String url = "http://localhost:" + servidor.getAddress().getPort();
        return new CadastroClient(RestClient.builder(), url, TIMEOUT_SEGUNDOS);
    }

    @Test
    @DisplayName("Cenario: cadastro responde 200 | Esperado: id, nome e ativo lidos do JSON, campos extras ignorados")
    void respostaNormal() throws IOException {
        CadastroClient cliente = clienteApontandoPara(200, """
                {"id":7,"nome":"Papelaria Central","documento":"12.345.678/0001-90",
                 "tipo":"CLIENTE","ativo":true}
                """, 0);

        CadastroClient.Cadastro pessoa = cliente.buscarPessoa(7L);

        assertThat(pessoa.id()).isEqualTo(7L);
        assertThat(pessoa.nome()).isEqualTo("Papelaria Central");
        assertThat(pessoa.ativo()).isTrue();
    }

    @Test
    @DisplayName("Cenario: cadastro responde 404 | Esperado: RecursoNaoEncontradoException, que vira 404 aqui tambem")
    void naoEncontrado() throws IOException {
        CadastroClient cliente = clienteApontandoPara(404, "", 0);

        assertThatThrownBy(() -> cliente.buscarPessoa(99L))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessageContaining("Pessoa de id 99");
    }

    @Test
    @DisplayName("Cenario: cadastro responde 500 | Esperado: ServicoIndisponivelException (503)")
    void erroInternoDoOutroLado() throws IOException {
        CadastroClient cliente = clienteApontandoPara(500, "", 0);

        assertThatThrownBy(() -> cliente.buscarCategoria(1L))
                .isInstanceOf(ServicoIndisponivelException.class);
    }

    @Test
    @DisplayName("Cenario: cadastro mais lento que o limite de espera | Esperado: desiste e lanca ServicoIndisponivelException")
    void tempoEsgotado() throws IOException {
        CadastroClient cliente = clienteApontandoPara(200, "{\"id\":1,\"nome\":\"x\",\"ativo\":true}",
                (TIMEOUT_SEGUNDOS + 1) * 1000L);

        long inicio = System.currentTimeMillis();
        assertThatThrownBy(() -> cliente.buscarFormaPagamento(1L))
                .isInstanceOf(ServicoIndisponivelException.class);

        // Desistiu no limite, sem esperar a resposta lenta chegar.
        assertThat(System.currentTimeMillis() - inicio).isLessThan((TIMEOUT_SEGUNDOS + 1) * 1000L);
    }

    @Test
    @DisplayName("Cenario: cadastro desligado, porta sem ninguem | Esperado: ServicoIndisponivelException")
    void servicoDesligado() throws IOException {
        int portaLivre;
        try (ServerSocket socket = new ServerSocket(0)) {
            portaLivre = socket.getLocalPort();
        }
        CadastroClient cliente = new CadastroClient(RestClient.builder(),
                "http://localhost:" + portaLivre, TIMEOUT_SEGUNDOS);

        assertThatThrownBy(() -> cliente.buscarPessoa(1L))
                .isInstanceOf(ServicoIndisponivelException.class)
                .hasMessage("O servico cadastro-service nao respondeu. Tente novamente em instantes.");
    }
}
