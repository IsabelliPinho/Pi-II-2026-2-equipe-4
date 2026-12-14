
// Módulo único de chamadas ao backend

import { obterToken, sessaoExpirou } from "./auth.js";

export const BASE_URL = import.meta.env.VITE_API_URL ?? "/api";

export class ApiError extends Error {
    constructor(status, codigo, message) {
        super(message);
        this.status = status;
        this.codigo = codigo;
    }
}

// Requisição padrão ao backend
async function request(path, { semToken = false, headers, ...options } = {}) {
    let resposta;

    const cabecalhos = {
        "Content-Type": "application/json",
        ...headers
    };

    const token = obterToken();

    if (token && !semToken) {
        cabecalhos.Authorization = `Bearer ${token}`;
    }

    try {
        resposta = await fetch(`${BASE_URL}${path}`, {
            ...options,
            headers: cabecalhos
        });
    } catch {
        throw new ApiError(
            0,
            "REDE",
            "Não foi possível conectar ao servidor."
        );
    }

    if (!resposta.ok) {
        const corpo = await resposta.json().catch(() => ({}));

        // 401 em rota protegida = sessão expirada ou token inválido
        if (resposta.status === 401 && !semToken) {
            sessaoExpirou();
        }

        throw new ApiError(
            resposta.status,
            corpo.error ?? "ERRO",
            corpo.message ?? "Não foi possível concluir a operação."
        );
    }

    return resposta.status === 204 ? null : resposta.json();
}

/* =========================================================
   AUTENTICAÇÃO
========================================================= */

// POST /auth/login
export const login = (usuario, senha) =>
    request("/auth/login", {
        method: "POST",
        semToken: true,
        body: JSON.stringify({
            login: usuario,
            senha
        })
    });

// POST /usuarios/cadastro — requer sessão de gerente
export const cadastrarUsuario = ({ nome, login, senha, perfil }) =>
    request("/usuarios/cadastro", {
        method: "POST",
        body: JSON.stringify({ nome, login, senha, perfil })
    });

/* =========================================================
   RECUPERAÇÃO DE SENHA
========================================================= */

// POST /auth/recuperar-senha
export const recuperarSenha = (usuario) =>
    request("/auth/recuperar-senha", {
        method: "POST",
        semToken: true,
        body: JSON.stringify({ usuario })
    });

/* =========================================================
   CLIENTES
========================================================= */

// RF002 - Busca clientes
export const buscarClientes = (busca = "") =>
    request(`/clientes/busca?busca=${encodeURIComponent(busca)}`);

// RF001 - Cadastro de clientes
export const cadastrarCliente = (cliente) =>
    request("/clientes/cadastro", {
        method: "POST",
        body: JSON.stringify(cliente)
    });

/* =========================================================
   PEDIDOS
========================================================= */

// RF003 - Consulta pedidos
export const consultarPedidos = ({ status, inicio, fim } = {}) => {
    const params = new URLSearchParams();

    if (status) {
        params.set("status", status);
    }

    if (inicio) {
        params.set("inicio", inicio);
    }

    if (fim) {
        params.set("fim", fim);
    }

    const qs = params.toString();

    return request(`/pedidos/consulta${qs ? `?${qs}` : ""}`);
};

// RF006 - Consulta a agenda de pedidos por data
// GET /agenda?data=YYYY-MM-DD
export const buscarAgenda = (data) =>
    request(`/agenda?data=${encodeURIComponent(data)}`);

// RF003 - Busca pedido por ID
export const buscarPedido = (id) =>
    request(`/pedidos/${id}`);

// RF004, RF007, RF009 - Atualiza pedido
export const atualizarPedido = (id, alteracoes) =>
    request(`/pedidos/${id}`, {
        method: "PATCH",
        body: JSON.stringify(alteracoes)
    });

// RF003 - Cadastro de pedido
export const cadastrarPedido = (pedido) =>
    request("/pedidos/cadastro", {
        method: "POST",
        body: JSON.stringify(pedido)
    });

/* =========================================================
   PRODUTOS
========================================================= */

// RF003 - Lista produtos
export const listarProdutos = () =>
    request("/listar/produtos");

/* =========================================================
   CONTROLE FINANCEIRO
========================================================= */

// GET /financeiro/acesso
export const obterAcessoFinanceiro = () =>
    request("/financeiro/acesso");

// RF011 - Verifica se o endereço esta dentro da area de entrega
export const verificarEntrega = (endereco) =>
    request("/verificar/entrega", {
        method: "POST",
        body: JSON.stringify(endereco)
    });

// POST /auth/logout - revoga a sessão no servidor
export const logout = () => request("/auth/logout", { method: "POST" });

// Dados completos de um cliente
export const buscarClientePorId = (id) => request(`/clientes/${id}`);

// Exclusão de cliente (falha com 409 se houver pedidos vinculados)
export const excluirCliente = (id) =>
    request(`/clientes/${id}`, { method: "DELETE" });