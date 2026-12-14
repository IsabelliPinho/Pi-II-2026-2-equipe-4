import { useEffect, useRef, useState } from "react";
import "../styles/Pendentes.css";
import { obterPerfil } from "../services/auth";
import { podeAcessarTela } from "../utils/Permissoes";
import ItensPedido from "../components/ItensPedido";

import {
    atualizarPedido,
    buscarAgenda,
    buscarClientes,
    buscarPedido,
    consultarPedidos,
    listarProdutos
} from "../services/api";

import {
    STATUS,
    STATUS_ATENDIDO,
    diasAte,
    estaPendente,
    formatarData,
    formatarDia,
    rotuloPrazo
} from "../utils/Pedidos";

// Retorna a data atual no formato YYYY-MM-DD, usando o horário local.
function dataAtual() {
    const hoje = new Date();
    const ano = hoje.getFullYear();
    const mes = String(hoje.getMonth() + 1).padStart(2, "0");
    const dia = String(hoje.getDate()).padStart(2, "0");

    return `${ano}-${mes}-${dia}`;
}

// Aceita uma lista direta ou uma lista dentro de um objeto de resposta.
function extrairPedidos(resposta) {
    if (Array.isArray(resposta)) return resposta;
    if (Array.isArray(resposta?.pedidos)) return resposta.pedidos;
    if (Array.isArray(resposta?.dados)) return resposta.dados;
    if (Array.isArray(resposta?.data)) return resposta.data;
    if (Array.isArray(resposta?.content)) return resposta.content;

    return [];
}

function Pendentes({ retorno, abrirDetalhe, abrirAprovar }) {
    const podeAprovar = podeAcessarTela(obterPerfil(), "aprovarPedido");
    const restaurarId = useRef(retorno?.id);
    const [pedidos, setPedidos] = useState([]);
    const [pedidosAgenda, setPedidosAgenda] = useState([]);

    const [dataSelecionada, setDataSelecionada] = useState(retorno?.dataSelecionada ?? "");

    const [carregando, setCarregando] = useState(true);
    const [carregandoAgenda, setCarregandoAgenda] = useState(true);

    const [erro, setErro] = useState("");
    const [erroAgenda, setErroAgenda] = useState("");
    const [aviso, setAviso] = useState(null);

    const [clientesPorId, setClientesPorId] = useState({});
    const [produtosPorId, setProdutosPorId] = useState({});

    const consultaAtual = useRef(0);
    const [selecionadoId, setSelecionadoId] = useState(null);
    const [detalhe, setDetalhe] = useState(null);
    const [carregandoDetalhe, setCarregandoDetalhe] = useState(false);
    const [marcando, setMarcando] = useState(false);

    // RF007: consulta os pedidos pendentes.
    useEffect(() => {
        consultarPedidos()
            .then((dados) =>
                setPedidos(
                    dados
                        .filter((p) => estaPendente(p.statusPedido))
                        .sort((a, b) =>
                            (a.dataPrevista ?? "").localeCompare(
                                b.dataPrevista ?? ""
                            )
                        )
                )
            )
            .catch((e) => setErro(e.message))
            .finally(() => setCarregando(false));

        // Carrega os clientes para apresentar os nomes.
        buscarClientes("")
            .then((lista) => {
                const mapa = {};

                lista.forEach((c) => {
                    mapa[c.id] = c;
                });

                setClientesPorId(mapa);
            })
            .catch(() => {});

        // Carrega os produtos para montar os detalhes do pedido.
        listarProdutos()
            .then((lista) => {
                const mapa = {};

                lista.forEach((p) => {
                    mapa[p.id ?? p.idProduto] = p;
                });

                setProdutosPorId(mapa);
            })
            .catch(() => {});
    }, []);

    // RF006: consulta a agenda sempre que a data selecionada mudar.
    useEffect(() => {
        if (!dataSelecionada) {
            setPedidosAgenda([]);
            setCarregandoAgenda(false);
            return;
        }

        let ativo = true;

        setCarregandoAgenda(true);
        setErroAgenda("");
        setAviso(null);

        buscarAgenda(dataSelecionada)
            .then((resposta) => {
                if (ativo) {
                    setPedidosAgenda(
                        extrairPedidos(resposta).filter((p) =>
                            estaPendente(p.statusPedido)
                        )
                    );
                }
            })
            .catch((e) => {
                if (ativo) {
                    setPedidosAgenda([]);
                    setErroAgenda(e.message);
                }
            })
            .finally(() => {
                if (ativo) {
                    setCarregandoAgenda(false);
                }
            });

        // Evita atualizar a tela com uma resposta de uma data anterior.
        return () => {
            ativo = false;
        };
    }, [dataSelecionada]);

    // Uma resposta antiga não pode substituir as restrições do pedido selecionado.
    async function selecionar(id) {
        restaurarId.current = null;
        const consulta = ++consultaAtual.current;
        setSelecionadoId(id);
        setDetalhe(null);
        setAviso(null);
        setCarregandoDetalhe(id != null);
        if (id == null) return;

        try {
            const pedido = await buscarPedido(id);
            if (consulta === consultaAtual.current && pedido.id === id) {
                setDetalhe(pedido);
            }
        } catch (e) {
            if (consulta === consultaAtual.current) {
                setAviso({ tipo: "erro", texto: e.message });
            }
        } finally {
            if (consulta === consultaAtual.current) setCarregandoDetalhe(false);
        }
    }

    function alterarData(data) {
        selecionar(null);
        setDataSelecionada(data);
    }

    // RF007: marca o pedido como atendido.
    async function marcarAtendido() {
        if (
            !detalhe ||
            detalhe.id !== selecionadoId ||
            !estaPendente(detalhe.statusPedido) ||
            detalhe.statusPedido === "PENDENTE"
        ) return;

        setMarcando(true);

        try {
            await atualizarPedido(selecionadoId, {
                statusPedido: STATUS_ATENDIDO
            });

            // Remove o pedido da relação de pendentes.
            setPedidos((atual) =>
                atual.filter((p) => p.id !== selecionadoId)
            );

            // Também sai da agenda do dia (lista só de pendentes).
            setPedidosAgenda((atual) =>
                atual.filter((p) => p.id !== selecionadoId)
            );

            setDetalhe((atual) =>
                atual?.id === selecionadoId
                    ? { ...atual, statusPedido: STATUS_ATENDIDO }
                    : atual
            );

            setAviso({
                tipo: "sucesso",
                texto: `Pedido ${String(selecionadoId).padStart(3, "0")} marcado como atendido.`
            });
        } catch (e) {
            setAviso({
                tipo: "erro",
                texto: e.message
            });
        } finally {
            setMarcando(false);
        }
    }

    // Conta pedidos atrasados ou com prazo de até dois dias.
    const urgentes = pedidos.filter((p) => {
        if (!p.dataPrevista) return false;

        const dias = diasAte(p.dataPrevista);

        return dias !== null && dias <= 2;
    }).length;

    const proxima = pedidos[0]?.dataPrevista
        ? formatarDia(pedidos[0].dataPrevista)
        : "—";

    // Sem data no filtro: mostra todos os pedidos pendentes (RF007).
    const filtrandoPorData = Boolean(dataSelecionada);
    const listaTabela = filtrandoPorData ? pedidosAgenda : pedidos;
    const carregandoLista = filtrandoPorData ? carregandoAgenda : carregando;

    const erroLista = filtrandoPorData
        ? erroAgenda
        : erro
        ? `Não foi possível carregar os pedidos pendentes: ${erro}`
        : "";

    // Só restaura o pedido se ele continuar na agenda após uma edição ou aprovação.
    useEffect(() => {
        const id = restaurarId.current;
        if (!id || carregandoLista || erroLista) return;

        restaurarId.current = null;
        if (listaTabela.some((pedido) => pedido.id === id)) {
            selecionar(id);
        }
    }, [carregandoLista, erroLista, listaTabela]);

    // Dados do cliente selecionado.
    const cliente = detalhe
        ? clientesPorId[detalhe.idCliente]
        : null;

    // Monta as informações de entrega ou retirada.
    const textoEntrega = detalhe
        ? detalhe.formaEntrega === "ENTREGA"
            ? `${formatarData(detalhe.dataPrevista)} · Entrega: ${[
                  detalhe.entregaRua,
                  detalhe.entregaNumCasa,
                  detalhe.entregaBairro
              ]
                  .filter(Boolean)
                  .join(", ")}`
            : `${formatarData(detalhe.dataPrevista)} · Retirada`
        : "";

    return (
        <div className="pendentes-container">
            <main className="pendentes-main">

                {/* LISTA DE PEDIDOS E AGENDA */}
                <section className="pendentes-esquerda">
                    <h1>Pedidos Pendentes</h1>

                    {aviso && (
                        <p
                            className={`aviso-pendentes aviso-${aviso.tipo}`}
                            role="status"
                        >
                            {aviso.texto}
                        </p>
                    )}

                    {/* RESUMO */}
                    <div className="resumo-pendentes">
                        <h2>Resumo</h2>

                        <div className="resumo-cards">
                            <div className="resumo-card">
                                <span>Pendentes</span>
                                <strong>{pedidos.length}</strong>
                            </div>

                            <div className="resumo-card">
                                <span>Urgentes</span>
                                <strong>{urgentes}</strong>
                            </div>

                            <div className="resumo-card resumo-entrega">
                                <span>Próx. Entrega</span>
                                <strong>{proxima}</strong>
                            </div>
                        </div>
                    </div>

                    {/* FILTRO DE DATA DA AGENDA */}
                    <div className="pendentes-filtro">
                        <label htmlFor="data-agenda">
                            Consultar agenda por data
                        </label>

                        <div className="pendentes-filtro-linha">
                            <input
                                id="data-agenda"
                                type="date"
                                value={dataSelecionada}
                                onChange={(e) =>
                                    alterarData(e.target.value)
                                }
                            />

                            <button
                                type="button"
                                className="pendentes-filtro-todos"
                                onClick={() => alterarData("")}
                                disabled={!filtrandoPorData}
                            >
                                Ver todos
                            </button>
                        </div>
                    </div>

                    <h2 className="pendentes-titulo-lista">
                        {filtrandoPorData
                            ? `Pedidos do dia ${formatarData(dataSelecionada)}`
                            : "Todos os pedidos pendentes"}
                    </h2>

                    {/* TABELA */}
                    <div className="tabela-pendentes">
                        <div className="tabela-pendentes-header">
                            <div>#</div>
                            <div>Cliente</div>
                            <div>Status</div>
                            <div>Data</div>
                            <div>Prazo</div>
                        </div>

                        {carregandoLista && (
                            <p className="estado-pendentes">
                                Carregando pedidos...
                            </p>
                        )}

                        {!carregandoLista && erroLista && (
                            <p className="estado-pendentes">{erroLista}</p>
                        )}

                        {!carregandoLista &&
                            !erroLista &&
                            listaTabela.length === 0 && (
                                <p className="estado-pendentes">
                                    {filtrandoPorData
                                        ? "Não há pedidos para esta data."
                                        : "Não há pedidos pendentes no momento."}
                                </p>
                            )}

                        {!carregandoLista &&
                            !erroLista &&
                            listaTabela.map((pedido) => {
                                const dataPedido =
                                    pedido.dataPrevista ?? dataSelecionada ?? "";

                                const dias = dataPedido
                                    ? diasAte(dataPedido)
                                    : null;

                                const rotulo =
                                    dias === null
                                        ? ""
                                        : rotuloPrazo(dias);

                                return (
                                    <div
                                        className={
                                            "linha-pendente" +
                                            (pedido.id === selecionadoId
                                                ? " linha-selecionada"
                                                : "")
                                        }
                                        key={pedido.id}
                                        onClick={() => selecionar(pedido.id)}
                                    >
                                        <div>
                                            {String(pedido.id).padStart(3, "0")}
                                        </div>

                                        <div>
                                            {pedido.nomeCliente ??
                                                clientesPorId[pedido.idCliente]?.nome ??
                                                "—"}
                                        </div>

                                        <div>
                                            {STATUS[pedido.statusPedido]?.rotulo ??
                                                pedido.statusPedido ??
                                                "—"}
                                        </div>

                                        <div>
                                            {dataPedido ? formatarDia(dataPedido) : "—"}
                                        </div>

                                        <div className="prazo-pedido">
                                            {rotulo ? (
                                                <span className="prazo-urgente">
                                                    {rotulo}
                                                </span>
                                            ) : (
                                                <span>
                                                    {dias === null
                                                        ? "—"
                                                        : `em ${dias} dias`}
                                                </span>
                                            )}
                                        </div>
                                    </div>
                                );
                            })}
                    </div>

                    {/* ERRO DA LISTA GERAL DE PENDENTES */}
                    {erro && filtrandoPorData && (
                        <p className="estado-pendentes">
                            Não foi possível carregar os pedidos pendentes: {erro}
                        </p>
                    )}
                </section>

                {/* DETALHES DO PEDIDO */}
                <section className="detalhes-pendente">
                    <h1>Detalhes</h1>

                    {!selecionadoId && (
                        <p className="estado-pendentes">
                            Selecione um pedido na agenda.
                        </p>
                    )}

                    {carregandoDetalhe && (
                        <p className="estado-pendentes">
                            Carregando...
                        </p>
                    )}

                    <div className="campo-detalhe">
                        <label>Cliente</label>
                        <input
                            type="text"
                            readOnly
                            value={cliente?.nome ?? ""}
                        />
                    </div>

                    <div className="campo-detalhe">
                        <label>Telefone</label>
                        <input
                            type="text"
                            readOnly
                            value={
                                cliente?.telefones?.[0] ??
                                cliente?.telefone ??
                                ""
                            }
                        />
                    </div>

                    <div className="campo-detalhe">
                        <label>Data do Pedido</label>
                        <input
                            type="text"
                            readOnly
                            value={
                                detalhe?.dataPedido
                                    ? formatarData(detalhe.dataPedido)
                                    : ""
                            }
                        />
                    </div>

                    <div className="campo-detalhe">
                        <label>Entrega/Retirada</label>
                        <input
                            type="text"
                            readOnly
                            value={textoEntrega}
                        />
                    </div>

                    {detalhe && (
                        <ItensPedido
                            itens={detalhe.itens}
                            produtos={produtosPorId}
                            observacoes={detalhe.observacoes || detalhe.observacao}
                        />
                    )}

                    {!podeAprovar && detalhe?.statusPedido === "PENDENTE" && (
                        <p className="estado-pendentes" role="status">
                            Aguardando aprovação da gerente.
                        </p>
                    )}

                    {/* AÇÕES */}
                    <div className="acoes-detalhe">
                        <label className="marcar-atendida"
                            title={
                                detalhe?.statusPedido === "PENDENTE"
                                    ? "O pedido precisa ser aprovado antes de ser marcado como atendido."
                                    : ""
                            }
                        >
                            <input
                                type="checkbox"
                                checked={
                                    detalhe?.statusPedido === STATUS_ATENDIDO ||
                                    detalhe?.statusPedido === "ENTREGUE"
                                }
                            disabled={
                                !detalhe ||
                                !estaPendente(detalhe.statusPedido) ||
                                detalhe.statusPedido === "PENDENTE" ||
                                marcando
                                }
                                onChange={marcarAtendido}
                            />

                            <span className="checkbox-personalizado"></span>

                            <span>
                                {marcando
                                    ? "Salvando..."
                                    : "Marcar como atendido?"}
                            </span>
                        </label>

                        {podeAprovar && (
                            <button
                                className="pendentes-botao"
                                disabled={detalhe?.statusPedido !== "PENDENTE"}
                                title="Aprovar pedido pendente"
                                onClick={() => abrirAprovar(selecionadoId, { dataSelecionada })}
                            >
                                Aprovar
                            </button>
                        )}

                        <button
                            className="pendentes-botao"
                            disabled={!detalhe || !estaPendente(detalhe.statusPedido)}
                            onClick={() =>
                                abrirDetalhe?.(selecionadoId, { dataSelecionada })
                            }
                        >
                            Editar
                        </button>
                    </div>
                </section>
            </main>
        </div>
    );
}

export default Pendentes;