
import { useEffect, useState } from "react";
import "../styles/DetalhePedido.css";

import {
    atualizarPedido,
    buscarClientes,
    buscarPedido,
    listarProdutos
} from "../services/api";

import {
    STATUS,
    diasAte,
    formatarData,
    formatarDia
} from "../utils/Pedidos";

// Prepara a data recebida da API para o input datetime-local.
function prepararDataEdicao(data) {
    if (!data) return "";

    const valor = String(data);

    if (valor.length >= 16 && valor.includes("T")) {
        return valor.slice(0, 16);
    }

    return `${valor.slice(0, 10)}T15:00`;
}

function DetalhePedido({
    idPedido,
    voltarDashboard,
    abrirNovoPedido,
    abrirConsultarPedido,
    abrirPendentes,
    abrirFinanceiro,
    abrirClientes,
    abrirAlertas
}) {
    const [pedido, setPedido] = useState(null);
    const [cliente, setCliente] = useState(null);
    const [produtos, setProdutos] = useState({});

    const [carregando, setCarregando] = useState(Boolean(idPedido));
    const [erro, setErro] = useState("");

    const [editando, setEditando] = useState(false);
    const [salvando, setSalvando] = useState(false);
    const [erroEdicao, setErroEdicao] = useState("");
    const [avisoEdicao, setAvisoEdicao] = useState("");

    const [dadosEdicao, setDadosEdicao] = useState({
        dataPrevista: "",
        formaEntrega: "RETIRADA",
        entregaRua: "",
        entregaNumCasa: "",
        entregaBairro: "",
        entregaCep: ""
    });

    // RF003: GET /pedidos/{id}, além dos dados de cliente e produtos.
    useEffect(() => {
        if (!idPedido) {
            setPedido(null);
            setCliente(null);
            setProdutos({});
            setCarregando(false);
            return;
        }

        let ativo = true;

        setCarregando(true);
        setErro("");
        setEditando(false);
        setAvisoEdicao("");

        Promise.all([
            buscarPedido(idPedido),
            buscarClientes("").catch(() => []),
            listarProdutos().catch(() => [])
        ])
            .then(([ped, clientes, listaProdutos]) => {
                if (!ativo) return;

                setPedido(ped);

                const clienteEncontrado = clientes.find(
                    (c) => c.id === ped.idCliente
                );

                setCliente(clienteEncontrado ?? null);

                const mapa = {};

                listaProdutos.forEach((produto) => {
                    mapa[produto.id ?? produto.idProduto] = produto.nome;
                });

                setProdutos(mapa);

                setDadosEdicao({
                    dataPrevista: prepararDataEdicao(ped.dataPrevista),
                    formaEntrega: ped.formaEntrega ?? "RETIRADA",
                    entregaRua: ped.entregaRua ?? "",
                    entregaNumCasa: ped.entregaNumCasa ?? "",
                    entregaBairro: ped.entregaBairro ?? "",
                    entregaCep: ped.entregaCep ?? ""
                });
            })
            .catch((e) => {
                if (ativo) {
                    setErro(e.message);
                }
            })
            .finally(() => {
                if (ativo) {
                    setCarregando(false);
                }
            });

        return () => {
            ativo = false;
        };
    }, [idPedido]);

    const status = pedido
        ? STATUS[pedido.statusPedido]
        : null;

    const dias = pedido?.dataPrevista
        ? diasAte(pedido.dataPrevista)
        : null;

    const venceTexto =
        dias === null
            ? "—"
            : dias < 0
                ? "Atrasado"
                : dias === 0
                    ? "Vence hoje"
                    : `Vence em ${dias} dia(s)`;

    // Atualiza os campos do formulário.
    function alterarCampo(campo, valor) {
        setDadosEdicao((atual) => ({
            ...atual,
            [campo]: valor
        }));
    }

    // Abre o formulário com os dados atuais do pedido.
    function iniciarEdicao() {
        if (!pedido) return;

        setDadosEdicao({
            dataPrevista: prepararDataEdicao(pedido.dataPrevista),
            formaEntrega: pedido.formaEntrega ?? "RETIRADA",
            entregaRua: pedido.entregaRua ?? "",
            entregaNumCasa: pedido.entregaNumCasa ?? "",
            entregaBairro: pedido.entregaBairro ?? "",
            entregaCep: pedido.entregaCep ?? ""
        });

        setErroEdicao("");
        setAvisoEdicao("");
        setEditando(true);
    }

    // Cancela a edição e restaura os valores originais.
    function cancelarEdicao() {
        if (!pedido) return;

        setDadosEdicao({
            dataPrevista: prepararDataEdicao(pedido.dataPrevista),
            formaEntrega: pedido.formaEntrega ?? "RETIRADA",
            entregaRua: pedido.entregaRua ?? "",
            entregaNumCasa: pedido.entregaNumCasa ?? "",
            entregaBairro: pedido.entregaBairro ?? "",
            entregaCep: pedido.entregaCep ?? ""
        });

        setEditando(false);
        setErroEdicao("");
    }

    // RF004: PATCH /pedidos/{id}.
    async function salvarEdicao(evento) {
        evento.preventDefault();

        if (!pedido || !idPedido) return;

        if (!dadosEdicao.dataPrevista) {
            setErroEdicao("Informe a data e o horário previstos.");
            return;
        }

        if (
            dadosEdicao.formaEntrega === "ENTREGA" &&
            (
                !dadosEdicao.entregaRua.trim() ||
                !dadosEdicao.entregaNumCasa.trim() ||
                !dadosEdicao.entregaBairro.trim() ||
                !dadosEdicao.entregaCep.trim()
            )
        ) {
            setErroEdicao(
                "Preencha rua, número, bairro e CEP para a entrega."
            );
            return;
        }

        setSalvando(true);
        setErroEdicao("");
        setAvisoEdicao("");

        const alteracoes = {
            dataPrevista: `${dadosEdicao.dataPrevista}:00`,
            formaEntrega: dadosEdicao.formaEntrega,
            entregaRua:
                dadosEdicao.formaEntrega === "ENTREGA"
                    ? dadosEdicao.entregaRua.trim()
                    : null,
            entregaNumCasa:
                dadosEdicao.formaEntrega === "ENTREGA"
                    ? dadosEdicao.entregaNumCasa.trim()
                    : null,
            entregaBairro:
                dadosEdicao.formaEntrega === "ENTREGA"
                    ? dadosEdicao.entregaBairro.trim()
                    : null,
            entregaCep:
                dadosEdicao.formaEntrega === "ENTREGA"
                    ? dadosEdicao.entregaCep.trim()
                    : null
        };

        try {
            const resposta = await atualizarPedido(
                idPedido,
                alteracoes
            );

            // Atualiza a tela com os dados enviados.
            // Se a API retornar o pedido atualizado, também aproveita a resposta.
            setPedido((atual) => ({
                ...atual,
                ...alteracoes,
                ...(resposta && typeof resposta === "object"
                    ? resposta
                    : {})
            }));

            setEditando(false);
            setAvisoEdicao("Pedido atualizado com sucesso.");
        } catch (e) {
            setErroEdicao(
                e.message || "Não foi possível atualizar o pedido."
            );
        } finally {
            setSalvando(false);
        }
    }

    return (
        <div className="detalhe-pedido-container">

            {/* CABEÇALHO */}
            <header className="detalhe-pedido-header">
                <div className="detalhe-logo">
                    <div className="detalhe-logo-circulo">
                        <span>GM</span>
                    </div>
                </div>

                <button
                    className="detalhe-fechar"
                    onClick={voltarDashboard}
                    aria-label="Fechar"
                >
                    <svg
                        viewBox="0 0 24 24"
                        fill="none"
                        stroke="currentColor"
                        strokeWidth="1.7"
                        strokeLinecap="round"
                    >
                        <line x1="6" y1="6" x2="18" y2="18" />
                        <line x1="18" y1="6" x2="6" y2="18" />
                    </svg>
                </button>
            </header>

            {/* CONTEÚDO */}
            <main className="detalhe-pedido-main">
                <h1>Detalhes do Pedido</h1>

                <div className="titulo-pedido">
                    {pedido
                        ? `Pedido #${String(pedido.id).padStart(3, "0")}`
                        : "Pedido"}
                </div>

                {!idPedido && (
                    <p className="detalhe-estado">
                        Nenhum pedido selecionado. Abra um pedido pela tela
                        Pendentes ou Consultar Pedido.
                    </p>
                )}

                {idPedido && carregando && (
                    <p className="detalhe-estado">
                        Carregando...
                    </p>
                )}

                {idPedido && !carregando && erro && (
                    <p className="detalhe-estado detalhe-erro">
                        {erro}
                    </p>
                )}

                {avisoEdicao && (
                    <p className="detalhe-aviso detalhe-sucesso" role="status">
                        {avisoEdicao}
                    </p>
                )}

                {pedido && (
                    <>
                        <button
                            className="botao-editar-pedido"
                            type="button"
                            onClick={
                                editando
                                    ? cancelarEdicao
                                    : iniciarEdicao
                            }
                            disabled={salvando}
                        >
                            {editando ? "Cancelar edição" : "Editar"}
                        </button>

                        {/* FORMULÁRIO DE EDIÇÃO */}
                        {editando && (
                            <section className="card-detalhe formulario-edicao">
                                <h2>Editar informações do pedido</h2>

                                <form onSubmit={salvarEdicao}>
                                    <div className="campo-edicao">
                                        <label htmlFor="data-prevista-edicao">
                                            Data e horário previstos
                                        </label>

                                        <input
                                            id="data-prevista-edicao"
                                            type="datetime-local"
                                            value={dadosEdicao.dataPrevista}
                                            onChange={(e) =>
                                                alterarCampo(
                                                    "dataPrevista",
                                                    e.target.value
                                                )
                                            }
                                            required
                                        />
                                    </div>

                                    <div className="campo-edicao">
                                        <label htmlFor="forma-entrega-edicao">
                                            Forma de atendimento
                                        </label>

                                        <select
                                            id="forma-entrega-edicao"
                                            value={dadosEdicao.formaEntrega}
                                            onChange={(e) =>
                                                alterarCampo(
                                                    "formaEntrega",
                                                    e.target.value
                                                )
                                            }
                                        >
                                            <option value="RETIRADA">
                                                Retirada
                                            </option>

                                            <option value="ENTREGA">
                                                Entrega
                                            </option>
                                        </select>
                                    </div>

                                    {dadosEdicao.formaEntrega === "ENTREGA" && (
                                        <>
                                            <div className="campo-edicao">
                                                <label htmlFor="rua-edicao">
                                                    Rua
                                                </label>

                                                <input
                                                    id="rua-edicao"
                                                    type="text"
                                                    value={dadosEdicao.entregaRua}
                                                    onChange={(e) =>
                                                        alterarCampo(
                                                            "entregaRua",
                                                            e.target.value
                                                        )
                                                    }
                                                    required
                                                />
                                            </div>

                                            <div className="campo-edicao">
                                                <label htmlFor="numero-edicao">
                                                    Número
                                                </label>

                                                <input
                                                    id="numero-edicao"
                                                    type="text"
                                                    value={dadosEdicao.entregaNumCasa}
                                                    onChange={(e) =>
                                                        alterarCampo(
                                                            "entregaNumCasa",
                                                            e.target.value
                                                        )
                                                    }
                                                    required
                                                />
                                            </div>

                                            <div className="campo-edicao">
                                                <label htmlFor="bairro-edicao">
                                                    Bairro
                                                </label>

                                                <input
                                                    id="bairro-edicao"
                                                    type="text"
                                                    value={dadosEdicao.entregaBairro}
                                                    onChange={(e) =>
                                                        alterarCampo(
                                                            "entregaBairro",
                                                            e.target.value
                                                        )
                                                    }
                                                    required
                                                />
                                            </div>

                                            <div className="campo-edicao">
                                                <label htmlFor="cep-edicao">
                                                    CEP
                                                </label>

                                                <input
                                                    id="cep-edicao"
                                                    type="text"
                                                    value={dadosEdicao.entregaCep}
                                                    onChange={(e) =>
                                                        alterarCampo(
                                                            "entregaCep",
                                                            e.target.value
                                                        )
                                                    }
                                                    required
                                                />
                                            </div>
                                        </>
                                    )}

                                    {erroEdicao && (
                                        <p className="detalhe-erro" role="alert">
                                            {erroEdicao}
                                        </p>
                                    )}

                                    <div className="acoes-edicao">
                                        <button
                                            className="botao-salvar-edicao"
                                            type="submit"
                                            disabled={salvando}
                                        >
                                            {salvando
                                                ? "Salvando..."
                                                : "Salvar alterações"}
                                        </button>

                                        <button
                                            className="botao-cancelar-edicao"
                                            type="button"
                                            onClick={cancelarEdicao}
                                            disabled={salvando}
                                        >
                                            Cancelar
                                        </button>
                                    </div>
                                </form>
                            </section>
                        )}

                        {/* PRIMEIRA LINHA */}
                        <div className="linha-cards">
                            {/* CLIENTE */}
                            <section className="card-detalhe card-cliente">
                                <h2>Cliente</h2>

                                <div className="cliente-conteudo">
                                    <div className="cliente-informacoes">
                                        <p>{cliente?.nome ?? "—"}</p>
                                        <p>
                                            {cliente?.telefones?.[0] ??
                                                cliente?.telefone ??
                                                "—"}
                                        </p>
                                    </div>

                                    <button
                                        className="botao-ver-cliente"
                                        onClick={abrirClientes}
                                        type="button"
                                    >
                                        Ver
                                        <br />
                                        Cliente
                                    </button>
                                </div>
                            </section>

                            {/* STATUS */}
                            <section className="card-detalhe card-status">
                                <h2>Status</h2>

                                <div className="status-conteudo">
                                    <div className="status-esquerda">
                                        <p className={status?.classe}>
                                            {status?.rotulo ??
                                                pedido.statusPedido}
                                        </p>

                                        <p>{venceTexto}</p>
                                    </div>

                                    <div className="status-direita">
                                        <p>
                                            Pedido: {formatarDia(pedido.dataPedido)}
                                        </p>

                                        <p>
                                            Entrega: {formatarDia(pedido.dataPrevista)}
                                        </p>
                                    </div>
                                </div>
                            </section>
                        </div>

                        {/* SEGUNDA LINHA */}
                        <div className="linha-cards">
                            {/* DESCRIÇÃO */}
                            <section className="card-detalhe card-descricao">
                                <h2>Descrição do Pedido</h2>

                                <div className="descricao-conteudo">
                                    {pedido.itens?.map((item, i) => (
                                        <p key={i}>
                                            {item.quantidade}x{" "}
                                            {produtos[item.idProduto] ??
                                                `Produto ${item.idProduto}`}
                                            {item.peso
                                                ? `, ${item.peso} kg`
                                                : ""}
                                            {item.tipoMassa
                                                ? ` · massa: ${item.tipoMassa}`
                                                : ""}
                                            {item.tipoRecheio
                                                ? ` · recheio: ${item.tipoRecheio}`
                                                : ""}
                                            {item.tema
                                                ? ` · tema: ${item.tema}`
                                                : ""}
                                        </p>
                                    ))}
                                </div>
                            </section>

                            {/* OBSERVAÇÕES */}
                            <section className="card-detalhe card-observacoes">
                                <h2>Observações</h2>

                                <div className="observacoes-conteudo">
                                    <p>
                                        {pedido.observacoes ??
                                            pedido.observacao ??
                                            "Sem observações."}
                                    </p>
                                </div>
                            </section>
                        </div>

                        {/* TERCEIRA LINHA */}
                        <section className="card-detalhe card-tipo">
                            <h2>Tipo</h2>

                            <p className="tipo-titulo">
                                {pedido.formaEntrega === "ENTREGA"
                                    ? "Entrega"
                                    : "Retirada"}
                                {" · "}
                                {formatarData(pedido.dataPrevista)}
                            </p>

                            {pedido.formaEntrega === "ENTREGA" && (
                                <p>
                                    {[
                                        pedido.entregaRua,
                                        pedido.entregaNumCasa,
                                        pedido.entregaBairro,
                                        pedido.entregaCep
                                    ]
                                        .filter(Boolean)
                                        .join(", ") ||
                                        "Endereço não informado"}
                                </p>
                            )}
                        </section>
                    </>
                )}
            </main>
        </div>
    );
}

export default DetalhePedido;
