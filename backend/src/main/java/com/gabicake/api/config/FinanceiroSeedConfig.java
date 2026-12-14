package com.gabicake.api.config;

import java.math.BigDecimal;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gabicake.api.entity.ConfiguracaoLojaEntity;
import com.gabicake.api.repository.ConfiguracaoLojaRepository;

@Configuration
public class FinanceiroSeedConfig {

    private static final String URL_PLANILHA = "https://docs.google.com/spreadsheets/d/1iQ5Ah4cHxp4I8kPYx6InN-H6ikg894RItZ8xTlMkJNg/edit?usp=sharing";

    @Bean
    CommandLineRunner inicializarPlanilhaFinanceira(ConfiguracaoLojaRepository repository) {
        return args -> {
            ConfiguracaoLojaEntity config = repository.buscarConfiguracao().orElseGet(() -> {
                ConfiguracaoLojaEntity nova = new ConfiguracaoLojaEntity();
                nova.setEnderecoLoja("Rua Dom Pedro II, 1761, Crateús - CE, 63700-615");
                nova.setRaioEntregaKm(new BigDecimal("15.000"));
                nova.setAntecedenciaMinimaHoras(24);
                return nova;
            });

            if (config.getUrlPlanilhaFinanceira() == null || config.getUrlPlanilhaFinanceira().isBlank()) {
                config.setUrlPlanilhaFinanceira(URL_PLANILHA);
                repository.save(config);
            }
        };
    }
}