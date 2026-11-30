# Mapeamento de Telas, Rotas, Perfis e Requisitos

## 1. Objetivo

Este documento apresenta o mapeamento das telas do sistema Gabi Cake, relacionando cada tela aos endpoints da API utilizados, aos perfis que possuem acesso e aos requisitos funcionais atendidos.

O objetivo é facilitar a manutenção do frontend e a transferência de conhecimento para os próximos responsáveis pelo projeto.

## 2. Perfis de acesso

O frontend considera três perfis de usuário:

| Perfil | Acesso |
|---|---|
| GERENTE | Acesso às funcionalidades administrativas, incluindo controle financeiro. |
| FUNCIONARIO | Acesso às funcionalidades operacionais e administrativas, exceto controle financeiro. |
| CLIENTE | Acesso ao fluxo de realização de pedidos. |
| Público | Acesso às telas de login e cadastro, sem autenticação. |

A definição das telas permitidas está centralizada em `src/utils/Permissoes.js`.

## 3. Mapeamento de telas

As telas são controladas pelo estado de navegação da aplicação em `src/App.jsx`. Portanto, os identificadores apresentados abaixo representam as telas internas do frontend, não necessariamente URLs independentes do navegador.

| Tela | Identificador interno | Perfil autorizado | Endpoints utilizados | Requisitos |
|---|---|---|---|---|
| Login | `login` | Público | `POST /auth/login` | RF012 |
| Cadastro | `cadastro` | Público | `POST /clientes/cadastro` | RF001 |
| Dashboard | `dashboard` | GERENTE e FUNCIONARIO | Sem endpoint próprio | — |
| Novo Pedido | `pedido` | GERENTE, FUNCIONARIO e CLIENTE | `GET /listar/produtos`, `POST /pedidos/cadastro` | RF003 |
| Carrinho | `carrinho` | GERENTE, FUNCIONARIO e CLIENTE | Sem endpoint próprio | RF003 |
| Carrinho Vazio | `carrinhoVazio` | GERENTE, FUNCIONARIO e CLIENTE | Sem endpoint próprio | RF003 |
| Dados do Cliente | `dados` | GERENTE, FUNCIONARIO e CLIENTE | Conforme o fluxo de cadastro do pedido | RF001, RF003 |
| Pedido Realizado | `pedidoRealizado` | GERENTE, FUNCIONARIO e CLIENTE | Sem endpoint próprio | RF003 |
| Clientes | `clientes` | GERENTE e FUNCIONARIO | `GET /clientes/busca`, `POST /clientes/cadastro` | RF001, RF002 |
| Consultar Pedido | `consultarPedido` | GERENTE e FUNCIONARIO | `GET /pedidos/consulta`, `GET /clientes/busca` | RF003 |
| Pendentes | `pendentes` | GERENTE e FUNCIONARIO | `GET /pedidos/consulta`, `GET /agenda`, `GET /pedidos/{id}`, `GET /clientes/busca`, `GET /listar/produtos`, `PATCH /pedidos/{id}` | RF006, RF007 |
| Detalhe do Pedido | `detalhePedido` | GERENTE e FUNCIONARIO | `GET /pedidos/{id}`, `GET /clientes/busca`, `GET /listar/produtos`, `PATCH /pedidos/{id}` | RF003, RF004 |
| Aprovar Pedido | `aprovarPedido` | GERENTE e FUNCIONARIO | `GET /pedidos/{id}`, `GET /clientes/busca`, `GET /listar/produtos`, `PATCH /pedidos/{id}` | RF007, RF009 |
| Alertas | `alertas` | GERENTE e FUNCIONARIO | `GET /pedidos/consulta`, `GET /clientes/busca` | RF008 |
| Controle Financeiro | `financeiro` | GERENTE | `GET /financeiro/acesso` | RF010 |

## 4. Mapeamento dos endpoints da API

A URL-base da API é definida em `src/services/api.js` por meio da variável `VITE_API_URL`, utilizando `/api` como valor padrão.

| Método | Endpoint | Finalidade |
|---|---|---|
| POST | `/auth/login` | Autenticar o usuário. |
| POST | `/auth/recuperar-senha` | Solicitar recuperação de senha. |
| GET | `/clientes/busca` | Buscar clientes. |
| POST | `/clientes/cadastro` | Cadastrar cliente. |
| GET | `/listar/produtos` | Listar produtos disponíveis. |
| POST | `/pedidos/cadastro` | Cadastrar um novo pedido. |
| GET | `/pedidos/consulta` | Consultar pedidos, com possibilidade de filtros. |
| GET | `/pedidos/{id}` | Buscar os dados de um pedido específico. |
| PATCH | `/pedidos/{id}` | Atualizar informações ou status de um pedido. |
| GET | `/agenda` | Consultar a agenda de pedidos por data. |
| GET | `/financeiro/acesso` | Obter o endereço da planilha financeira externa. |

Os endpoints são acessados pelas funções centralizadas em `src/services/api.js`.

## 5. Funcionamento das funcionalidades

### 5.1. Autenticação e permissões

A autenticação é realizada pela tela de login, que utiliza o endpoint `POST /auth/login`.

As informações da sessão são armazenadas pelo serviço `src/services/auth.js`, utilizando a chave `gabicake.sessao` no armazenamento local do navegador.

O controle de acesso às telas é realizado pelas funções de `src/utils/Permissoes.js`. A aplicação verifica o perfil do usuário antes de permitir o acesso a determinadas funcionalidades.

O frontend também trata a expiração da sessão e o retorno de respostas HTTP 401.

**Observação:** a restrição de acesso no frontend complementa, mas não substitui, a autorização que deve ser aplicada pelo backend.

### 5.2. Pedidos pendentes e agenda

A tela de Pendentes reúne pedidos que ainda não estão em um estado final.

A consulta utiliza `GET /pedidos/consulta`. Para apresentar os pedidos de uma data específica, utiliza também `GET /agenda?data=...`.

A tela permite selecionar pedidos, consultar seus detalhes e atualizar seu status por meio de `PATCH /pedidos/{id}`.

A regra de identificação dos pedidos finalizados está centralizada em `src/utils/Pedidos.js`.

### 5.3. Detalhamento e aprovação de pedidos

A tela de Detalhe do Pedido carrega as informações do pedido e disponibiliza a edição de dados como data prevista e informações de entrega.

A tela de Aprovar Pedido permite aprovar ou cancelar pedidos pendentes, atualizando seu status pela API.

As atualizações são realizadas por meio de `PATCH /pedidos/{id}`.

### 5.4. Alertas

A tela de Alertas utiliza a consulta de pedidos e as informações de clientes para identificar pedidos próximos da data prevista ou atrasados.

Os alertas são organizados conforme a proximidade da data prevista, incluindo pedidos atrasados, para hoje, para amanhã e para os próximos dias.

A identificação de alertas já lidos é armazenada localmente no navegador, utilizando a chave `gabicake.alertasLidos`.

### 5.5. Controle financeiro

A tela de Controle Financeiro utiliza `GET /financeiro/acesso` para obter o endereço da planilha financeira externa.

O frontend valida o endereço recebido e disponibiliza um link para abertura da planilha em outra aba do navegador.

Os registros e as alterações financeiras são realizados diretamente na planilha externa, não sendo mantidos por operações CRUD locais nessa tela.

O acesso à funcionalidade é restrito ao perfil GERENTE no controle de permissões do frontend.

## 6. Arquivos principais do frontend

| Arquivo | Responsabilidade |
|---|---|
| `src/App.jsx` | Controlar a navegação entre as telas e o fluxo principal da aplicação. |
| `src/utils/Permissoes.js` | Definir as telas permitidas para cada perfil. |
| `src/utils/Pedidos.js` | Centralizar regras relacionadas aos status e datas dos pedidos. |
| `src/services/api.js` | Centralizar as chamadas aos endpoints da API. |
| `src/services/auth.js` | Gerenciar os dados da sessão e a autenticação no frontend. |
| `src/pages/Pendentes.jsx` | Apresentar pedidos pendentes e agenda. |
| `src/pages/DetalhePedido.jsx` | Apresentar e editar os dados de um pedido. |
| `src/pages/AprovarPedido.jsx` | Permitir aprovação e cancelamento de pedidos. |
| `src/pages/Alertas.jsx` | Apresentar alertas relacionados aos pedidos. |
| `src/pages/ControleFinanceiro.jsx` | Disponibilizar acesso à planilha financeira externa. |

## 7. Observações e limitações

- O mapeamento descreve a implementação do frontend e os endpoints que ele utiliza.
- A liberação de telas no frontend não garante, isoladamente, a segurança das operações. A autorização também deve ser validada no backend.
- Os nomes dos campos enviados na atualização de endereço de entrega devem ser conferidos com o contrato definitivo da API.
- A validação funcional das telas com os usuários e dados da seed final deve ser registrada nas evidências de teste da Sprint 6.
- A aprovação deste documento não representa, por si só, a validação de todas as operações no ambiente integrado.

## 8. Referências

- `src/App.jsx`
- `src/utils/Permissoes.js`
- `src/utils/Pedidos.js`
- `src/services/api.js`
- `src/services/auth.js`
- `docs/kt/interface.md`
- `docs/kt/seed.md`
- `docs/Definição de Contrato da API.md`
- `docs/Matriz de Rastreabilidade.md`