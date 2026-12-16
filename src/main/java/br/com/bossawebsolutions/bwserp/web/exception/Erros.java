package br.com.bossawebsolutions.bwserp.web.exception;

import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.exception.LimiteContaPublicaException;
import br.com.bossawebsolutions.bwserp.application.exception.LimiteLoginException;
import br.com.bossawebsolutions.bwserp.application.exception.StripeIndisponivelException;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import jakarta.persistence.OptimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpMediaTypeException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class Erros {

    private static final Logger LOG = LoggerFactory.getLogger(Erros.class);

    public static ProblemDetail problema(int status, String code, String detail) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatusCode.valueOf(status), detail);
        p.setTitle(HttpStatus.valueOf(status).getReasonPhrase());
        p.setProperty("code", code);
        return p;
    }

    @ExceptionHandler(RegraException.class)
    ResponseEntity<ProblemDetail> regra(RegraException e) {
        int status = switch(e.tipo) {
            case VALIDACAO ->
                400;
            case CONFLITO ->
                409;
            case NAO_ENCONTRADO ->
                404;
            case ACESSO_NEGADO ->
                403;
        };
        return ResponseEntity.status(status).body(problema(status, e.code, e.getMessage()));
    }

    @ExceptionHandler(StripeIndisponivelException.class)
    ResponseEntity<ProblemDetail> stripeIndisponivel() {
        return ResponseEntity.status(503).body(problema(503, "STRIPE_INDISPONIVEL", "Cobrança temporariamente indisponível."));
    }

    @ExceptionHandler(AutenticacaoException.class)
    ResponseEntity<ProblemDetail> autenticacao(AutenticacaoException e) {
        return ResponseEntity.status(401).header(HttpHeaders.WWW_AUTHENTICATE, "Bearer").body(problema(401, e.code,
                e.getMessage()));
    }

    @ExceptionHandler(LimiteLoginException.class)
    ResponseEntity<ProblemDetail> limiteLogin(LimiteLoginException e) {
        return ResponseEntity.status(429).body(problema(429, "LIMITE_LOGIN", e.getMessage()));
    }

    @ExceptionHandler(LimiteContaPublicaException.class)
    ResponseEntity<ProblemDetail> limiteContaPublica(LimiteContaPublicaException e) {
        return ResponseEntity.status(429).body(problema(429, "LIMITE_CONTA_PUBLICA", e.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ProblemDetail> validacao(MethodArgumentNotValidException e) {
        var p = problema(400, "VALIDACAO", "Revise os campos informados.");
        Map<String, String> fields = new TreeMap<>();
        e.getBindingResult().getFieldErrors().forEach(f -> fields.put(f.getField(), f.getDefaultMessage()));
        p.setProperty("fieldErrors", fields);
        return ResponseEntity.badRequest().body(p);
    }

    @ExceptionHandler({ ConstraintViolationException.class, MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class, MissingRequestHeaderException.class,
            MissingServletRequestParameterException.class })
    ResponseEntity<ProblemDetail> invalido(Exception e) {
        return ResponseEntity.badRequest().body(problema(400, "REQUISICAO_INVALIDA", "Requisição inválida."));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ProblemDetail> proibido() {
        return ResponseEntity.status(403).body(problema(403, "ACESSO_NEGADO", "Operação não permitida."));
    }

    @ExceptionHandler({ DataIntegrityViolationException.class, ConcurrencyFailureException.class,
            OptimisticLockException.class })
    ResponseEntity<ProblemDetail> conflito(Exception e) {
        return ResponseEntity.status(409).body(problema(409, "CONFLITO",
                "Operação em conflito. Consulte o estado atual e tente novamente."));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ProblemDetail> rotaAusente() {
        return ResponseEntity.status(404).body(problema(404, "NAO_ENCONTRADO", "Rota não encontrada."));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ProblemDetail> metodoInvalido(HttpRequestMethodNotSupportedException e) {
        return ResponseEntity.status(405).headers(e.getHeaders()).body(problema(405, "METODO_INVALIDO",
                "Método não permitido."));
    }

    @ExceptionHandler({ HttpMediaTypeNotSupportedException.class, HttpMediaTypeNotAcceptableException.class })
    ResponseEntity<ProblemDetail> negociacao(HttpMediaTypeException e, HttpServletRequest request) {
        int status = e.getStatusCode().value();
        var resposta = ResponseEntity.status(status).headers(e.getHeaders());
        if (!aceitaProblemJson(request)) {
            // Sem corpo quando o consumidor não aceita a representação de erro.
            return resposta.build();
        }
        String code = status == 415 ? "TIPO_MIDIA_NAO_SUPORTADO" : "MIDIA_NAO_ACEITAVEL";
        String detail = status == 415 ? "Tipo de conteúdo não suportado." : "Representação não aceitável.";
        return resposta.contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problema(status, code, detail));
    }

    private boolean aceitaProblemJson(HttpServletRequest request) {
        try {
            var aceitos = MediaType.parseMediaTypes(Collections.list(request.getHeaders(HttpHeaders.ACCEPT)));
            if (aceitos.isEmpty()) {
                return true;
            }
            var compativeis = new ArrayList<>(aceitos.stream()
                    .filter(tipo -> tipo.isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)).toList());
            compativeis.sort(Comparator.comparing(MediaType::isWildcardType)
                    .thenComparing(MediaType::isWildcardSubtype));
            // A regra mais específica prevalece, inclusive quando proíbe com q=0.
            return !compativeis.isEmpty() && compativeis.getFirst().getQualityValue() > 0;
        } catch (InvalidMediaTypeException e) {
            return false;
        }
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> interno(Exception e, HttpServletRequest request) {
        String eventId = UUID.randomUUID().toString();
        Object handler = request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE);
        String operacao = handler instanceof HandlerMethod metodo ? metodo.getBeanType()
                .getName() + "#" + metodo.getMethod().getName() : "indisponivel";
        // Não passar o Throwable: mensagens, causas e frames podem conter dados sensíveis.
        LOG.error("Falha inesperada eventId={} tipo={} operacao={}", eventId, e.getClass().getName(), operacao);
        var resposta = problema(500, "ERRO_INTERNO", "Não foi possível concluir a operação.");
        resposta.setProperty("eventId", eventId);
        return ResponseEntity.internalServerError().body(resposta);
    }
}
