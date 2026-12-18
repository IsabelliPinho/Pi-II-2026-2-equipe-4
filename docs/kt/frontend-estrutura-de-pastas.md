# Frontend: estrutura de pastas

Mapa da pasta `frontend/` do Gabi Cake (v1.0): o que existe, onde cada coisa fica e o que não está mais em uso. Os comandos partem da raiz do repositório.

## Tecnologias

| Item | Versão | Observação |
| :---- | :---- | :---- |
| React | 19 | Sem biblioteca de rotas. A navegação é um estado em `App.jsx`. |
| Vite | 8 | Servidor de desenvolvimento e build. |
| Node | 22 | Usado só no build (Dockerfile). |
| nginx | `nginx:alpine` | Serve os arquivos do build e encaminha `/api/` ao backend. |

O front só tem duas dependências de produção (`react` e `react-dom`). Não há biblioteca de componentes, de requisições, de roteamento nem de testes unitários.

## Como rodar

```sh
cd frontend
npm install
npm run dev      # http://localhost:5173, com /api encaminhado ao backend em localhost:8080
npm run build    # gera frontend/dist
```

O `npm run dev` precisa do backend no ar na porta 8080\. Para subir o sistema inteiro (banco, backend e front), use [subir do zero](http://subir-do-zero.md).

## Árvore de pastas

```
frontend/
├── index.html              # página única; carrega src/main.jsx
├── vite.config.js          # plugin do React e proxy /api -> localhost:8080 (só no npm run dev)
├── nginx.conf              # produção local: serve o build e encaminha /api/ ao backend
├── Dockerfile              # build com Node 22 e imagem final com nginx
├── package.json
└── src/
    ├── main.jsx            # monta o <App /> na div #root
    ├── App.jsx             # navegação entre telas, sessão, carrinho e envio do pedido
    ├── pages/              # uma tela por arquivo
    ├── components/         # peças reutilizadas por mais de uma tela
    ├── services/           # comunicação com a API e sessão
    ├── utils/              # regras e formatações compartilhadas
    ├── styles/             # um arquivo CSS por tela ou componente
    └── assets/images/      # imagens (fundo do login)
```

## O que cada pasta guarda

### `src/pages/`

Uma tela por arquivo, com o mesmo nome do identificador usado em `App.jsx`. A lista completa de telas, rotas da API e perfis está em [mapeamento de telas](http://mapeamento-telas.md).

| Grupo | Arquivos |
| :---- | :---- |
| Acesso | `Login.jsx`, `Cadastro.jsx` |
| Fluxo de pedido | `Pedido.jsx`, `Carrinho.jsx`, `CarrinhoVazio.jsx`, `DadosCliente.jsx`, `PedidoRealizado.jsx` |
| Painel | `Dashboard.jsx`, `Clientes.jsx`, `ConsultarPedido.jsx`, `Pendentes.jsx`, `Alertas.jsx` |
| Ficha do pedido | `DetalhePedido.jsx`, `EditarPedido.jsx`, `AprovarPedido.jsx` |
| Financeiro | `ControleFinanceiro.jsx` |

### `src/components/`

- `BarraNavegacao.jsx`: barra fixa do topo, usada nas telas do painel. Mostra só os itens que o perfil pode acessar e o contador de alertas não lidos.  
- `ItensPedido.jsx`: lista dos itens de um pedido, usada em `Pendentes.jsx`.

### `src/services/`

- `api.js`: **único** módulo que chama o backend. Veja [acesso à API](http://frontend-acesso-a-api.md).  
- `auth.js`: guarda e lê a sessão no navegador. Veja [autenticação](http://frontend-autenticacao.md).

### `src/utils/`

- `Permissoes.js`: quais telas cada perfil acessa, tela inicial de cada perfil e quais telas mostram a barra.  
- `Pedidos.js`: status do pedido (texto e classe CSS), datas, moeda e cálculo de valores. Valores são tratados em **centavos**; a data da loja usa o fuso `America/Fortaleza`.  
- `Lembretes.js`: regra dos alertas (RF008): pedido não atendido a 48 horas ou menos do prazo, incluindo os atrasados. Guarda no navegador quais alertas cada conta já leu.

### `src/styles/`

Um CSS por tela ou componente, importado no topo do próprio arquivo (`import "../styles/Pendentes.css";`). Padrões visuais, cores e componentes estão em [interface](http://interface.md).

## Arquivos sem uso na v1.0

Estes arquivos existem, mas nenhuma tela os importa. Podem ser apagados, desde que se rode `npm run build` depois para confirmar.

| Arquivo | Situação |
| :---- | :---- |
| `src/services/Clientes.jsx`, `Pedidos.jsx`, `Produtos.jsx` | Telas simples da Sprint 2, substituídas pelas de `pages/`. |
| `src/pages/ControleFinanceiroEditar.jsx`, `ControleFinanceiroExcluir.jsx` | Não estão ligadas ao `App.jsx`. O financeiro hoje abre a planilha externa. |
| `src/Pedidos.css`, `src/styles/Dashboard.css` | Nenhum arquivo os importa. |

## Limites conhecidos desta estrutura

- Sem biblioteca de rotas, a **URL do navegador não muda** entre telas. O botão "voltar" do navegador e links diretos para uma tela não funcionam.  
- Recarregar a página volta ao login (a navegação começa sempre em `login`).  
- Os arquivos maiores (`Clientes.jsx`, `ConsultarPedido.jsx`, `DetalhePedido.jsx`, `Pendentes.jsx`, `Pedido.jsx`) passam de 580 linhas. Ao mexer neles, procure primeiro a função que trata o que você quer alterar.