
import { useState } from "react";
import { login } from "../services/api";
import { salvarSessao } from "../services/auth";
import "../styles/Login.css";

function Login({ entrar, aviso }) {
    const [paraCadastro, setParaCadastro] = useState(false);
    const [usuario, setUsuario] = useState("");
    const [senha, setSenha] = useState("");
    const [senhaVisivel, setSenhaVisivel] = useState(false);
    const [carregando, setCarregando] = useState(false);
    const [erro, setErro] = useState("");
    const [recuperando, setRecuperando] = useState(false);

    function abrirRecuperacao(event) {
        event.preventDefault();
        event.stopPropagation();

        setErro("");
        setRecuperando(true);
    }

    function voltarAoLogin() {
        setErro("");
        setRecuperando(false);
    }

    async function enviarLogin(event) {
        event.preventDefault();

        if (!usuario.trim() || !senha) {
            setErro("Informe usuário e senha.");
            return;
        }

        setCarregando(true);
        setErro("");

        try {
            const sessao = await login(usuario.trim(), senha);
            salvarSessao(sessao);
            await entrar(sessao, paraCadastro);
        } catch (err) {
            setErro(err.message || "Usuário ou senha inválidos.");
        } finally {
            setCarregando(false);
        }
    }

    // TELA DE RECUPERAÇÃO
    if (recuperando) {
        return (
            <div className="login-container">
                <div className="login-card">
                    <h2 className="login-titulo">
                        Recuperar senha
                    </h2>

                    <div className="campo">
                        <input
                            type="text"
                            placeholder="Seu usuário"
                            value={usuario}
                            onChange={(event) =>
                                setUsuario(event.target.value)
                            }
                        />
                    </div>

                    <p className="login-aviso">
                        A recuperação automática de senha ainda não
                        está disponível.
                    </p>

                    <p className="login-aviso">
                        Entre em contato com a gerente para solicitar
                        a redefinição da sua senha.
                    </p>

                    <button
                        type="button"
                        className="botao-entrar"
                        onClick={voltarAoLogin}
                    >
                        VOLTAR AO LOGIN
                    </button>
                </div>
            </div>
        );
    }

    // TELA DE LOGIN
    return (
        <div className="login-container">
            <form className="login-card" onSubmit={enviarLogin}>
                {paraCadastro ? (
                    <>
                        <h2 className="login-titulo">Criar conta</h2>
                        <p className="login-aviso" role="status">
                            Entre com seu usuário e senha de gerente para cadastrar alguém da equipe.
                        </p>
                    </>
                ) : (
                    <div className="usuario-icon">
                        <div className="cabeca"></div>
                        <div className="corpo"></div>
                    </div>
                )}

                <div className="campo">
                    <span className="icone">
                        <svg width="24" height="24"
                            viewBox="0 0 24 24" fill="none">
                            <circle
                                cx="12" cy="8" r="4"
                                stroke="#5B292B" strokeWidth="2"
                            />
                            <path
                                d="M4 21C4 16.6 7.6 14 12 14C16.4 14 20 16.6 20 21"
                                stroke="#5B292B"
                                strokeWidth="2"
                                strokeLinecap="round"
                            />
                        </svg>
                    </span>

                    <input
                        type="text"
                        placeholder="Usuário"
                        value={usuario}
                        onChange={(event) =>
                            setUsuario(event.target.value)
                        }
                        autoComplete="username"
                    />
                </div>

                <div className="campo">
                    <span className="icone">
                        <svg width="24" height="24"
                            viewBox="0 0 24 24" fill="none">
                            <rect
                                x="5" y="10" width="14" height="11"
                                rx="2" stroke="#5B292B" strokeWidth="2"
                            />
                            <path
                                d="M8 10V7C8 4.8 9.8 3 12 3C14.2 3 16 4.8 16 7V10"
                                stroke="#5B292B"
                                strokeWidth="2"
                                strokeLinecap="round"
                            />
                        </svg>
                    </span>

                    <input
                        type={senhaVisivel ? "text" : "password"}
                        placeholder="Senha"
                        value={senha}
                        onChange={(event) =>
                            setSenha(event.target.value)
                        }
                        autoComplete="current-password"
                    />

                    <button
                        type="button"
                        className="mostrar-senha"
                        onClick={() =>
                            setSenhaVisivel(!senhaVisivel)
                        }
                    >
                        {senhaVisivel ? "◉" : "○"}
                    </button>
                </div>

                {aviso && (
                    <p className="login-aviso">{aviso}</p>
                )}

                {erro && (
                    <p className="login-erro" role="alert">
                        {erro}
                    </p>
                )}

                <div className="links-login">
                    <button
                        type="button"
                        className="link-cadastro"
                        disabled={carregando}
                        onClick={abrirRecuperacao}
                    >
                        Esqueceu a senha?
                    </button>

                    <button
                        type="button"
                        className="link-cadastro"
                        disabled={carregando}
                        onClick={() => {
                            setParaCadastro(!paraCadastro);
                            setSenha("");
                            setSenhaVisivel(false);
                            setErro("");
                        }}
                    >
                        {paraCadastro ? "Voltar ao login" : "Criar conta"}
                    </button>
                </div>

                <button
                    type="submit"
                    className="botao-entrar"
                    disabled={carregando}
                >
                    {carregando ? "ENTRANDO..." : paraCadastro ? "CONTINUAR" : "ENTRAR"}
                </button>
            </form>
        </div>
    );
}

export default Login;
