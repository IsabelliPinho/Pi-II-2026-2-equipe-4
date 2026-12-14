
import "../styles/Carrinho.css";
import { calcularValores, moeda, valorDaLinha } from "../utils/Pedidos";
import ItensPedido from "../components/ItensPedido";

function Carrinho({
    carrinho = [],
    adicionarProduto,
    realizarPedido,
    fecharCarrinho,
    esvaziarCarrinho,
    removerProduto
}) {
    const { total, erro } = calcularValores(carrinho);

    return (
        <div className="carrinho-container">
            <header className="carrinho-header">
                <button
                    className="botao-fechar"
                    onClick={fecharCarrinho}
                    aria-label="Fechar carrinho"
                >
                    ×
                </button>
            </header>

            <main className="carrinho-conteudo">
                <div className="cliente">
                    <div className="icone-cliente">
                        <div className="cabeca-cliente"></div>
                        <div className="corpo-cliente"></div>
                    </div>

                    <strong>Cliente</strong>
                </div>

                <div className="lista-bolos">
                    {carrinho.length > 0 ? (
                        <ItensPedido
                            itens={carrinho}
                            renderAcoes={(produto, index) => (
                                <>
                                    <span>
                                        {erro ? "—" : moeda(valorDaLinha(produto))}
                                    </span>
                                    <button
                                        type="button"
                                        className="item-carrinho-remover"
                                        onClick={() => removerProduto?.(index)}
                                        aria-label={`Remover ${produto.nome} do carrinho, item ${index + 1}`}
                                        title="Remover produto"
                                    >
                                        ×
                                    </button>
                                </>
                            )}
                        />
                    ) : (
                        <p>Seu carrinho está vazio.</p>
                    )}
                </div>

                <p className="total-carrinho">
                    <strong>
                        Total:{" "}
                        {erro || moeda(total)}
                    </strong>
                </p>

                {/* BLOCO FIXO NO RODAPÉ */}
                <div className="rodape-carrinho">
                    
                    {/* Botão Realizar Pedido (Largura Total) */}
                    <button
                        className="botao-realizar"
                        onClick={realizarPedido}
                        disabled={carrinho.length === 0 || Boolean(erro)}
                    >
                        Realizar Pedido
                    </button>

                    {/* Botões Esvaziar e Adicionar (Lado a Lado) */}
                    <div className="botoes-carrinho">
                        <button
                            className="botao-esvaziar"
                            onClick={esvaziarCarrinho}
                            disabled={carrinho.length === 0}
                        >
                            <span className="simbolo-x">×</span>
                            Esvaziar Carrinho
                        </button>

                        <button
                            className="botao-adicionar"
                            onClick={adicionarProduto}
                        >
                            <span className="simbolo-mais">+</span>
                            Adicionar Produto
                        </button>
                    </div>
                </div>

            </main>
        </div>
    );
}

export default Carrinho;