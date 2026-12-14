package com.gabicake.api.config;

import java.util.List;
import java.util.Set;

import com.gabicake.api.security.Perfis;
import com.gabicake.api.security.RegrasDeAcesso;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {
    private static final String BEARER = "bearerAuth";

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
                .info(new Info().title("API do Gabi Cake").version("0.2.0")
                        .description("Use o token de POST /auth/login em Authorize. "
                                + "Datas e horários seguem o horário local da loja, sem sufixo de fuso."))
                .components(new Components()
                        .addSecuritySchemes(BEARER, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP).scheme("bearer")));
    }

    @Bean
    public OpenApiCustomizer documentarRotas() {
        return api -> {
            // O Springdoc elimina schemas não referenciados antes de chamar os customizadores.
            api.getComponents().addSchemas("Erro", new ObjectSchema()
                    .addProperty("error", new StringSchema()).addProperty("message", new StringSchema())
                    .required(List.of("error", "message")));
            api.getPaths().forEach((rota, item) -> item.readOperationsMap().forEach((metodo, op) ->
                    documentarOperacao(rota, metodo.name(), op)));
        };
    }

    private static void documentarOperacao(String rota, String verbo, io.swagger.v3.oas.models.Operation op) {
        String caminho = rota.replace("{id}", "1");
        var respostas = op.getResponses();
        if (!RegrasDeAcesso.rotaPublica(verbo, caminho)) {
            op.addSecurityItem(new SecurityRequirement().addList(BEARER));
            erro(respostas, "401", "Sessão ausente, inválida ou expirada");
            if (!RegrasDeAcesso.perfisPermitidos(verbo, caminho).contains(Perfis.FUNCIONARIO)) {
                erro(respostas, "403", "Acesso exclusivo da gerência");
            } else if ("PATCH".equals(verbo)) {
                erro(respostas, "403", "Apenas a gerência pode cancelar pedidos");
            }
        } else if (rota.equals("/auth/login")) {
            erro(respostas, "401", "Credenciais inválidas ou bloqueio temporário");
            erro(respostas, "403", "Usuário sem perfil");
        }
        if (rota.equals("/clientes/busca")) {
            op.setDescription("Nome ou telefone principal ou adicional, com ou sem máscara e DDI +55.");
        }
        if (rota.equals("/financeiro/acesso")) op.setSummary("Consultar a URL da planilha (gerente)");
        if (op.getRequestBody() != null || op.getParameters() != null) {
            erro(respostas, "400", "Parâmetros ou dados inválidos");
        }
        if (rota.endsWith("/{id}") || rota.equals("/pedidos/cadastro") || rota.equals("/financeiro/acesso")
                || (rota.equals("/configuracao/loja") && verbo.equals("GET"))) {
            erro(respostas, "404", "Recurso inexistente ou ainda não configurado");
        }
        if (rota.endsWith("/cadastro") || Set.of("PATCH", "DELETE").contains(verbo)) {
            erro(respostas, "409", "Duplicidade, vínculo ou conflito com regra de negócio");
        }
        if (rota.equals("/verificar/entrega") || rota.equals("/pedidos/cadastro") || verbo.equals("PATCH")) {
            erro(respostas, "422", "Não foi possível localizar o endereço com precisão");
            erro(respostas, "503", "Serviço de localização indisponível");
        }
    }

    private static void erro(ApiResponses respostas, String codigo, String descricao) {
        respostas.addApiResponse(codigo, new ApiResponse().description(descricao).content(new Content()
                .addMediaType("application/json", new MediaType().schema(new Schema<>().$ref("#/components/schemas/Erro")))));
    }
}
