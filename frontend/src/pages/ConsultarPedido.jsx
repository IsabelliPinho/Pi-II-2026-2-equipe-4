import { useEffect, useState } from "react";
import "../styles/ConsultarPedido.css";

import {
    atualizarPedido,
    buscarClientes,
    buscarPedido,
    consultarPedidos
} from "../services/api";

import { STATUS, estaPendente, formatarDia } from "../utils/Pedidos";
import { obterPerfil } from "../services/auth";
import { podeCancelarPedido } from "../utils/Permissoes";

const POR_PAGINA = 5;

function paraISO(data) {
    const ano = data.getFullYear();
    const mes = String(data.getMonth() + 1).padStart(2, "0");
    const dia = String(data.getDate()).padStart(2, "0");

    return `${ano}-${mes}-${dia}`;
}

function ConsultarPedido({
    retorno,
    abrirDashboard,
    abrirNovoPedido,
    abrirConsultarPedido,
    abrirPendentes,
    abrirFinanceiro,
    abrirClientes,
    abrirAlertas,
    abrirDetalhe,
    fecharConsultarPedido
}) {
    const [inicio, setInicio] = useState(retorno?.inicio ?? "");
    const [fim, setFim] = useState(retorno?.fim ?? "");
    // A pessoa pode ter digitado outras datas sem aplicar uma nova busca.
    const [periodo, setPeriodo] = useState(retorno?.periodo ?? { de: "", ate: "" });

    const [pedidos, setPedidos] = useState([]);
    const [carregando, setCarregando] = useState(true);
    const [erro, setErro] = useState("");

    const [pagina, setPagina] = useState(1);
    const [clientesPorId, setClientesPorId] = useState({});

    const [aCancelar, setACancelar] = useState(null);
    const [cancelando, setCancelando] = useState(false);
    const [erroCancelamento, setErroCancelamento] = useState("");

    const [aviso, setAviso] = useState("");

    // RF003: consulta pedidos por período (data do pedido).
    async function buscar(de = inicio, ate = fim, paginaInicial = 1) {
        setErro("");
        setErroCancelamento("");
        setAviso("");

        if (de && ate && de > ate) {
            setErro(
                "A data inicial não pode ser posterior à data final."
            );

            setPedidos([]);
            setPagina(1);
            setCarregando(false);
            return;
        }

        setCarregando(true);

        try {
            // O período vale para a data em que o pedido foi feito (coluna "Data Pedi.").
            // A API filtra por data de entrega, que no caso de pedidos em aberto fica no futuro
            // e some dos atalhos "Hoje", "Últimos 7 dias" etc. Por isso busca tudo e filtra aqui.
            const dados = await consultarPedidos();

            const filtrados = dados.filter((pedido) => {
                const dia =
                    pedido.dataPedido?.slice(0, 10) ?? "";

                return (
                    (!de || (dia && dia >= de)) &&
                    (!ate || (dia && dia <= ate))
                );
            });

            setPedidos(filtrados);
            setPeriodo({ de, ate });
            const ultimaPagina = Math.max(1, Math.ceil(filtrados.length / POR_PAGINA));
            setPagina(Math.min(paginaInicial, ultimaPagina));

        } catch (e) {
            setPedidos([]);

            setErro(
                e.message ||
                "Não foi possível carregar os pedidos."
            );

        } finally {
            setCarregando(false);
        }
    }

    // Carrega os pedidos e os clientes.
    useEffect(() => {
        let cancelado = false;

        buscar(periodo.de, periodo.ate, retorno?.pagina);

        buscarClientes("")
            .then((lista) => {
                if (cancelado) return;

                const mapa = {};

                lista.forEach((cliente) => {
                    mapa[cliente.id] = cliente;
                });

                setClientesPorId(mapa);
            })
            .catch(() => {
                if (!cancelado) {
                    setClientesPorId({});
                }
            });

        return () => {
            cancelado = true;
        };
    }, []);

    // RF009: a lista de pedidos em aberto também inclui etapas que não permitem cancelamento.
    function podeCancelar(pedido) {
        return pedido.statusPedido === "PENDENTE" && podeCancelarPedido(obterPerfil());
    }

    function atualizarStatusNaLista(id, statusPedido) {
        setPedidos((anteriores) =>
            anteriores.map((pedido) =>
                pedido.id === id ? { ...pedido, statusPedido } : pedido
            )
        );
    }

    async function confirmarCancelamento() {
        if (!aCancelar || cancelando) return;

        if (!podeCancelar(aCancelar)) {
            setErroCancelamento("Apenas a gerente pode cancelar pedidos com status Pendente.");
            setACancelar(null);
            return;
        }

        const { id } = aCancelar;
        const numero = String(id).padStart(3, "0");
        setCancelando(true);
        setAviso("");
        setErroCancelamento("");

        try {
            await atualizarPedido(id, { statusPedido: "CANCELADO" });
            atualizarStatusNaLista(id, "CANCELADO");
            setAviso(`Pedido #${numero} cancelado com sucesso.`);
        } catch (e) {
            let mensagem = e.message || "Não foi possível cancelar o pedido.";

            // Outro usuário pode ter confirmado o pedido enquanto a janela estava aberta.
            if (e.status === 409) {
                try {
                    const atual = await buscarPedido(id);
                    atualizarStatusNaLista(id, atual.statusPedido);
                } catch {
                    mensagem += " Faça uma nova busca para conferir o status atual.";
                }
            }

            setErroCancelamento(`Pedido #${numero} — ${mensagem}`);
        } finally {
            setACancelar(null);
            setCancelando(false);
        }
    }

    // Aplica os filtros rápidos de período.
    function aplicarPeriodo(tipo) {
        const hoje = new Date();
        const dataFim = paraISO(hoje);
        const dataInicio = new Date(hoje);

        if (tipo === "hoje") {
            setInicio(dataFim);
            setFim(dataFim);
            buscar(dataFim, dataFim);
            return;
        }

        if (tipo === "semana") {
            dataInicio.setDate(hoje.getDate() - 6);

        } else if (tipo === "mes") {
            dataInicio.setDate(1);

        } else if (tipo === "30dias") {
            dataInicio.setDate(hoje.getDate() - 29);
        }

        const inicioISO = paraISO(dataInicio);

        setInicio(inicioISO);
        setFim(dataFim);

        buscar(inicioISO, dataFim);
    }

    // Limpa os filtros.
    function limparFiltros() {
        setInicio("");
        setFim("");
        buscar("", "");
    }

    // Paginação.
    const totalPaginas = Math.max(
        1,
        Math.ceil(pedidos.length / POR_PAGINA)
    );

    const pedidosPagina = pedidos.slice(
        (pagina - 1) * POR_PAGINA,
        pagina * POR_PAGINA
    );

    // Quantidade de pedidos ainda não finalizados.
    const pedidosPendentes = pedidos.filter((pedido) =>
        estaPendente(pedido.statusPedido)
    ).length;

    const primeiro = pedidos.length === 0
        ? 0
        : (pagina - 1) * POR_PAGINA + 1;

    const ultimo = Math.min(
        pagina * POR_PAGINA,
        pedidos.length
    );

    return (
        <div className="consultar-pedido-container">

            <main className="consultar-pedido-main">

                <div className="consultar-pedido-titulo">
                    <h1>Consultar Pedidos</h1>

                    <p>
                        Consulte e acompanhe os pedidos cadastrados.
                    </p>
                </div>

                {/* FILTROS */}
                <section className="filtros-pedidos">

                    <div className="filtro-data">
                        <label htmlFor="data-inicio">
                            Data inicial
                        </label>

                        <input
                            id="data-inicio"
                            type="date"
                            value={inicio}
                            onChange={(e) =>
                                setInicio(e.target.value)
                            }
                        />
                    </div>

                    <div className="filtro-data">
                        <label htmlFor="data-fim">
                            Data final
                        </label>

                        <input
                            id="data-fim"
                            type="date"
                            value={fim}
                            onChange={(e) =>
                                setFim(e.target.value)
                            }
                        />
                    </div>

                    <button
                        type="button"
                        onClick={() => buscar()}
                    >
                        Buscar
                    </button>

                    <button
                        type="button"
                        onClick={limparFiltros}
                    >
                        Limpar
                    </button>

                    {/* FILTROS RÁPIDOS */}
                    <div className="filtros-rapidos">

                        <button
                            type="button"
                            onClick={() => aplicarPeriodo("hoje")}
                        >
                            Hoje
                        </button>

                        <button
                            type="button"
                            onClick={() => aplicarPeriodo("semana")}
                        >
                            Últimos 7 dias
                        </button>

                        <button
                            type="button"
                            onClick={() => aplicarPeriodo("mes")}
                        >
                            Este mês
                        </button>

                        <button
                            type="button"
                            onClick={() => aplicarPeriodo("30dias")}
                        >
                            Últimos 30 dias
                        </button>

                    </div>
                </section>

                {/* MENSAGENS */}
                {aviso && (
                    <p
                        className="pedido-estado"
                        role="status"
                    >
                        {aviso}
                    </p>
                )}

                {erroCancelamento && (
                    <p className="pedido-estado" role="alert">
                        {erroCancelamento}
                    </p>
                )}

                {erro && (
                    <div
                        className="pedido-estado"
                        role="alert"
                    >
                        <p>{erro}</p>

                        <button
                            type="button"
                            onClick={() => buscar()}
                        >
                            Tentar novamente
                        </button>
                    </div>
                )}

                {/* RESUMO */}
                <section className="resumo-pedidos">

                    <div>
                        <span>Total de pedidos</span>
                        <strong>{pedidos.length}</strong>
                    </div>

                    <div>
                        <span>Valor total</span>
                        <strong>—</strong>
                    </div>

                    <div>
                        <span>Pedidos pendentes</span>
                        <strong>{pedidosPendentes}</strong>
                    </div>

                </section>

                {/* TABELA */}
                <section className="tabela-pedidos">

                    <div className="tabela-pedidos-header">
                        <div>#</div>
                        <div>Cliente</div>
                        <div>Data Pedi.</div>
                        <div>Entrega</div>
                        <div>Valor (R$)</div>
                        <div>Status</div>
                        <div>Ações</div>
                    </div>

                    {carregando && (
                        <p
                            className="pedido-estado"
                            role="status"
                        >
                            Carregando pedidos...
                        </p>
                    )}

                    {!carregando &&
                        !erro &&
                        pedidos.length === 0 && (
                            <p
                                className="pedido-estado"
                                role="status"
                            >
                                Nenhum pedido encontrado para esse período.
                            </p>
                        )}

                    {!carregando &&
                        !erro &&
                        pedidosPagina.map((pedido) => (
                            <div
                                className="pedido-linha"
                                key={pedido.id}
                            >
                                <div>
                                    {String(pedido.id).padStart(3, "0")}
                                </div>

                                <div>
                                    {pedido.nomeCliente ??
                                        clientesPorId[pedido.idCliente]?.nome ??
                                        `Cliente #${pedido.idCliente ?? "—"}`}
                                </div>

                                <div>
                                    {formatarDia(pedido.dataPedido)}
                                </div>

                                <div>
                                    {formatarDia(pedido.dataPrevista)}
                                </div>

                                <div>—</div>

                                <div
                                    className={
                                        STATUS[pedido.statusPedido]?.classe ?? ""
                                    }
                                >
                                    {STATUS[pedido.statusPedido]?.rotulo ??
                                        pedido.statusPedido ??
                                        "—"}
                                </div>

                                <div className="acoes-pedido">

                                    {/* VISUALIZAR */}
                                    <button
                                        type="button"
                                        className="botao-visualizar"
                                        title="Visualizar pedido"
                                        onClick={() => {
                                            if (abrirDetalhe) {
                                                abrirDetalhe(pedido.id, {
                                                    inicio, fim, periodo, pagina
                                                });
                                            } else {
                                                setAviso(
                                                    "A visualização detalhada não está disponível."
                                                );
                                            }
                                        }}
                                    >
                                        👁
                                    </button>

                                    {podeCancelar(pedido) && (
                                        <button
                                            type="button"
                                            className="botao-excluir"
                                            title="Cancelar pedido"
                                            aria-label={`Cancelar pedido #${String(pedido.id).padStart(3, "0")}`}
                                            onClick={() => {
                                                setAviso("");
                                                setErroCancelamento("");
                                                setACancelar(pedido);
                                            }}
                                        >
                                            🗑
                                        </button>
                                    )}

                                </div>
                            </div>
                        ))}

                </section>

                {/* PAGINAÇÃO */}
                {!carregando &&
                    !erro &&
                    pedidos.length > 0 && (
                        <footer className="paginacao-pedidos">

                            <span>
                                Mostrando {primeiro}–{ultimo} de{" "}
                                {pedidos.length} pedidos
                            </span>

                            <div>
                                <button
                                    type="button"
                                    disabled={pagina <= 1}
                                    onClick={() =>
                                        setPagina((atual) => atual - 1)
                                    }
                                >
                                    Anterior
                                </button>

                                <span>
                                    Página {pagina} de {totalPaginas}
                                </span>

                                <button
                                    type="button"
                                    disabled={pagina >= totalPaginas}
                                    onClick={() =>
                                        setPagina((atual) => atual + 1)
                                    }
                                >
                                    Próxima
                                </button>
                            </div>

                        </footer>
                    )}

            </main>

            {/* MODAL DE CANCELAMENTO */}
            {aCancelar && (
                <div className="modal-fundo">

                    <div className="modal-cancelar-pedido">

                        <h2>Cancelar pedido</h2>

                        <p>
                            Deseja realmente cancelar o pedido #
                            {String(aCancelar.id).padStart(3, "0")}?
                        </p>

                        <p>
                            Cliente:{" "}
                            {aCancelar.nomeCliente ??
                                clientesPorId[aCancelar.idCliente]?.nome ??
                                `Cliente #${aCancelar.idCliente ?? "—"}`}
                        </p>

                        <div className="modal-acoes">

                            <button
                                type="button"
                                onClick={() => setACancelar(null)}
                                disabled={cancelando}
                            >
                                Voltar
                            </button>

                            <button
                                type="button"
                                onClick={confirmarCancelamento}
                                disabled={cancelando}
                            >
                                {cancelando
                                    ? "Cancelando..."
                                    : "Confirmar cancelamento"}
                            </button>

                        </div>

                    </div>
                </div>
            )}

        </div>
    );
}

export default ConsultarPedido;
    );
}

export default ConsultarPedido;
