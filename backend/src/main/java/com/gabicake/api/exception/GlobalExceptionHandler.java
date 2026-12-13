/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package com.gabicake.api.exception;

/**
 *
 * @author Sanara Carvalho
 */

import java.sql.SQLException;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Toda resposta de erro da API sai no formato { "error": "...", "message": "..." },
 * que é o que o front lê. Nada de stack trace ou SQL vaza para o cliente.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // SQLSTATE do PostgreSQL (e do H2) que indicam dado inválido enviado pelo cliente
    private static final Set<String> ESTADOS_DADO_INVALIDO =
            Set.of("23514", "23502", "22001", "22003", "22P02");

    // puxa o status e código definidos na própria exceção
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApiException(ApiException ex) {
        return ResponseEntity
                .status(ex.getStatus())
                .body(new ErrorResponse(ex.getCodigo(), ex.getMessage()));
    }

    // HTTP 400 - Validação de campos de formulário (DTO)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        String msg = ex.getBindingResult().getFieldErrors().isEmpty()
                ? "Requisição inválida."
                : ex.getBindingResult().getFieldErrors().get(0).getDefaultMessage();
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(new ErrorResponse("REQUISICAO_INVALIDA", msg));
    }

    // HTTP 400 - JSON malformado, vazio ou com tipo errado (ex.: data fora do formato)
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleCorpoIlegivel(HttpMessageNotReadableException ex) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(new ErrorResponse("VALIDATION_ERROR",
                        "Corpo da requisição ausente ou inválido. Confira o JSON e o formato dos campos."));
    }

    // HTTP 400 - parâmetro de URL com tipo errado (ex.: /lembretes/pedidos-proximos?dias=abc)
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTipoDeParametro(MethodArgumentTypeMismatchException ex) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(new ErrorResponse("VALIDATION_ERROR",
                        "O parâmetro '" + ex.getName() + "' tem um valor inválido."));
    }

    // HTTP 401 - Não Autorizado
    @ExceptionHandler(SecurityException.class)
    public ResponseEntity<ErrorResponse> handleUnauthorized(SecurityException ex) {
        String msg = ex.getMessage() != null ? ex.getMessage() : "Acesso não autorizado.";
        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(new ErrorResponse("NAO_AUTORIZADO", msg));
    }

    // Violação de constraint que nenhuma regra do serviço tratou: o banco é a última barreira.
    // Os códigos seguem o contrato da API: VALIDATION_ERROR, BUSINESS_RULE_VIOLATION, INTERNAL_SERVER_ERROR...
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleIntegridade(DataIntegrityViolationException ex) {
        String estado = estadoSql(ex);
        if ("23505".equals(estado)) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ErrorResponse("BUSINESS_RULE_VIOLATION", "Já existe um registro com esses dados."));
        }
        if ("23503".equals(estado)) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ErrorResponse("BUSINESS_RULE_VIOLATION",
                            "Operação não permitida: o registro está ligado a outros dados."));
        }
        if (estado != null && ESTADOS_DADO_INVALIDO.contains(estado)) {
            log.warn("Dado recusado pelo banco (SQLSTATE {}): {}", estado, ex.getMostSpecificCause().getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new ErrorResponse("VALIDATION_ERROR", "Verifique os dados informados."));
        }
        log.error("Violação de integridade não prevista (SQLSTATE {})", estado, ex);
        return respostaInterna();
    }

    /**
     * Rede de segurança. Erros próprios do Spring MVC (rota inexistente, método não permitido,
     * cabeçalho ou parâmetro ausente...) já trazem o status certo e só ganham o nosso formato;
     * o resto é bug nosso: vira 500 genérico e o detalhe vai para o log, não para o cliente.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleInesperado(Exception ex) {
        if (ex instanceof org.springframework.web.ErrorResponse doSpring) {
            HttpStatusCode status = doSpring.getStatusCode();
            if (status.is5xxServerError()) {
                log.error("Erro de servidor do framework", ex);
                return respostaInterna();
            }
            String detalhe = doSpring.getBody().getDetail();
            String mensagem = (detalhe == null || detalhe.isBlank()) ? "Requisição inválida." : detalhe;
            String codigo = status.value() == 404 ? "NOT_FOUND" : "VALIDATION_ERROR";
            return ResponseEntity.status(status).body(new ErrorResponse(codigo, mensagem));
        }
        log.error("Erro inesperado", ex);
        return respostaInterna();
    }

    private ResponseEntity<ErrorResponse> respostaInterna() {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ErrorResponse("INTERNAL_SERVER_ERROR",
                        "Erro interno do servidor. Tente novamente em instantes."));
    }

    private static String estadoSql(Throwable erro) {
        for (Throwable atual = erro; atual != null; atual = atual.getCause()) {
            if (atual instanceof SQLException sql && sql.getSQLState() != null) {
                return sql.getSQLState();
            }
        }
        return null;
    }
}