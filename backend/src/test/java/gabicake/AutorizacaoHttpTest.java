package gabicake;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.gabicake.api.exception.GlobalExceptionHandler;
import com.gabicake.api.security.AuthInterceptor;
import com.gabicake.api.security.Perfis;
import com.gabicake.api.security.UsuarioAutenticado;
import com.gabicake.api.service.SessaoService;

/**
 * Passa por uma requisição HTTP de verdade (MockMvc), com o AuthInterceptor e o GlobalExceptionHandler
 * reais. Os controllers são falsos, mas usam as mesmas rotas do sistema.
 */
class AutorizacaoHttpTest {

    private MockMvc mvc;

    @BeforeEach
    void preparar() {
        SessaoService sessoes = new SessaoService(null) {
            @Override
            public Optional<UsuarioAutenticado> validar(String token) {
                if ("token-gerente".equals(token)) {
                    return Optional.of(new UsuarioAutenticado(
                            1, "gabriela", "Gabriela", Set.of(Perfis.GERENTE), 1));
                }
                if ("token-funcionario".equals(token)) {
                    return Optional.of(new UsuarioAutenticado(
                            2, "marina", "Marina", Set.of(Perfis.FUNCIONARIO), null));
                }
                return Optional.empty();
            }
        };

        mvc = MockMvcBuilders.standaloneSetup(new RotasDeTeste())
                .addInterceptors(new AuthInterceptor(sessoes))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    // ---------- login e perfil ----------

    @Test
    void semTokenOuComTokenInvalidoRecebe401() throws Exception {
        assertEquals(401, status(get("/financeiro/acesso", null)));
        assertEquals(401, status(get("/financeiro/acesso", "token-que-nao-existe")));
    }

    @Test
    void gerenteAcessaOFinanceiroEFuncionarioNao() throws Exception {
        assertEquals(200, status(get("/financeiro/acesso", "token-gerente")));
        assertEquals(403, status(get("/financeiro/acesso", "token-funcionario")));
    }

    @Test
    void funcionarioNaoBurlaOFinanceiroMudandoAFormaDoCaminho() throws Exception {
        String[] variacoes = {
            "/financeiro/acesso;x=1",
            "/financeiro/%61cesso",
            "/%66inanceiro/acesso",
            "//financeiro//acesso",
            "/financeiro/./acesso",
            "/pedidos/../financeiro/acesso"
        };

        for (String caminho : variacoes) {
            int resposta = status(get(caminho, "token-funcionario"));
            assertTrue(resposta == 403 || resposta == 404,
                    "funcionário não pode receber 200 em " + caminho + " (veio " + resposta + ")");
        }
    }

    @Test
    void funcionarioConsultaClienteMasSoGerenteExclui() throws Exception {
        assertEquals(200, status(get("/clientes/5", "token-funcionario")));
        assertEquals(403, status(delete("/clientes/5", "token-funcionario")));
        assertEquals(403, status(delete("/clientes/5;x=1", "token-funcionario")));
        assertEquals(200, status(delete("/clientes/5", "token-gerente")));
    }

    @Test
    void rotaNovaForaDaMatrizFicaSoComOGerente() throws Exception {
        assertEquals(403, status(get("/rota-nova", "token-funcionario")));
        assertEquals(200, status(get("/rota-nova", "token-gerente")));
    }

    // ---------- formato dos erros ----------

    @Test
    void erroInesperadoVira500PadronizadoSemVazarODetalhe() throws Exception {
        MvcResult resultado = mvc.perform(get("/pedidos/consulta", "token-gerente")).andReturn();
        String corpo = resultado.getResponse().getContentAsString();

        assertEquals(500, resultado.getResponse().getStatus());
        assertTrue(corpo.contains("INTERNAL_SERVER_ERROR"), corpo);
        assertFalse(corpo.contains("segredo-interno"), corpo);
    }

    @Test
    void parametroComTipoErradoOuAusenteVira400NoFormatoDaApi() throws Exception {
        MvcResult tipoErrado = mvc.perform(
                get("/lembretes/pedidos-proximos?dias=abc", "token-gerente")).andReturn();
        assertEquals(400, tipoErrado.getResponse().getStatus());
        assertTrue(tipoErrado.getResponse().getContentAsString().contains("VALIDATION_ERROR"));

        MvcResult ausente = mvc.perform(
                get("/lembretes/pedidos-proximos", "token-gerente")).andReturn();
        assertEquals(400, ausente.getResponse().getStatus());
        assertTrue(ausente.getResponse().getContentAsString().contains("VALIDATION_ERROR"));
    }

    @Test
    void metodoNaoPermitidoContinuaSendo405() throws Exception {
        MockHttpServletRequestBuilder post =
                MockMvcRequestBuilders.post(URI.create("/financeiro/acesso"))
                        .header("Authorization", "Bearer token-gerente");

        assertEquals(405, status(post));
    }

    // ---------- apoio ----------

    private int status(MockHttpServletRequestBuilder requisicao) throws Exception {
        return mvc.perform(requisicao).andReturn().getResponse().getStatus();
    }

    // URI.create evita que o MockMvc codifique de novo o "%61" e esconda o caso testado
    private static MockHttpServletRequestBuilder get(String caminho, String token) {
        return comToken(MockMvcRequestBuilders.get(URI.create(caminho)), token);
    }

    private static MockHttpServletRequestBuilder delete(String caminho, String token) {
        return comToken(MockMvcRequestBuilders.delete(URI.create(caminho)), token);
    }

    private static MockHttpServletRequestBuilder comToken(MockHttpServletRequestBuilder requisicao, String token) {
        return token == null ? requisicao : requisicao.header("Authorization", "Bearer " + token);
    }

    @RestController
    static class RotasDeTeste {

        @GetMapping("/financeiro/acesso")
        String financeiro() {
            return "ok";
        }

        @GetMapping("/clientes/{id}")
        String cliente(@PathVariable("id") Long id) {
            return "ok";
        }

        @DeleteMapping("/clientes/{id}")
        String excluir(@PathVariable("id") Long id) {
            return "ok";
        }

        @GetMapping("/rota-nova")
        String rotaNova() {
            return "ok";
        }

        @GetMapping("/lembretes/pedidos-proximos")
        String lembretes(@RequestParam("dias") int dias) {
            return "ok";
        }

        @GetMapping("/pedidos/consulta")
        String quebra() {
            throw new IllegalStateException("segredo-interno");
        }
    }
}