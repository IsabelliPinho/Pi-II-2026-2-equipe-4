
import { useEffect, useState } from "react";
import "../styles/Pedido.css";
import { listarProdutos } from "../services/api";

const PERSONALIZACAO_INICIAL = {
    tamanho: "", recheio1: "", recheio2: "", andar: "", tema: "",
    cobertura: "", decoracao: "", massa: "", restricoes: ""
};
const UNIDADES = { KG: "kg", UN: "unidade", CENTO: "cento" };

function Pedido({ adicionarCarrinho, voltarDashboard, abrirCarrinho, quantidadeCarrinho }) {
    const [produtos, setProdutos] = useState([]);
    const [produtoSelecionado, setProdutoSelecionado] = useState("");
    const [carregando, setCarregando] = useState(true);
    const [erro, setErro] = useState("");
    const [mensagemErro, setMensagemErro] = useState("");
    const [statusModal, setStatusModal] = useState("idle");

    const [quantidade, setQuantidade] = useState("1");
    const produto = produtos.find((item) => String(item.id) === produtoSelecionado);
    const porKg = produto?.unidade === "KG";
    const [personalizacao, setPersonalizacao] = useState(PERSONALIZACAO_INICIAL);

    function selecionarProduto(id) {
        setProdutoSelecionado(id);
        setQuantidade("1");
        setMensagemErro("");
        setPersonalizacao(PERSONALIZACAO_INICIAL);
    }

    function alterarPersonalizacao(campo, valor) {
        setMensagemErro("");
        setPersonalizacao((atual) => ({
            ...atual,
            [campo]: valor
        }));
    }

    // Carrega os produtos do backend.
    async function carregarProdutos() {
        try {
            setCarregando(true);
            setErro("");
            setMensagemErro("");

            const dados = await listarProdutos();

            const produtosNormalizados = Array.isArray(dados)
                ? dados.map((item) => ({
                    ...item,
                    id: item.id ?? item.idProduto ?? item.codigo
                }))
                : [];

            setProdutos(produtosNormalizados);

            setProdutoSelecionado("");
        } catch (erro) {
            console.error("Erro ao carregar produtos:", erro);

            if (erro.status === 401 || erro.status === 403) {
                setErro(
                    "Não foi possível acessar o catálogo de produtos. Verifique a autorização da rota no backend."
                );
            } else if (erro.status === 0) {
                setErro(
                    "Servidor indisponível. Verifique se o backend está funcionando."
                );
            } else {
                setErro(
                    "Não foi possível carregar os produtos. Tente novamente."
                );
            }

            setProdutos([]);
            setProdutoSelecionado("");
        } finally {
            setCarregando(false);
        }
    }

    useEffect(() => {
        carregarProdutos();
    }, []);

    // Adiciona o produto e suas personalizações ao carrinho.
    function adicionarProdutoAoCarrinho() {
        setMensagemErro("");

        if (carregando || erro) return;

        if (produtos.length === 0) {
            setMensagemErro(
                "Nenhum produto disponível no catálogo."
            );
            return;
        }

        if (!produto) {
            setMensagemErro(
                "Por favor, selecione um produto válido."
            );
            return;
        }

        if (!UNIDADES[produto.unidade]) {
            setMensagemErro("Produto sem unidade de venda. Confira a atualização do catálogo.");
            return;
        }

        if (!/^[0-9]+$/.test(quantidade) || Number(quantidade) < 1 || Number(quantidade) > 2147483647) {
            setMensagemErro("Informe uma quantidade inteira maior que zero.");
            return;
        }

        if (porKg && (
            !personalizacao.tamanho.trim() ||
            !personalizacao.recheio1.trim() ||
            !personalizacao.andar.trim() ||
            !personalizacao.tema.trim() ||
            !personalizacao.cobertura.trim() ||
            !personalizacao.massa.trim()
        )) {
            setMensagemErro(
                "Preencha todos os campos obrigatórios (*) sem deixar apenas espaços em branco."
            );
            return;
        }

        if (!adicionarCarrinho) {
            setMensagemErro(
                "Não foi possível adicionar o produto ao carrinho."
            );
            return;
        }

        setStatusModal("processing");

        try {
            const recheios = [
                personalizacao.recheio1,
                personalizacao.recheio2
            ].filter(Boolean);

            adicionarCarrinho({
                idProduto: produto.id,
                nome: produto.nome,
                preco: produto.preco,
                unidade: produto.unidade,
                quantidade: Number(quantidade),
                ...(porKg && {
                    peso: Number(personalizacao.tamanho.replace("kg", "")),
                    tipoMassa: personalizacao.massa,
                    tipoRecheio: recheios.join(" / "),
                    tema: personalizacao.tema.trim(),
                    andar: personalizacao.andar,
                    cobertura: personalizacao.cobertura,
                    decoracao: personalizacao.decoracao.trim()
                }),
                restricoes: personalizacao.restricoes.trim()
            });

            selecionarProduto("");
            setStatusModal("success");
        } catch (erro) {
            console.error(
                "Erro ao adicionar ao carrinho:",
                erro
            );

            setStatusModal("idle");

            setMensagemErro(
                "Não foi possível adicionar o produto ao carrinho."
            );
        }
    }

    return (
        <div className="pedido-container">
            <header className="pedido-header">
                <h1>Faça seu Pedido</h1>

                <div className="pedido-atalhos">
                    <button type="button" className="botao-ver-carrinho" onClick={abrirCarrinho}>
                        Ver carrinho ({quantidadeCarrinho})
                    </button>
                    {voltarDashboard && (
                        <button
                            type="button"
                            className="botao-voltar-painel"
                            onClick={voltarDashboard}
                        >
                            <svg width="18" height="18" viewBox="0 0 24 24" fill="none"
                                 stroke="currentColor" strokeWidth="2" strokeLinecap="round"
                                 strokeLinejoin="round" aria-hidden="true">
                                <path d="M20 12H4m7-7-7 7 7 7" />
                            </svg>
                            Voltar ao painel
                        </button>
                    )}
                </div>
            </header>

            <main className="pedido-main">
                <div className="pedido-card">

                    {/* ESTRUTURA DO BOLO */}
                    <section className="estrutura-bolo">
                        <h2>Produto e quantidade</h2>

                        {carregando && (
                            <p role="status">
                                Carregando produtos...
                            </p>
                        )}

                        {!carregando && erro && (
                            <div
                                role="alert"
                                className="alerta-erro-api"
                            >
                                <p>{erro}</p>

                                <button
                                    type="button"
                                    onClick={carregarProdutos}
                                    disabled={carregando}
                                >
                                    Tentar novamente
                                </button>
                            </div>
                        )}

                        {!carregando &&
                            !erro &&
                            produtos.length === 0 && (
                                <p role="status">
                                    Nenhum produto disponível no momento.
                                </p>
                            )}

                        {!carregando &&
                            !erro &&
                            produtos.length > 0 && (
                                <div className="campo-pedido">
                                    <label htmlFor="produto">
                                        Produto do catálogo <span>*</span>
                                    </label>

                                    <select
                                        id="produto"
                                        value={produtoSelecionado}
                                        onChange={(evento) => selecionarProduto(evento.target.value)}
                                    >
                                        <option value="">Selecione um produto</option>
                                        {produtos.map((produto) => (
                                            <option
                                                key={produto.id}
                                                value={String(produto.id)}
                                            >
                                                {produto.nome} — R${" "}
                                                {Number(produto.preco || 0)
                                                    .toFixed(2)
                                                    .replace(".", ",")} / {UNIDADES[produto.unidade]}
                                            </option>
                                        ))}
                                    </select>
                                </div>
                            )}

                        {produto && (
                            <div className="campo-pedido">
                                <label htmlFor="quantidade">
                                    {produto.unidade === "CENTO" ? "Nº de centos" : "Quantidade"} <span>*</span>
                                </label>
                                <input id="quantidade" type="number" min="1" step="1"
                                    value={quantidade} onChange={(e) => {
                                        setQuantidade(e.target.value);
                                        setMensagemErro("");
                                    }} />
                            </div>
                        )}

                        {mensagemErro && (
                            <p
                                className="mensagem-validacao-erro"
                                role="alert"
                            >
                                {mensagemErro}
                            </p>
                        )}

                        {porKg && (
                            <>
                                <div className="campo-pedido">
                                    <label htmlFor="tamanho">
                                        Peso por item <span>*</span>
                                    </label>

                                    <select
                                        id="tamanho"
                                        value={personalizacao.tamanho}
                                        onChange={(e) =>
                                            alterarPersonalizacao(
                                                "tamanho",
                                                e.target.value
                                            )
                                        }
                                    >
                                        <option value="">Selecione o tamanho</option>
                                        <option>1kg</option>
                                        <option>2kg</option>
                                        <option>3kg</option>
                                        <option>4kg</option>
                                        <option>5kg</option>
                                    </select>
                                </div>

                                <p className="observacao">
                                    1kg serve aprox. 20 pessoas
                                </p>

                                <div className="campo-pedido">
                                    <label htmlFor="recheio1">
                                        1º Recheio <span>*</span>
                                    </label>

                                    <select
                                        id="recheio1"
                                        value={personalizacao.recheio1}
                                        onChange={(e) =>
                                            alterarPersonalizacao(
                                                "recheio1",
                                                e.target.value
                                            )
                                        }
                                    >
                                        <option value="">Selecione o 1º recheio</option>
                                        <option>Brigadeiro</option>
                                        <option>Beijinho</option>
                                        <option>Ninho</option>
                                        <option>Doce de leite</option>
                                    </select>
                                </div>

                                <div className="campo-pedido">
                                    <label htmlFor="recheio2">
                                        2º Recheio
                                    </label>

                                    <select
                                        id="recheio2"
                                        value={personalizacao.recheio2}
                                        onChange={(e) =>
                                            alterarPersonalizacao(
                                                "recheio2",
                                                e.target.value
                                            )
                                        }
                                    >
                                        <option value="">Sem segundo recheio</option>
                                        <option>Brigadeiro</option>
                                        <option>Beijinho</option>
                                        <option>Ninho</option>
                                        <option>Doce de leite</option>
                                    </select>
                                </div>

                                <div className="campo-pedido">
                                    <label htmlFor="andar">
                                        Andar <span>*</span>
                                    </label>

                                    <select
                                        id="andar"
                                        value={personalizacao.andar}
                                        onChange={(e) =>
                                            alterarPersonalizacao(
                                                "andar",
                                                e.target.value
                                            )
                                        }
                                    >
                                        <option value="">Selecione o andar</option>
                                        <option>Andar único</option>
                                        <option>2 andares</option>
                                        <option>3 andares</option>
                                    </select>
                                </div>

                                <div className="campo-textarea">
                                    <label htmlFor="tema">
                                        Tema <span>*</span>
                                    </label>

                                    <textarea
                                        id="tema"
                                        value={personalizacao.tema}
                                        onChange={(e) =>
                                            alterarPersonalizacao(
                                                "tema",
                                                e.target.value
                                            )
                                        }
                                        placeholder="Descreva aqui as características do seu pedido"
                                    />
                                </div>
                            </>
                        )}

                    </section>

                    {/* ACABAMENTO DO BOLO */}
                    <section className="acabamento-bolo">
                        <h2>{porKg ? "Acabamento" : "Cuidados com o pedido"}</h2>

                        {porKg && (
                            <>
                                <div className="campo-pedido">
                                    <label htmlFor="cobertura">
                                        Cobertura <span>*</span>
                                    </label>

                                    <select
                                        id="cobertura"
                                        value={personalizacao.cobertura}
                                        onChange={(e) =>
                                            alterarPersonalizacao(
                                                "cobertura",
                                                e.target.value
                                            )
                                        }
                                    >
                                        <option value="">Selecione a cobertura</option>
                                        <option>Ninho</option>
                                        <option>Chantilly</option>
                                        <option>Ganache</option>
                                        <option>Buttercream</option>
                                    </select>
                                </div>

                                <div className="campo-textarea">
                                    <label htmlFor="decoracao">
                                        Topo &amp;
                                        <br />
                                        Decoração
                                    </label>

                                    <textarea
                                        id="decoracao"
                                        value={personalizacao.decoracao}
                                        onChange={(e) =>
                                            alterarPersonalizacao(
                                                "decoracao",
                                                e.target.value
                                            )
                                        }
                                        placeholder="Descreva a decoração do bolo"
                                    />
                                </div>

                                <div className="campo-pedido">
                                    <label htmlFor="massa">
                                        Massa <span>*</span>
                                    </label>

                                    <select
                                        id="massa"
                                        value={personalizacao.massa}
                                        onChange={(e) =>
                                            alterarPersonalizacao(
                                                "massa",
                                                e.target.value
                                            )
                                        }
                                    >
                                        <option value="">Selecione a massa</option>
                                        <option>Branca</option>
                                        <option>Chocolate</option>
                                        <option>Red Velvet</option>
                                    </select>
                                </div>
                            </>
                        )}

                        <div className="campo-textarea">
                            <label htmlFor="restricoes">
                                Restrições
                                <br />
                                Alimentares
                            </label>

                            <textarea
                                id="restricoes"
                                value={personalizacao.restricoes}
                                onChange={(e) =>
                                    alterarPersonalizacao(
                                        "restricoes",
                                        e.target.value
                                    )
                                }
                                placeholder="Descreva se houver alguma restrição"
                            />
                        </div>
                    </section>

                    {/* ADICIONAR AO CARRINHO */}
                    <button
                        type="button"
                        className="botao-carrinho"
                        onClick={adicionarProdutoAoCarrinho}
                        disabled={
                            carregando ||
                            !!erro ||
                            produtos.length === 0 ||
                            statusModal === "processing"
                        }
                    >
                        <span className="icone-carrinho">
                            🛒
                        </span>

                        Adicionar ao carrinho
                    </button>
                </div>
            </main>

            {/* MODAL DE PROCESSAMENTO */}
            {statusModal === "processing" && (
                <div
                    className="modal-overlay"
                    role="dialog"
                    aria-modal="true"
                    aria-label="Adicionando produto ao carrinho"
                >
                    <div className="card-modal card-loading">
                        <div className="spinner-modal"></div>

                        <p className="texto-processing">
                            Adicionando produto ao carrinho...
                        </p>
                    </div>
                </div>
            )}

            {/* MODAL DE SUCESSO */}
            {statusModal === "success" && (
                <div
                    className="modal-overlay"
                    role="dialog"
                    aria-modal="true"
                    aria-label="Produto adicionado ao carrinho"
                >
                    <div className="card-modal card-sucesso">
                        <button
                            type="button"
                            className="btn-fechar-modal"
                            onClick={() => setStatusModal("idle")}
                            aria-label="Fechar mensagem"
                        >
                            ×
                        </button>

                        <div className="icone-check">
                            ✓
                        </div>

                        <h3 className="titulo-aprovado">
                            Produto adicionado!
                        </h3>

                        <p className="subtitulo-confirmacao">
                            O produto foi adicionado ao carrinho.
                        </p>
                    </div>
                </div>
            )}
        </div>
    );
}

export default Pedido;
