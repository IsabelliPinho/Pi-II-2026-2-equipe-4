import "../styles/BarraNavegacao.css";
import { podeAcessarTela } from "../utils/Permissoes";
import { obterPerfil } from "../services/auth";
import { useEffect, useState } from "react";
import { consultarPedidos } from "../services/api";
import { EVENTO_LEMBRETES, lerLidos, naoLido, pedidosProximos } from "../utils/Lembretes";

const ITENS = [
    { tela: "dashboard", rotulo: "Dashboard", acao: "abrirDashboard" },
    { tela: "pedido", rotulo: "Novo Pedido", acao: "abrirNovoPedido" },
    { tela: "consultarPedido", rotulo: "Consultar Pedido", acao: "abrirConsultarPedido" },
    { tela: "pendentes", rotulo: "Pendentes", acao: "abrirPendentes" },
    { tela: "financeiro", rotulo: "Controle Financeiro", acao: "abrirFinanceiro" },
    { tela: "clientes", rotulo: "Clientes", acao: "abrirClientes" },
    { tela: "cadastro", rotulo: "Criar conta", acao: "abrirCadastro" }
];

// Barra fixa no topo, compartilhada pelas telas do painel
function BarraNavegacao({ telaAtiva, fechar, quantidadeCarrinho, ...acoes }) {
    const [novos, setNovos] = useState(0);

    // RF008: quantos lembretes ainda não foram lidos
    useEffect(() => {
        let ativo = true;

        function atualizar() {
            consultarPedidos()
                .then((dados) => {
                    if (!ativo) return;
                    const lidos = lerLidos();
                    setNovos(pedidosProximos(dados).filter((p) => naoLido(p, lidos)).length);
                })
                .catch(() => ativo && setNovos(0));
        }

        atualizar();
        window.addEventListener(EVENTO_LEMBRETES, atualizar);

        return () => {
            ativo = false;
            window.removeEventListener(EVENTO_LEMBRETES, atualizar);
        };
    }, [telaAtiva]);

    return (
        <header className="barra-nav">
            <div className="barra-nav-logo">
                <div className="barra-nav-logo-circulo">
                    <span>GM</span>
                </div>
            </div>

            <nav className="barra-nav-menu">
                {ITENS.filter((item) => podeAcessarTela(obterPerfil(), item.tela)).map((item) => (
                    <button
                        key={item.tela}
                        type="button"
                        className={item.tela === telaAtiva ? "menu-ativo" : ""}
                        onClick={acoes[item.acao]}
                    >
                        {item.rotulo}
                    </button>
                ))}
            </nav>

            {quantidadeCarrinho > 0 && (
                <button type="button" className="barra-nav-carrinho" onClick={acoes.abrirCarrinho}>
                    Ver carrinho ({quantidadeCarrinho})
                </button>
            )}

            <button
                type="button"
                className="barra-nav-sino"
                onClick={acoes.abrirAlertas}
                aria-label={novos > 0 ? `Alertas (${novos} novos)` : "Alertas"}
            >
                🔔
                {novos > 0 && <span className="barra-nav-sino-contador">{novos}</span>}
            </button>

            <button
                type="button"
                className="barra-nav-fechar"
                onClick={fechar}
                aria-label="Fechar"
            >
                ×
            </button>
        </header>
    );
}

export default BarraNavegacao;