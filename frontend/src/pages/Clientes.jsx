
import { useState, useEffect } from "react";
import "../styles/Clientes.css";

import {
    buscarClientePorId,
    buscarClientes,
    cadastrarCliente,
    consultarPedidos,
    excluirCliente
} from "../services/api";

import { obterPerfil } from "../services/auth";
import { podeExcluirCliente } from "../utils/Permissoes";

const FORM_VAZIO = {
    nome: "",
    telefone: "",
    rua: "",
    numCasa: "",
    bairro: "",
    cep: ""
};

function formatarTelefone(valor) {
    const numeros = valor.replace(/\D/g, "").slice(0, 11);

    if (numeros.length <= 2) {
        return numeros.length ? `(${numeros}` : "";
    }

    if (numeros.length <= 6) {
        return `(${numeros.slice(0, 2)}) ${numeros.slice(2)}`;
    }

    if (numeros.length <= 10) {
        return `(${numeros.slice(0, 2)}) ${numeros.slice(2, 6)}-${numeros.slice(6)}`;
    }

    return `(${numeros.slice(0, 2)}) ${numeros.slice(2, 7)}-${numeros.slice(7)}`;
}

function formatarCep(valor) {
    const numeros = valor.replace(/\D/g, "").slice(0, 8);

    return numeros.length > 5
        ? `${numeros.slice(0, 5)}-${numeros.slice(5)}`
        : numeros;
}

function Clientes({
    abrirDashboard,
    abrirNovoPedido,
    abrirConsultarPedido,
    abrirPendentes,
    abrirFinanceiro,
    abrirClientes,
    abrirAlertas,
    fecharClientes
}) {
    const [termo, setTermo] = useState("");
    const [clientes, setClientes] = useState([]);
    const [carregando, setCarregando] = useState(true);
    const [erro, setErro] = useState("");
    const [tentativa, setTentativa] = useState(0);
    const [contagem, setContagem] = useState(null);

    const [modal, setModal] = useState(null);
    const clienteAtivo = modal?.tipo === "visualizar" ? modal.cliente : null;
    const clienteExcluir = modal?.tipo === "excluir" ? modal.cliente : null;
    const temPedidos = clienteExcluir && (contagem?.[clienteExcluir.id] ?? 0) > 0;
    const [form, setForm] = useState(FORM_VAZIO);
    const [erroModal, setErroModal] = useState("");
    const [ocupado, setOcupado] = useState(false);
    const [aviso, setAviso] = useState("");

    const termoCurto =
        termo.trim().length > 0 && termo.trim().length < 3;

    useEffect(() => {
        let cancelado = false;

        async function carregarContagem() {
            try {
                const pedidos = await consultarPedidos();
                if (cancelado) return;

                const conta = {};

                pedidos.forEach((pedido) => {
                    const idCliente = pedido.idCliente;

                    if (idCliente != null) {
                        conta[idCliente] = (conta[idCliente] ?? 0) + 1;
                    }
                });

                setContagem(conta);
            } catch {
                if (!cancelado) {
                    setContagem(null);
                }
            }
        }

        carregarContagem();

        return () => {
            cancelado = true;
        };
    }, []);

    useEffect(() => {
        const busca = termo.trim();

        if (busca.length > 0 && busca.length < 3) {
            setCarregando(false);
            setErro("");
            setClientes([]);
            return;
        }

        let cancelado = false;

        async function carregarClientes() {
            setCarregando(true);
            setErro("");

            try {
                const dados = await buscarClientes(busca);

                if (!cancelado) {
                    setClientes(Array.isArray(dados) ? dados : []);
                }
            } catch (e) {
                if (!cancelado) {
                    setClientes([]);
                    setErro(
                        e.message || "Não foi possível carregar os clientes."
                    );
                }
            } finally {
                if (!cancelado) {
                    setCarregando(false);
                }
            }
        }

        const espera = setTimeout(carregarClientes, 300);

        return () => {
            cancelado = true;
            clearTimeout(espera);
        };
    }, [termo, tentativa]);

    function tentarNovamente() {
        setTentativa((atual) => atual + 1);
    }

    function abrirCadastro(evento) {
        if (modal) return;
        if (evento) {
            evento.preventDefault();
            evento.stopPropagation();
        }

        window.alert("Clique no botão Cadastrar recebido!");

        setForm({ ...FORM_VAZIO });
        setErroModal("");
        setAviso("");
        setModal({ tipo: "cadastrar" });
    }

    function fecharModal() {
        if (ocupado) return;

        setModal(null);
        setErroModal("");
    }

    function alterarForm(campo, valor) {
        setForm((atual) => ({
            ...atual,
            [campo]: valor
        }));
    }

    async function salvarCadastro(evento) {
        evento.preventDefault();

        if (ocupado) return;

        setErroModal("");

        if (
            !form.nome.trim() ||
            !form.rua.trim() ||
            !form.numCasa.trim() ||
            !form.bairro.trim()
        ) {
            setErroModal("Preencha nome, endereço, número e bairro.");
            return;
        }

        if (form.telefone.replace(/\D/g, "").length < 10) {
            setErroModal("Informe um telefone válido com DDD.");
            return;
        }

        if (!/^\d{5}-\d{3}$/.test(form.cep)) {
            setErroModal("Informe o CEP no formato 00000-000.");
            return;
        }

        setOcupado(true);

        try {
            await cadastrarCliente({
                nome: form.nome.trim(),
                telefones: [form.telefone],
                rua: form.rua.trim(),
                numCasa: form.numCasa.trim(),
                bairro: form.bairro.trim(),
                cep: form.cep
            });

            setModal(null);
            setForm({ ...FORM_VAZIO });
            setAviso("Cliente cadastrado com sucesso.");
            tentarNovamente();
        } catch (e) {
            setErroModal(
                e.codigo === "DUPLICATE_CLIENT"
                    ? "Este cliente já está cadastrado."
                    : e.message || "Não foi possível cadastrar o cliente."
            );
        } finally {
            setOcupado(false);
        }
    }

    async function abrirVisualizar(cliente) {
        if (modal) return;

        setAviso("");
        setErroModal("");
        const janela = { tipo: "visualizar", cliente };
        setModal(janela);

        // Cada abertura tem sua própria referência, mesmo ao reabrir o mesmo cliente.
        try {
            const completo = await buscarClientePorId(cliente.id);
            setModal((atual) =>
                atual === janela
                    ? { ...janela, cliente: { ...cliente, ...completo } }
                    : atual
            );
        } catch (e) {
            const erro = e.message || "Não foi possível carregar os dados do cliente.";
            setModal((atual) => atual === janela ? { ...janela, erro } : atual);
        }
    }

    function abrirExcluir(cliente) {
        if (modal || !podeExcluirCliente(obterPerfil())) return;

        setAviso("");
        setErroModal("");
        const { id, nome } = cliente;
        setModal({ tipo: "excluir", cliente: { id, nome } });
    }

    async function confirmarExclusao() {
        if (ocupado || !clienteExcluir || temPedidos || !podeExcluirCliente(obterPerfil())) return;

        const { id, nome } = clienteExcluir;
        setOcupado(true);
        setErroModal("");

        try {
            await excluirCliente(id);

            setModal(null);
            setAviso(`Cliente ${nome} excluído com sucesso.`);
            tentarNovamente();
        } catch (e) {
            setErroModal(
                e.message || "Não foi possível excluir o cliente."
            );
        } finally {
            setOcupado(false);
        }
    }

    return (
        <div className="clientes-container">
            <main className="clientes-main">
                <h1>Clientes</h1>

                {aviso && (
                    <p className="clientes-aviso" role="status">
                        {aviso}
                    </p>
                )}

                {/* PESQUISA E CADASTRO */}
                <div className="clientes-acoes">
                    <div className="campo-pesquisa">
                        <svg
                            className="icone-pesquisa"
                            viewBox="0 0 24 24"
                            fill="none"
                            stroke="currentColor"
                            strokeWidth="2"
                            aria-hidden="true"
                        >
                            <circle cx="11" cy="11" r="7" />
                            <line
                                x1="16.5"
                                y1="16.5"
                                x2="21"
                                y2="21"
                            />
                        </svg>

                        <input
                            type="text"
                            placeholder="Busque por nome ou telefone"
                            value={termo}
                            onChange={(e) => setTermo(e.target.value)}
                            aria-label="Buscar clientes por nome ou telefone"
                        />
                    </div>

                    <button
                        className="botao-cadastrar"
                        type="button"
                        onClick={(evento) => abrirCadastro(evento)}
                    >
                        <span>Cadastrar</span>

                        <svg
                            className="icone-pessoa"
                            viewBox="0 0 24 24"
                            fill="none"
                            stroke="currentColor"
                            strokeWidth="1.8"
                            strokeLinecap="round"
                            strokeLinejoin="round"
                            aria-hidden="true"
                        >
                            <circle cx="9" cy="8" r="3.5" />
                            <path d="M2.5 20c.8-3.4 3-5.2 6.5-5.2s5.7 1.8 6.5 5.2" />
                            <line x1="18" y1="9" x2="18" y2="16" />
                            <line x1="14.5" y1="12.5" x2="21.5" y2="12.5" />
                        </svg>
                    </button>
                </div>

                {/* TABELA */}
                <div className="tabela-clientes">
                    <div className="tabela-header">
                        <div className="coluna-numero">#</div>
                        <div className="coluna-cliente">Cliente</div>
                        <div className="coluna-contato">Contato</div>

                        <div className="coluna-pedidos">
                            Nº
                            <br />
                            Pedidos
                        </div>

                        <div className="coluna-acoes"></div>
                    </div>

                    {termoCurto && (
                        <p className="estado-clientes" role="status">
                            Digite pelo menos 3 caracteres para pesquisar.
                        </p>
                    )}

                    {carregando && (
                        <p className="estado-clientes" role="status">
                            Carregando clientes...
                        </p>
                    )}

                    {!carregando && erro && (
                        <div
                            className="estado-clientes estado-clientes-erro"
                            role="alert"
                        >
                            <p>{erro}</p>

                            <button
                                type="button"
                                onClick={tentarNovamente}
                            >
                                Tentar novamente
                            </button>
                        </div>
                    )}

                    {!carregando &&
                        !erro &&
                        !termoCurto &&
                        clientes.length === 0 && (
                            <p className="estado-clientes" role="status">
                                Nenhum cliente encontrado.
                            </p>
                        )}

                    {!carregando &&
                        !erro &&
                        !termoCurto &&
                        clientes.map((cliente) => (
                            <div
                                className="cliente-linha"
                                key={cliente.id}
                            >
                                <div className="coluna-numero">
                                    {String(
                                        cliente.id ?? cliente.numero ?? "—"
                                    ).padStart(3, "0")}
                                </div>

                                <div className="coluna-cliente">
                                    {cliente.nome}
                                </div>

                                <div className="coluna-contato">
                                    {cliente.telefones?.[0] ??
                                        cliente.contato ??
                                        "—"}
                                </div>

                                <div className="coluna-pedidos">
                                    {contagem
                                        ? contagem[cliente.id] ?? 0
                                        : "—"}
                                </div>

                                <div className="coluna-acoes">
                                    <button
                                        className="botao-visualizar"
                                        type="button"
                                        title="Visualizar cliente"
                                        aria-label={`Visualizar cliente ${cliente.nome}`}
                                        onClick={() => abrirVisualizar(cliente)}
                                    >
                                        <svg
                                            viewBox="0 0 24 24"
                                            fill="none"
                                            stroke="currentColor"
                                            strokeWidth="1.8"
                                            strokeLinecap="round"
                                            strokeLinejoin="round"
                                            aria-hidden="true"
                                        >
                                            <path d="M2.5 12s3.5-6 9.5-6 9.5 6 9.5 6-3.5 6-9.5 6-9.5-6-9.5-6z" />
                                            <circle cx="12" cy="12" r="2.8" />
                                        </svg>
                                    </button>

                                    {podeExcluirCliente(obterPerfil()) && (
                                        <button
                                            className="botao-excluir"
                                            type="button"
                                            title="Excluir cliente"
                                            aria-label={`Excluir cliente ${cliente.nome}`}
                                            onClick={() => abrirExcluir(cliente)}
                                        >
                                            <svg
                                                viewBox="0 0 24 24"
                                                fill="none"
                                                stroke="currentColor"
                                                strokeWidth="1.8"
                                                strokeLinecap="round"
                                                strokeLinejoin="round"
                                                aria-hidden="true"
                                            >
                                                <polyline points="4 7 20 7" />
                                                <path d="M9 7V4h6v3" />
                                                <path d="M6 7l1 14h10l1-14" />
                                                <line x1="10" y1="11" x2="10" y2="18" />
                                                <line x1="14" y1="11" x2="14" y2="18" />
                                            </svg>
                                        </button>
                                    )}
                                </div>
                            </div>
                        ))}
                </div>
            </main>

            {/* MODAL */}
            {modal && (
                <div
                    className="clientes-modal-fundo"
                    onClick={fecharModal}
                    style={{
                        position: "fixed",
                        inset: 0,
                        zIndex: 9999,
                        display: "flex",
                        alignItems: "center",
                        justifyContent: "center",
                        padding: "20px",
                        background: "rgba(0, 0, 0, 0.45)"
                    }}
                >
                    <div
                        className="clientes-modal"
                        role="dialog"
                        aria-modal="true"
                        onClick={(e) => e.stopPropagation()}
                        style={{
                            position: "relative",
                            zIndex: 10000,
                            width: "min(460px, 100%)",
                            maxHeight: "92vh",
                            overflowY: "auto",
                            padding: "28px",
                            borderRadius: "12px",
                            background: "#ffffff",
                            color: "#5B292B",
                            boxShadow: "0 8px 30px rgba(0, 0, 0, 0.2)"
                        }}
                    >
                        {modal.tipo === "cadastrar" && (
                            <form onSubmit={salvarCadastro}>
                                <h2>Cadastrar cliente</h2>

                                <label>
                                    Nome
                                    <input
                                        value={form.nome}
                                        onChange={(e) =>
                                            alterarForm("nome", e.target.value)
                                        }
                                        disabled={ocupado}
                                    />
                                </label>

                                <label>
                                    Telefone
                                    <input
                                        value={form.telefone}
                                        placeholder="(88) 99999-9999"
                                        onChange={(e) =>
                                            alterarForm(
                                                "telefone",
                                                formatarTelefone(e.target.value)
                                            )
                                        }
                                        disabled={ocupado}
                                    />
                                </label>

                                <label>
                                    Endereço
                                    <input
                                        value={form.rua}
                                        onChange={(e) =>
                                            alterarForm("rua", e.target.value)
                                        }
                                        disabled={ocupado}
                                    />
                                </label>

                                <div className="clientes-modal-linha">
                                    <label>
                                        Número
                                        <input
                                            value={form.numCasa}
                                            onChange={(e) =>
                                                alterarForm("numCasa", e.target.value)
                                            }
                                            disabled={ocupado}
                                        />
                                    </label>

                                    <label>
                                        Bairro
                                        <input
                                            value={form.bairro}
                                            onChange={(e) =>
                                                alterarForm("bairro", e.target.value)
                                            }
                                            disabled={ocupado}
                                        />
                                    </label>
                                </div>

                                <label>
                                    CEP
                                    <input
                                        value={form.cep}
                                        placeholder="00000-000"
                                        onChange={(e) =>
                                            alterarForm(
                                                "cep",
                                                formatarCep(e.target.value)
                                            )
                                        }
                                        disabled={ocupado}
                                    />
                                </label>

                                {erroModal && (
                                    <p className="clientes-modal-erro" role="alert">
                                        {erroModal}
                                    </p>
                                )}

                                <div className="clientes-modal-acoes">
                                    <button
                                        type="button"
                                        onClick={fecharModal}
                                        disabled={ocupado}
                                    >
                                        Cancelar
                                    </button>

                                    <button type="submit" disabled={ocupado}>
                                        {ocupado ? "Salvando..." : "Cadastrar"}
                                    </button>
                                </div>
                            </form>
                        )}

                        {clienteAtivo && (
                            <div>
                                <h2>Dados do cliente</h2>

                                <dl className="clientes-modal-dados">
                                    <dt>Nome</dt>
                                    <dd>{clienteAtivo.nome}</dd>

                                    <dt>Telefone</dt>
                                    <dd>
                                        {clienteAtivo.telefones?.join(", ") || "—"}
                                    </dd>

                                    <dt>Endereço</dt>
                                    <dd>
                                        {clienteAtivo.rua
                                            ? `${clienteAtivo.rua}, ${clienteAtivo.numCasa ?? "s/n"} — ${clienteAtivo.bairro ?? ""}`
                                            : "—"}
                                    </dd>

                                    <dt>CEP</dt>
                                    <dd>{clienteAtivo.cep || "—"}</dd>

                                    <dt>Pedidos</dt>
                                    <dd>
                                        {contagem
                                            ? contagem[clienteAtivo.id] ?? 0
                                            : "—"}
                                    </dd>
                                </dl>

                                {modal.erro && (
                                    <p className="clientes-modal-erro" role="alert">
                                        {modal.erro}
                                    </p>
                                )}

                                <div className="clientes-modal-acoes">
                                    <button type="button" onClick={fecharModal}>
                                        Fechar
                                    </button>
                                </div>
                            </div>
                        )}

                        {clienteExcluir && (
                            <div>
                                <h2>Excluir cliente</h2>

                                <p>
                                    Deseja excluir <strong>{clienteExcluir.nome}</strong>?
                                    Essa ação não pode ser desfeita.
                                </p>

                                {temPedidos && (
                                    <p className="clientes-modal-erro" role="alert">
                                        Este cliente tem {contagem[clienteExcluir.id]}
                                        {" "}pedido(s) vinculado(s) e não pode ser excluído.
                                    </p>
                                )}

                                {erroModal && (
                                    <p className="clientes-modal-erro" role="alert">
                                        {erroModal}
                                    </p>
                                )}

                                <div className="clientes-modal-acoes">
                                    <button
                                        type="button"
                                        onClick={fecharModal}
                                        disabled={ocupado}
                                    >
                                        Cancelar
                                    </button>

                                    <button
                                        type="button"
                                        onClick={confirmarExclusao}
                                        disabled={ocupado || temPedidos}
                                    >
                                        {ocupado ? "Excluindo..." : "Excluir"}
                                    </button>
                                </div>
                            </div>
                        )}
                    </div>
                </div>
            )}
        </div>
    );
}

export default Clientes;
