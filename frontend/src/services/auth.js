// Sessão do usuário: token e perfil guardados no navegador
const CHAVE = "gabicake.sessao";

export const EVENTO_SESSAO_EXPIRADA = "gabicake:sessao-expirada";

export function salvarSessao({ token = null, id, nome, login, perfis = [], perfil = null }) {
    localStorage.setItem(CHAVE, JSON.stringify({ token, id, nome, login, perfis, perfil }));
}

export function obterSessao() {
    try {
        return JSON.parse(localStorage.getItem(CHAVE));
    } catch {
        return null;
    }
}

export const obterToken = () => obterSessao()?.token ?? null;
export const obterPerfil = () => obterSessao()?.perfil ?? null;
// Sem token a sessão não vale nada: toda chamada protegida daria 401.
export const estaAutenticado = () => {
    const sessao = obterSessao();
    return Boolean(sessao?.id && sessao?.token);
};

export function limparSessao() {
    localStorage.removeItem(CHAVE);
}

// Chamado pelo api.js quando o backend responde 401 numa rota protegida
export function sessaoExpirou() {
    limparSessao();
    window.dispatchEvent(new Event(EVENTO_SESSAO_EXPIRADA));
}