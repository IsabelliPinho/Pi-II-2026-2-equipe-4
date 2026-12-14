package com.gabicake.api.controller;

import java.math.BigDecimal;
import java.net.URI;
import java.util.Locale;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import com.gabicake.api.entity.ConfiguracaoLojaEntity;
import com.gabicake.api.exception.ApiException;
import com.gabicake.api.repository.ConfiguracaoLojaRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;

@RestController
@RequestMapping("/configuracao/loja")
public class ConfiguracaoLojaController {
    private final ConfiguracaoLojaRepository lojas;

    public ConfiguracaoLojaController(ConfiguracaoLojaRepository lojas) {
        this.lojas = lojas;
    }

    public record Configuracao(
            @Schema(maxLength = 300, requiredMode = Schema.RequiredMode.REQUIRED) String enderecoLoja,
            @Schema(minimum = "-90", maximum = "90") BigDecimal latitude,
            @Schema(minimum = "-180", maximum = "180") BigDecimal longitude,
            @Schema(minimum = "0.001", maximum = "99999.999", requiredMode = Schema.RequiredMode.REQUIRED)
            BigDecimal raioEntregaKm,
            @Schema(minimum = "0", requiredMode = Schema.RequiredMode.REQUIRED) Integer antecedenciaMinimaHoras,
            @Schema(maxLength = 2048, description = "URL HTTPS da planilha ou null para desativar")
            String urlPlanilhaFinanceira) {

        static Configuracao de(ConfiguracaoLojaEntity c) {
            return new Configuracao(c.getEnderecoLoja(), c.getLatitude(), c.getLongitude(),
                    c.getRaioEntregaKm(), c.getAntecedenciaMinimaHoras(), c.getUrlPlanilhaFinanceira());
        }
    }

    @GetMapping
    @Operation(summary = "Consultar a configuração da loja (gerente)")
    public Configuracao consultar() {
        return lojas.buscarConfiguracao().map(Configuracao::de)
                .orElseThrow(() -> ApiException.naoEncontrado("A loja ainda não foi configurada."));
    }

    @PutMapping
    @Transactional
    @Operation(summary = "Substituir a configuração da loja (gerente)",
            description = "Informe as duas coordenadas e configure APP_GEOCODING_KEY para usar o raio em km. "
                    + "Sem coordenadas, vale a lista de bairros. Campos opcionais omitidos são apagados.")
    public Configuracao salvar(@RequestBody Configuracao dados) {
        if (dados.enderecoLoja() == null || dados.enderecoLoja().isBlank()
                || dados.enderecoLoja().strip().length() > 300) {
            throw ApiException.validacao("Informe o endereço da loja com até 300 caracteres.");
        }
        if (dados.antecedenciaMinimaHoras() == null || dados.antecedenciaMinimaHoras() < 0) {
            throw ApiException.validacao("A antecedência mínima em horas deve ser zero ou positiva.");
        }
        BigDecimal raio = dados.raioEntregaKm();
        if (raio == null || raio.signum() <= 0 || raio.compareTo(new BigDecimal("99999.999")) > 0
                || raio.stripTrailingZeros().scale() > 3) {
            throw ApiException.validacao("Informe um raio positivo de até 99999,999 km com até três casas decimais.");
        }
        if ((dados.latitude() == null) != (dados.longitude() == null)
                || invalida(dados.latitude(), 90) || invalida(dados.longitude(), 180)) {
            throw ApiException.validacao("Informe latitude e longitude válidas juntas, com até seis casas decimais.");
        }
        String url = validarUrl(dados.urlPlanilhaFinanceira());
        var loja = lojas.buscarConfiguracao().orElseGet(ConfiguracaoLojaEntity::new);
        loja.setEnderecoLoja(dados.enderecoLoja().strip());
        loja.setLatitude(dados.latitude());
        loja.setLongitude(dados.longitude());
        loja.setRaioEntregaKm(raio);
        loja.setAntecedenciaMinimaHoras(dados.antecedenciaMinimaHoras());
        loja.setUrlPlanilhaFinanceira(url);
        return Configuracao.de(lojas.saveAndFlush(loja));
    }

    private static boolean invalida(BigDecimal valor, int limite) {
        return valor != null && (valor.abs().compareTo(BigDecimal.valueOf(limite)) > 0
                || valor.stripTrailingZeros().scale() > 6);
    }

    private static String validarUrl(String valor) {
        if (valor == null || valor.isBlank()) return null;
        String url = valor.strip();
        try {
            URI uri = URI.create(url);
            if (url.length() <= 2048 && "https".equalsIgnoreCase(uri.getScheme())
                    && uri.getHost() != null && !uri.getHost().startsWith("[")
                    && uri.getUserInfo() == null && uri.getPort() != 0 && uri.getPort() <= 65535
                    && !uri.getRawAuthority().endsWith(":")
                    && !url.toUpperCase(Locale.ROOT).contains("/EXEMPLO-ID")) {
                return url;
            }
        } catch (IllegalArgumentException ignored) {
            // A mensagem de validação não deve incluir a URL recebida.
        }
        throw ApiException.validacao("Informe a URL HTTPS válida da planilha financeira.");
    }
}
