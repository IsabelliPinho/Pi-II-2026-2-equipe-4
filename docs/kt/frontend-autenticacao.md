# Frontend: como a autenticação funciona

O login, a guarda do token e o controle de telas por perfil. A verificação de verdade acontece no backend; o front só organiza a navegação.

Arquivos: `src/services/auth.js`, `src/services/api.js`, `src/pages/Login.jsx`, `src/App.jsx` e `src/utils/Permissoes.js`.

## Visão geral

```
Login.jsx → login() → POST /auth/login → { id, nome, login, perfis, perfil, token }
         → salvarSessao() grava no navegador
         → App.entrar() abre a tela inicial do perfil

Cada chamada seguinte: api.js lê o token e envia  Authorization: Bearer <token>

Backend responde 401 → sessaoExpirou() limpa a sessão → App volta ao login com aviso
```

## Onde a sessão fica

`localStorage`, na chave `gabicake.sessao`, como JSON:

```json
{ "token": "...", "id": 1, "nome": "...", "login": "...", "perfis": ["GERENTE"], "perfil": "GERENTE" }
```

| Função (`auth.js`) | O que faz |
| :---- | :---- |
| `salvarSessao(dados)` | Grava a resposta do login. |
| `obterSessao()` | Lê a sessão completa (ou `null`). |
| `obterToken()` / `obterPerfil()` | Atalhos para o token e o perfil. |
| `estaAutenticado()` | `true` só se houver `id` **e** `token`. |
| `limparSessao()` | Apaga a sessão do navegador. |
| `sessaoExpirou()` | Limpa a sessão e dispara o evento `gabicake:sessao-expirada`. |

Os alertas lidos (RF008) ficam em outra chave por conta: `gabicake.alertasLidos.v2.<id do usuário>`.

## Login

1. `Login.jsx` confere se usuário e senha foram preenchidos.  
2. Chama `login(usuario, senha)`, que usa `semToken: true`.  
3. Em caso de sucesso, `salvarSessao(sessao)` e depois `entrar(sessao)`, em `App.jsx`.  
4. `entrar` abre `obterTelaInicial(perfil)`: **Dashboard** para GERENTE e FUNCIONARIO, **Novo Pedido** para CLIENTE.  
5. Em caso de erro, a mensagem do backend aparece na tela de login.

O link "Criar conta" do login só leva ao cadastro se o usuário que entrou for GERENTE. Qualquer outro perfil é desconectado com o aviso "Apenas a gerência pode criar contas".

A recuperação de senha **não é automática**. A tela só orienta a pedir a redefinição à gerente (veja [senhas e chaves](http://senhas-e-chaves.md) para o procedimento no banco).

## Token enviado em toda requisição

Em `api.js`, `request()` lê o token com `obterToken()` e adiciona o cabeçalho `Authorization: Bearer <token>`. Só `login` e `recuperarSenha` não o enviam.

## Sessão expirada

A API responde 401 quando o token é inválido ou expirou. O backend define a duração: **8 horas**, ou **30 minutos sem uso** (veja [KT do backend](http://backend.md)). Quando isso acontece:

1. `api.js` chama `sessaoExpirou()`.  
2. `App.jsx` escuta o evento, esvazia carrinho e pedido criado e volta ao login com o aviso "Sua sessão expirou. Entre novamente."

Logout manual (`sair()` em `App.jsx`): chama `POST /auth/logout` para revogar a sessão no servidor e limpa a sessão local mesmo que o servidor não responda.

## Controle por perfil

Perfis: `GERENTE`, `FUNCIONARIO`, `CLIENTE`. A lista de telas de cada um está em `PERMISSOES`, em `src/utils/Permissoes.js`.

| Tela | GERENTE | FUNCIONARIO | CLIENTE |
| :---- | :---: | :---: | :---: |
| Cadastro de conta | ✅ | — | — |
| Dashboard, Clientes, Consultar Pedido, Pendentes, Alertas | ✅ | ✅ | — |
| Detalhe do pedido | ✅ | ✅ | — |
| Editar pedido e Aprovar pedido | ✅ | — | — |
| Controle Financeiro | ✅ | — | — |
| Novo Pedido, Carrinho, Dados do cliente, Pedido realizado | ✅ | ✅ | ✅ |

Fonte da tabela: `PERMISSOES` em `Permissoes.js`. Se ele mudar, esta tabela e o [mapeamento de telas](http://mapeamento-telas.md) precisam mudar junto.

Duas regras de ação têm função própria: `podeCancelarPedido` e `podeExcluirCliente`, ambas só para GERENTE.

### Onde a guarda é aplicada

`App.jsx` verifica em dois pontos:

- um `useEffect` redireciona ao login se não houver sessão, ou à tela inicial do perfil se a tela não for permitida;  
- `telaAtual` troca a tela na hora de renderizar, para uma tela proibida nunca aparecer nem por um instante.

`BarraNavegacao.jsx` mostra só os itens de menu que o perfil pode abrir.

## Importante: o front não protege os dados

Esconder uma tela ou botão é só conveniência. Quem **impede** o acesso é o backend: `AuthInterceptor` responde 401 sem sessão e 403 com perfil sem permissão ([backend](http://backend.md), [autorização](../autorizacao.md)). Nunca confie em `Permissoes.js` como única barreira.

## Limites conhecidos

- O token fica em `localStorage`, que é legível por qualquer script da mesma página. É uma escolha simples para esta versão; não coloque conteúdo de terceiros na página.  
- Recarregar a página sempre abre o login, mesmo com token válido guardado.  
- Não há renovação automática do token. Ao expirar, é preciso entrar de novo.

## Como testar

1. Entre com um usuário de cada perfil (usuários de teste em [usuários e perfis](http://usuarios-e-perfis.md)) e confira o menu e a tela inicial.  
2. Apague a chave `gabicake.sessao` no DevTools (Application → Local Storage) e clique em qualquer botão: deve voltar ao login.  
3. Para forçar a expiração, encerre as sessões no banco (veja "Encerrar sessões" em [senhas e chaves](http://senhas-e-chaves.md)) e use o sistema: deve aparecer "Sua sessão expirou".