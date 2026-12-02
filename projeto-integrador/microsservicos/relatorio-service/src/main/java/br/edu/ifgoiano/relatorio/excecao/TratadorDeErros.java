package br.edu.ifgoiano.relatorio.excecao;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Tratamento de erros do servico de relatorios, no mesmo formato dos outros
 * servicos. E menor porque aqui nao ha corpo de requisicao nem banco: os erros
 * possiveis sao parametro invalido e dependencia fora do ar.
 */
@RestControllerAdvice
public class TratadorDeErros {

    private static final Logger log = LoggerFactory.getLogger(TratadorDeErros.class);

    /** Nenhum dos servicos de contas respondeu: nao ha relatorio possivel. */
    @ExceptionHandler(ServicoIndisponivelException.class)
    public ResponseEntity<ErroResposta> tratarServicoIndisponivel(ServicoIndisponivelException e,
                                                                  HttpServletRequest requisicao) {
        log.error("Dependencia indisponivel ({}) em {}", e.getServico(), requisicao.getRequestURI());
        return construir(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage(), requisicao);
    }

    @ExceptionHandler(RequisicaoInvalidaException.class)
    public ResponseEntity<ErroResposta> tratarRequisicaoInvalida(RequisicaoInvalidaException e,
                                                                 HttpServletRequest requisicao) {
        return construir(HttpStatus.BAD_REQUEST, e.getMessage(), requisicao);
    }

    /** Data em formato errado na URL, como ?de=ontem: 400. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErroResposta> tratarTipoInvalido(MethodArgumentTypeMismatchException e,
                                                           HttpServletRequest requisicao) {
        return construir(HttpStatus.BAD_REQUEST,
                "O parametro '" + e.getName() + "' recebeu um valor invalido.", requisicao);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErroResposta> tratarErroInesperado(Exception e, HttpServletRequest requisicao) {
        log.error("Erro nao tratado em {}", requisicao.getRequestURI(), e);
        return construir(HttpStatus.INTERNAL_SERVER_ERROR,
                "Erro interno no servidor. Consulte o log da aplicacao.", requisicao);
    }

    private ResponseEntity<ErroResposta> construir(HttpStatus status, String mensagem, HttpServletRequest requisicao) {
        ErroResposta corpo = new ErroResposta(status.value(), status.getReasonPhrase(),
                mensagem, requisicao.getRequestURI());
        return ResponseEntity.status(status).body(corpo);
    }
}
