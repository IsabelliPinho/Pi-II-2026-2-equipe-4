import { useState } from "react";
import { cadastrarUsuario } from "../services/api";
import "../styles/Cadastro.css";

function CampoSenha({ nome, rotulo, confirmar = false }) {
    const [visivel, setVisivel] = useState(false);

    return (
        <div>
            <label htmlFor={nome}>{rotulo}</label>
            <div className="cadastro-senha">
                <input
                    id={nome}
                    name={nome}
                    type={visivel ? "text" : "password"}
                    autoComplete="new-password"
                    placeholder={confirmar ? "Repita a senha" : "Mínimo de 8 caracteres"}
                    required
                />
                <button
                    type="button"
                    aria-label={`${visivel ? "Ocultar" : "Mostrar"} ${rotulo.toLowerCase()}`}
                    onClick={() => setVisivel(!visivel)}
                >
                    {visivel ? "Ocultar" : "Mostrar"}
                </button>
            </div>
        </div>
    );
}

function Cadastro({ voltar, sair }) {
    const [erro, setErro] = useState("");
    const [enviando, setEnviando] = useState(false);
    const [criado, setCriado] = useState(null);

    async function cadastrar(evento) {
        evento.preventDefault();
        if (enviando) return;

        const dados = new FormData(evento.currentTarget);
        const nome = dados.get("nome").trim();
        const login = dados.get("login").trim().toLowerCase();
        const senha = dados.get("senha");
        const perfil = dados.get("perfil");

        if (!nome) return setErro("Informe o nome da pessoa.");
        if (!/^[a-z0-9._-]{3,60}$/.test(login)) {
            return setErro("Use de 3 a 60 caracteres no usuário. São aceitos letras sem acento, números, ponto, hífen e sublinhado.");
        }
        if (!senha.trim() || senha.length < 8) {
            return setErro("A senha deve ter pelo menos 8 caracteres e não pode conter apenas espaços.");
        }
        if (new TextEncoder().encode(senha).length > 72) {
            return setErro("A senha ultrapassa 72 bytes. Use uma senha mais curta.");
        }
        if (senha !== dados.get("confirmacao")) {
            return setErro("As senhas não coincidem.");
        }

        setErro("");
        setEnviando(true);
        try {
            const usuario = await cadastrarUsuario({ nome, login, senha, perfil });
            setCriado(usuario.login);
        } catch (e) {
            setErro(e.message || "Não foi possível criar a conta. Tente novamente.");
        } finally {
            setEnviando(false);
        }
    }

    return (
        <main className="cadastro-container">
            <section className="cadastro-card" aria-labelledby="cadastro-titulo">
                <h1 id="cadastro-titulo">{criado ? "Conta criada" : "Criar conta"}</h1>
                {criado ? (
                    <>
                        <p role="status">
                            O usuário <strong>{criado}</strong> já pode entrar no sistema.
                            Sua sessão de gerente continua aberta.
                        </p>
                        <button type="button" className="cadastro-enviar" onClick={sair}>
                            Sair e ir para o login
                        </button>
                        <button type="button" className="cadastro-link" onClick={() => setCriado(null)}>
                            Cadastrar outra conta
                        </button>
                    </>
                ) : (
                    <form onSubmit={cadastrar} onChange={() => setErro("")}>
                        <fieldset disabled={enviando}>
                            <label>
                                Nome completo
                                <input name="nome" autoComplete="off" maxLength={120} required />
                            </label>
                            <label>
                                Usuário
                                <input name="login" autoComplete="off" placeholder="Ex. ana.silva"
                                    autoCapitalize="none" spellCheck={false} maxLength={60} required />
                            </label>
                            <label>
                                Perfil de acesso
                                <select name="perfil" defaultValue="FUNCIONARIO">
                                    <option value="FUNCIONARIO">Funcionário</option>
                                    <option value="GERENTE">Gerente</option>
                                </select>
                            </label>
                            <CampoSenha nome="senha" rotulo="Senha" />
                            <CampoSenha nome="confirmacao" rotulo="Confirmação de senha" confirmar />
                            {erro && <p className="cadastro-erro" role="alert">{erro}</p>}
                            <button type="submit" className="cadastro-enviar">
                                {enviando ? "Cadastrando..." : "Cadastrar"}
                            </button>
                        </fieldset>
                    </form>
                )}
                <button type="button" className="cadastro-link" disabled={enviando} onClick={voltar}>
                    Voltar ao painel
                </button>
            </section>
        </main>
    );
}

export default Cadastro;
