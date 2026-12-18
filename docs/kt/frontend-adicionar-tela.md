# Frontend: como adicionar uma tela, passo a passo

Receita para criar uma tela nova no Gabi Cake. O front não usa biblioteca de rotas: cada tela é um **identificador** (por exemplo `"pendentes"`) tratado em `src/App.jsx`. Exemplo usado abaixo: uma tela `Relatorios` para o perfil GERENTE.

Antes de começar, leia [estrutura de pastas](http://frontend-estrutura-de-pastas.md) e [acesso à API](http://frontend-acesso-a-api.md).

## Passo 1: criar a rota da API (se a tela precisar de dados)

A rota precisa existir no backend (veja "Como adicionar uma nova rota" em [backend](http://backend.md)). No front, acrescente uma função em `src/services/api.js`, com o RF no comentário:

```js
// RF0XX - Relatório de pedidos
export const buscarRelatorio = (inicio, fim) =>
    request(`/relatorios?inicio=${encodeURIComponent(inicio)}&fim=${encodeURIComponent(fim)}`);
```

## Passo 2: criar o arquivo da tela

`src/pages/Relatorios.jsx`, com o CSS em `src/styles/Relatorios.css`:

```
import { useEffect, useState } from "react";
import "../styles/Relatorios.css";
import { buscarRelatorio } from "../services/api";

function Relatorios({ voltarDashboard }) {
    const [dados, setDados] = useState([]);
    const [carregando, setCarregando] = useState(true);
    const [erro, setErro] = useState("");

    useEffect(() => {
        async function carregar() {
            try {
                setDados(await buscarRelatorio("2026-12-01", "2026-12-31"));
            } catch (err) {
                setErro(err.message);
            } finally {
                setCarregando(false);
            }
        }
        carregar();
    }, []);

    if (carregando) return <p>Carregando...</p>;
    if (erro) return <p role="alert">{erro}</p>;
    if (dados.length === 0) return <p>Nenhum dado no período.</p>;

    return (
        <main className="relatorios">
            <h1>Relatórios</h1>
            {/* conteúdo */}
            <button type="button" onClick={voltarDashboard}>Voltar</button>
        </main>
    );
}

export default Relatorios;
```

Regras da casa:

- Receba por **props** as funções de navegação (`voltarDashboard`, `abrirXxx`); a tela não troca de tela sozinha.  
- Trate sempre os três estados: carregando, erro e vazio.  
- Mensagens de erro em linguagem simples, como as demais telas.  
- Siga cores, fontes e componentes de [interface](http://interface.md).  
- Só use dados sintéticos para testar e tirar prints.

## Passo 3: liberar a tela para os perfis

Em `src/utils/Permissoes.js`, acrescente o identificador à lista de cada perfil que pode abrir a tela:

```js
GERENTE: [ /* ... */, "relatorios" ],
```

Se a tela deve mostrar a barra de navegação do painel, acrescente-a também a `TELAS_COM_BARRA`. Perfil que não estiver na lista é mandado de volta à tela inicial.

## Passo 4: registrar a tela em `App.jsx`

1. Importe: `import Relatorios from "./pages/Relatorios";`  
2. Em `renderTela()`, antes do `return null;`, acrescente:

```
// Relatórios.
if (telaAtual === "relatorios") {
    return <Relatorios voltarDashboard={() => setTela("dashboard")} />;
}
```

3. Se a tela abre uma ficha com `id` (como o detalhe do pedido), use `navegar({ tela, idPedidoAberto, origem })` e `voltarDaFicha`, como `abrirPedido` faz.

## Passo 5: criar o caminho para chegar nela

Escolha um:

- **Item no menu**: em `src/components/BarraNavegacao.jsx`, acrescente a `ITENS` `{ tela: "relatorios", rotulo: "Relatórios", acao: "abrirRelatorios" }` e, em `App.jsx`, passe `abrirRelatorios={() => setTela("relatorios")}` à `<BarraNavegacao />`.  
- **Botão no Dashboard**: receba `abrirRelatorios` como prop em `Dashboard.jsx` e use `podeAcessarTela(obterPerfil(), "relatorios")` para exibir o botão só a quem tem acesso.

## Passo 6: conferir

```sh
cd frontend
npm run build      # precisa terminar sem erro
npm run dev        # abra http://localhost:5173
```

Checklist:

- [ ] Entrou com **cada perfil**: quem não tem permissão não vê o botão nem consegue abrir a tela.  
- [ ] Sem sessão (limpe `gabicake.sessao`), a tela não abre.  
- [ ] Estados de carregando, erro (derrube o backend) e vazio aparecem.  
- [ ] Funciona em tela de celular (largura de cerca de 360 px).  
- [ ] Prints só com dados sintéticos.

## Passo 7: documentar

- Acrescente a tela, a rota consumida, o perfil e o RF em [mapeamento de telas](http://mapeamento-telas.md).  
- Se criou uma função em `api.js`, acrescente-a à tabela de [acesso à API](http://frontend-acesso-a-api.md).  
- Atualize a matriz de rastreabilidade com o RF atendido.