package com.gabicake.api.controller;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.gabicake.api.entity.ConfiguracaoLojaEntity;
import com.gabicake.api.exception.ApiException;
import com.gabicake.api.repository.ConfiguracaoLojaRepository;

@RestController
@RequestMapping("/financeiro")
public class FinanceiroController {

    private final ConfiguracaoLojaRepository configuracoes;

    public FinanceiroController(ConfiguracaoLojaRepository configuracoes) {
        this.configuracoes = configuracoes;
    }

    @GetMapping("/acesso")
    public Map<String, String> acessarPlanilha() {
        String url = configuracoes.buscarConfiguracao()
                .map(ConfiguracaoLojaEntity::getUrlPlanilhaFinanceira)
                .filter(valor -> !valor.isBlank())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PLANILHA_INDISPONIVEL",
                        "Não foi possível acessar a planilha financeira."));
        return Map.of("url", url);
    }
}
