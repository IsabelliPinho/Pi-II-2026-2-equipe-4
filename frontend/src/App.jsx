import { useEffect, useState } from "react";

import { cadastrarPedido, logout } from "./services/api";

import {
    EVENTO_SESSAO_EXPIRADA,
    estaAutenticado,
    limparSessao,
    obterPerfil,
    obterSessao
} from "./services/auth";

import {
    podeAcessarTela,
    obterTelaInicial,
    podeExibirBarra
} from "./utils/Permissoes";

import Login from "./pages/Login";
import Cadastro from "./pages/Cadastro";
import Carrinho from "./pages/Carrinho";
import DadosCliente from "./pages/DadosCliente";
import CarrinhoVazio from "./pages/CarrinhoVazio";
import PedidoRealizado from "./pages/PedidoRealizado";
import Pedido from "./pages/Pedido";

import Dashboard from "./pages/Dashboard";
import Clientes from "./pages/Clientes";
import ConsultarPedido from "./pages/ConsultarPedido";
import Pendentes from "./pages/Pendentes";
import DetalhePedido from "./pages/DetalhePedido";
import Alertas from "./pages/Alertas";
import AprovarPedido from "./pages/AprovarPedido";
import ControleFinanceiro from "./pages/ControleFinanceiro";
import EditarPedido from "./pages/EditarPedido";

import BarraNavegacao from "./components/BarraNavegacao";

function App() {
    // Sempre inicia na tela de login.
    const [navegacao, navegar] = useState({ tela: "login" });
    const { tela, origem, retorno, idPedidoAberto } = navegacao;

    function setTela(destino) {
        navegar({ tela: destino });
    }

    const [avisoLogin, setAvisoLogin] = useState("");
    const [carrinho, setCarrinho] = useState([]);
    const [pedidoCriado, setPedidoCriado] = useState(null);

    const perfil = obterPerfil();

    // Impede acesso a telas não permitidas para o perfil.
    useEffect(() => {
        if (!estaAutenticado()) {
            if (tela !== "login") {
                setTela("login");
            }

            return;
        }

        if (!podeAcessarTela(obterPerfil(), tela)) {
            setTela(obterTelaInicial(obterPerfil()));
        }
    }, [tela]);

    // Trata a expiração da sessão.
    useEffect(() => {
        function aoExpirar() {
            setAvisoLogin("Sua sessão expirou. Entre novamente.");
            setCarrinho([]);
            setPedidoCriado(null);
            setTela("login");
        }

        window.addEventListener(
            EVENTO_SESSAO_EXPIRADA,
            aoExpirar
        );

        return () => {
            window.removeEventListener(
                EVENTO_SESSAO_EXPIRADA,
                aoExpirar
            );
        };
    }, []);

    async function sair() {
        try {
            await logout();
        } catch {
            // se o servidor não responder, encerra a sessão local mesmo assim
        }

        limparSessao();
        setAvisoLogin("");
        setCarrinho([]);
        setPedidoCriado(null);
        setTela("login");
    }

    // Direciona o usuário conforme seu perfil.
    async function entrar(sessao, paraCadastro = false) {
        if (paraCadastro && !podeAcessarTela(sessao.perfil, "cadastro")) {
            await sair();
            throw new Error("Apenas a gerência pode criar contas. Volte ao login para acessar o painel.");
        }

        setAvisoLogin("");
        setCarrinho([]);
        setTela(paraCadastro ? "cadastro" : obterTelaInicial(sessao.perfil));
    }

    // Guardamos só o contexto da lista. Ao voltar, os dados são consultados novamente.
    function abrirPedido(destino, id, contexto = {}) {
        if (!id || !podeAcessarTela(obterPerfil(), destino)) return;

        navegar({
            tela: destino,
            idPedidoAberto: id,
            origem: { tela: telaAtual, retorno: { ...contexto, id } }
        });
    }

    function abrirAprovar(id, contexto) {
        abrirPedido("aprovarPedido", id, contexto);
    }

    function abrirDetalhe(id, contexto) {
        abrirPedido("detalhePedido", id, contexto);
    }

    function voltarDaFicha() {
        navegar(origem ?? { tela: obterTelaInicial(obterPerfil()) });
    }

    async function finalizarPedido(clienteCadastrado, entrega) {
        if (!clienteCadastrado?.id) {
            throw new Error("Não foi possível identificar o cliente cadastrado.");
        }
        if (!carrinho.length) {
            throw new Error("Adicione pelo menos um produto ao carrinho.");
        }

        const itens = carrinho.map((produto) => ({
            idProduto: produto.idProduto ?? produto.id,
            quantidade: produto.quantidade || 1,
            peso: produto.peso,
            tipoMassa: produto.tipoMassa,
            tipoRecheio: produto.tipoRecheio,
            tema: produto.tema,
            andar: produto.andar,
            cobertura: produto.cobertura,
            decoracao: produto.decoracao,
            restricoes: produto.restricoes
        }));

        const ehEntrega = entrega.formaEntrega === "ENTREGA";

        const dadosPedido = {
            idCliente: clienteCadastrado.id,
            // Quem está logado, e não um nome fixo: antes todo pedido saía em nome da "Gabriela".
            nomeGerente: obterSessao()?.nome || obterSessao()?.login,
            dataPrevista: entrega.dataPrevista,
            desconto: entrega.desconto,
            formaEntrega: ehEntrega ? "ENTREGA" : "RETIRADA",
            ...(ehEntrega && {
                entregaRua: entrega.rua,
                entregaNumCasa: entrega.numCasa,
                entregaBairro: entrega.bairro,
                entregaCep: entrega.cep
            }),
            itens
        };

        const criado = await cadastrarPedido(dadosPedido);
        setPedidoCriado(criado);
        setCarrinho([]);
        setTela("pedidoRealizado");
    }

    // Corrige o acesso à tela antes de renderizá-la.
    const telaAtual = estaAutenticado()
        ? (
            podeAcessarTela(perfil, tela)
                ? tela
                : obterTelaInicial(perfil)
        )
        : tela;

    function renderTela() {

        // Login.
        if (
            telaAtual === "login" ||
            !estaAutenticado()
        ) {
            return (
                <Login
                    aviso={avisoLogin}
                    entrar={entrar}
                />
            );
        }

        if (telaAtual === "cadastro") {
            return <Cadastro voltar={() => setTela("dashboard")} sair={sair} />;
        }

        // Novo Pedido.
        if (telaAtual === "pedido") {
            return (
                <Pedido
                    abrirCarrinho={() => setTela("carrinho")}
                    quantidadeCarrinho={carrinho.length}
                    voltarDashboard={
                        podeAcessarTela(perfil, "dashboard")
                            ? () => setTela("dashboard")
                            : undefined
                    }
                    adicionarCarrinho={(produto) => {
                        const produtoNormalizado = {
                            ...produto,
                            idProduto:
                                produto.idProduto ?? produto.id
                        };

                        setCarrinho((carrinhoAtual) => [
                            ...carrinhoAtual,
                            produtoNormalizado
                        ]);

                        setTela("carrinho");
                    }}
                />
            );
        }

        // Carrinho.
        if (telaAtual === "carrinho") {
            return (
                <Carrinho
                    carrinho={carrinho}
                    removerProduto={(indice) =>
                        setCarrinho((atual) =>
                            atual.filter((_, i) => i !== indice)
                        )
                    }
                    adicionarProduto={() => setTela("pedido")}
                    realizarPedido={() => setTela("dados")}
                    fecharCarrinho={() => setTela("pedido")}
                    esvaziarCarrinho={() => {
                        setCarrinho([]);
                        setTela("carrinhoVazio");
                    }}
                />
            );
        }

        // Carrinho vazio.
        if (telaAtual === "carrinhoVazio") {
            return (
                <CarrinhoVazio
                    voltarCarrinho={() => setTela("carrinho")}
                />
            );
        }

        // Dados do cliente.
        if (telaAtual === "dados") {
            return (
                <DadosCliente
                    itens={carrinho}
                    voltarCarrinho={() => setTela("carrinho")}
                    confirmarContato={finalizarPedido}
                />
            );
        }

        // Pedido realizado.
        if (telaAtual === "pedidoRealizado") {
            return (
                <PedidoRealizado
                    pedido={pedidoCriado}
                    voltarPedido={() => setTela("pedido")}
                />
            );
        }

        // Dashboard.
        if (telaAtual === "dashboard") {
            return (
                <Dashboard
                    retorno={retorno}
                    abrirDetalhe={abrirDetalhe}
                    abrirDashboard={() => setTela("dashboard")}
                    abrirNovoPedido={() => setTela("pedido")}
                    abrirConsultarPedido={() =>
                        setTela("consultarPedido")
                    }
                    abrirPendentes={() => setTela("pendentes")}
                    abrirFinanceiro={() => setTela("financeiro")}
                    abrirClientes={() => setTela("clientes")}
                    abrirAlertas={() => setTela("alertas")}
                    fecharDashboard={sair}
                />
            );
        }

        // Clientes.
        if (telaAtual === "clientes") {
            return (
                <Clientes
                    abrirDashboard={() => setTela("dashboard")}
                    abrirNovoPedido={() => setTela("pedido")}
                    abrirConsultarPedido={() =>
                        setTela("consultarPedido")
                    }
                    abrirPendentes={() => setTela("pendentes")}
                    abrirFinanceiro={() => setTela("financeiro")}
                    abrirClientes={() => setTela("clientes")}
                    abrirAlertas={() => setTela("alertas")}
                    fecharClientes={() => setTela("dashboard")}
                />
            );
        }

        // Consultar pedidos.
        if (telaAtual === "consultarPedido") {
            return (
                <ConsultarPedido
                    retorno={retorno}
                    abrirDashboard={() => setTela("dashboard")}
                    abrirNovoPedido={() => setTela("pedido")}
                    abrirConsultarPedido={() =>
                        setTela("consultarPedido")
                    }
                    abrirPendentes={() => setTela("pendentes")}
                    abrirFinanceiro={() => setTela("financeiro")}
                    abrirClientes={() => setTela("clientes")}
                    abrirAlertas={() => setTela("alertas")}
                    abrirDetalhe={abrirDetalhe}
                    fecharConsultarPedido={() =>
                        setTela("dashboard")
                    }
                />
            );
        }

        // Pedidos pendentes.
        if (telaAtual === "pendentes") {
            return (
                <Pendentes
                    retorno={retorno}
                    voltarDashboard={() => setTela("dashboard")}
                    abrirDetalhe={abrirDetalhe}
                    abrirAprovar={abrirAprovar}
                />
            );
        }

        // Alertas.
        if (telaAtual === "alertas") {
            return (
                <Alertas
                    voltarDashboard={() => setTela("dashboard")}
                    abrirNovoPedido={() => setTela("pedido")}
                    abrirConsultarPedido={() =>
                        setTela("consultarPedido")
                    }
                    abrirPendentes={() => setTela("pendentes")}
                    abrirFinanceiro={() => setTela("financeiro")}
                    abrirClientes={() => setTela("clientes")}
                    abrirDetalhe={abrirDetalhe}
                />
            );
        }

        // Aprovar pedido.
        if (telaAtual === "aprovarPedido") {
            return (
                <AprovarPedido
                    idPedido={idPedidoAberto}
                    voltar={voltarDaFicha}
                />
            );
        }

        // Detalhes do pedido.
        if (telaAtual === "detalhePedido") {
            return (
                <DetalhePedido
                    idPedido={idPedidoAberto}
                    voltar={voltarDaFicha}
                    abrirNovoPedido={() => setTela("pedido")}
                    abrirConsultarPedido={() =>
                        setTela("consultarPedido")
                    }
                    abrirPendentes={() => setTela("pendentes")}
                    abrirFinanceiro={() => setTela("financeiro")}
                    abrirClientes={() => setTela("clientes")}
                    abrirAlertas={() => setTela("alertas")}

                    editarPedido={() => navegar({ ...navegacao, tela: "editarPedido" })}
                />
            );
        }

        // Editar pedido
        if (telaAtual === "editarPedido") {
            return (
                <EditarPedido
                    idPedido={idPedidoAberto}
                    voltar={() => navegar({ ...navegacao, tela: "detalhePedido" })}

                />
            );
        }

        // Controle financeiro.
        if (telaAtual === "financeiro") {
            return <ControleFinanceiro />;
        }

        return null;
    }

    // Exibe a barra de acordo com a tela e o perfil.
    const mostrarBarra =
        estaAutenticado() &&
        podeExibirBarra(perfil, telaAtual);

    if (!mostrarBarra) {
        return renderTela();
    }

    return (
        <>
            <BarraNavegacao
                abrirCadastro={() => setTela("cadastro")}
                abrirCarrinho={() => setTela("carrinho")}
                quantidadeCarrinho={carrinho.length}
                telaAtiva={
                    telaAtual === "aprovarPedido"
                        ? "pendentes"
                        : telaAtual
                }
                abrirDashboard={() => setTela("dashboard")}
                abrirNovoPedido={() => setTela("pedido")}
                abrirConsultarPedido={() =>
                    setTela("consultarPedido")
                }
                abrirPendentes={telaAtual === "aprovarPedido" ? voltarDaFicha : () => setTela("pendentes")}
                abrirFinanceiro={() => setTela("financeiro")}
                abrirClientes={() => setTela("clientes")}
                abrirAlertas={() => setTela("alertas")}
                fechar={
                    telaAtual === "dashboard" ? sair :
                    telaAtual === "aprovarPedido" ? voltarDaFicha :
                    () => setTela("dashboard")
                }
            />

            {renderTela()}
        </>
    );
}

export default App;