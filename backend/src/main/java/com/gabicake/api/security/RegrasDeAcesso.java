package com.gabicake.api.security;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Set;

import org.springframework.util.AntPathMatcher;

/**
 * Matriz de Autorização (docs/Matriz de Autorização.pdf) em forma de tabela.
 * Regra de ouro: a primeira linha que casar com método + caminho decide.
 * Rota que não casa com nenhuma linha é só do gerente: uma rota nova nasce restrita até a equipe
 * decidir quem pode usá-la e adicionar a linha aqui (antes, ela nascia aberta a qualquer autenticado).
 */
public final class RegrasDeAcesso {

    private static final Set<String> TODOS = Set.of(Perfis.GERENTE, Perfis.FUNCIONARIO);
    private static final Set<String> SO_GERENTE = Set.of(Perfis.GERENTE);

    private record Regra(String metodo, String padrao, Set<String> perfisPermitidos) {
    }

    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    private static final List<Regra> REGRAS = List.of(
            // R001..R010 da matriz
            new Regra("POST", "/clientes/cadastro", TODOS),
            new Regra("GET", "/clientes/busca", TODOS),
            new Regra("GET", "/clientes/{id}", TODOS),
            // Excluir cliente é irreversível: fora da matriz, então fica com o gerente até a equipe decidir
            new Regra("DELETE", "/clientes/{id}", SO_GERENTE),
            new Regra("POST", "/pedidos/cadastro", TODOS),
            new Regra("GET", "/pedidos/consulta", TODOS),
            // PATCH: funcionário pode alterar/marcar atendido; cancelar é só gerente (checado no controller)
            new Regra("PATCH", "/pedidos/{id}", TODOS),
            new Regra("GET", "/pedidos/{id}", TODOS),
            new Regra("GET", "/agenda", TODOS),
            new Regra("GET", "/lembretes/pedidos-proximos", TODOS),
            new Regra("GET", "/financeiro/acesso", SO_GERENTE),
            new Regra("GET", "/configuracao/loja", SO_GERENTE),
            new Regra("PUT", "/configuracao/loja", SO_GERENTE),
            new Regra("GET", "/listar/produtos", TODOS),
            // Fora da matriz (decisão da equipe a confirmar): login obrigatório
            new Regra("POST", "/verificar/entrega", TODOS),
            new Regra("POST", "/usuarios/cadastro", SO_GERENTE),
            new Regra("POST", "/auth/logout", TODOS)
    );

    private RegrasDeAcesso() {
    }

    /**
     * Perfis que podem usar a rota; rota fora da tabela e caminho que não dá para interpretar
     * ficam restritos ao gerente.
     */
    public static Set<String> perfisPermitidos(String metodo, String caminho) {
        String limpo = normalizar(caminho);
        if (limpo == null) {
            return SO_GERENTE;
        }
        for (Regra r : REGRAS) {
            if (r.metodo().equalsIgnoreCase(metodo) && MATCHER.match(r.padrao(), limpo)) {
                return r.perfisPermitidos();
            }
        }
        return SO_GERENTE;
    }

    public static boolean rotaPublica(String metodo, String caminho) {
        if ("OPTIONS".equalsIgnoreCase(metodo)) {
            return true; // preflight de CORS
        }
        String limpo = normalizar(caminho);
        if (limpo == null) {
            return false;
        }
        return ("POST".equalsIgnoreCase(metodo) && "/auth/login".equals(limpo))
                || limpo.equals("/actuator") || limpo.startsWith("/actuator/")
                || limpo.startsWith("/swagger-ui")
                || limpo.startsWith("/v3/api-docs")
                || limpo.equals("/error");
    }

    /**
     * Deixa o caminho do jeito que o Spring MVC o enxerga antes de comparar com as regras.
     * getRequestURI() devolve o texto cru, e o MVC ignora ";parametros" e decodifica %XX:
     * "/financeiro/acesso;x=1" e "/financeiro/%61cesso" chegam no mesmo controller, mas não
     * casariam com "/financeiro/acesso" aqui e cairiam na regra "qualquer autenticado".
     * Devolve null se o caminho não for interpretável.
     */
    static String normalizar(String caminho) {
        if (caminho == null || caminho.isEmpty()) {
            return null;
        }
        try {
            String semParametros = caminho.replaceAll(";[^/]*", "").replaceAll("/{2,}", "/");
            String decodificado = new URI(semParametros).normalize().getPath();
            if (decodificado == null) {
                return null;
            }
            decodificado = decodificado.replaceAll("/{2,}", "/");
            if (decodificado.length() > 1 && decodificado.endsWith("/")) {
                decodificado = decodificado.substring(0, decodificado.length() - 1);
            }
            return decodificado.startsWith("/") ? decodificado : null;
        } catch (URISyntaxException e) {
            return null;
        }
    }
}