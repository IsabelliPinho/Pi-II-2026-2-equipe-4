# Frontend: camada de acesso à API

Como o front conversa com o backend. Todas as chamadas passam por **um** arquivo: `frontend/src/services/api.js`. As telas nunca usam `fetch` direto.

## Endereço da API

```js
export const BASE_URL = import.meta.env.VITE_API_URL ?? "/api";
```

| Ambiente | Valor de `VITE_API_URL` | Resultado |
| :---- | :---- | :---- |
| Local com Docker (`http://localhost:3000`) | não definida | usa `/api`; o nginx encaminha `/api/x` para `http://backend:8080/x` |
| `npm run dev` | não definida | usa `/api`; o Vite encaminha para `http://localhost:8080` |
| Hospedado (Vercel) | `https://gabicake-api.onrender.com` | chama a API direto |

`VITE_API_URL` é lida **na hora do build**. Mudou o valor? Publique o front de novo. Detalhes em [variáveis de ambiente](http://variaveis-de-ambiente.md) e [deploy](../deploy.md).

## Como uma chamada funciona

```
Tela  →  função de api.js  →  request()  →  fetch  →  backend
                                  │
                                  ├─ anexa  Authorization: Bearer <token>   (se houver token)
                                  ├─ resposta OK       → devolve o JSON (ou null no 204)
                                  └─ resposta com erro → lança ApiError(status, codigo, message)
```

A função `request(path, opções)` faz o trabalho comum:

1. Monta os cabeçalhos (`Content-Type: application/json`) e anexa o token da sessão.  
2. Chama `fetch` em `BASE_URL + path`.  
3. Se o servidor não responde, lança `ApiError` com `status 0` e código `REDE`.  
4. Se a resposta vem com erro, lê o JSON `{ error, message }` do backend e lança `ApiError`.  
5. Se o erro é **401** numa rota protegida, encerra a sessão local (veja [autenticação](http://frontend-autenticacao.md)).

A opção `semToken: true` desliga o envio do token. Só `login` e `recuperarSenha` a usam.

## `ApiError`

```js
err.status   // número HTTP (0 = sem conexão)
err.codigo   // campo "error" do backend, "REDE" ou "ERRO"
err.message  // texto pronto para mostrar ao usuário
```

Os códigos que o backend envia estão na tabela de erros do [KT do backend](http://backend.md). As telas usam `err.status` ou `err.codigo` quando precisam de um tratamento especial, como o `409` ao excluir um cliente com pedidos ou o `DUPLICATE_CLIENT` no cadastro.

## Funções disponíveis

| Função | Método e rota | RF |
| :---- | :---- | :---- |
| `login(usuario, senha)` | `POST /auth/login` | RF012 |
| `logout()` | `POST /auth/logout` | RF012 |
| `recuperarSenha(usuario)` | `POST /auth/recuperar-senha` | — |
| `cadastrarUsuario({ nome, login, senha, perfil })` | `POST /usuarios/cadastro` (só gerente) | — |
| `buscarClientes(busca)` | `GET /clientes/busca?busca=` | RF002 |
| `buscarClientePorId(id)` | `GET /clientes/{id}` | RF002 |
| `cadastrarCliente(cliente)` | `POST /clientes/cadastro` | RF001 |
| `excluirCliente(id)` | `DELETE /clientes/{id}` (409 se houver pedidos) | RF001 |
| `listarProdutos()` | `GET /listar/produtos` | RF003 |
| `cadastrarPedido(pedido)` | `POST /pedidos/cadastro` | RF003 |
| `consultarPedidos({ status, inicio, fim })` | `GET /pedidos/consulta` | RF003 |
| `buscarPedido(id)` | `GET /pedidos/{id}` | RF003 |
| `atualizarPedido(id, alteracoes)` | `PATCH /pedidos/{id}` | RF004, RF007, RF009 |
| `buscarAgenda(data)` | `GET /agenda?data=AAAA-MM-DD` | RF006 |
| `verificarEntrega(endereco)` | `POST /verificar/entrega` | RF011 |
| `obterAcessoFinanceiro()` | `GET /financeiro/acesso` | RF010 |

Para a lista de quais telas usam cada rota, veja [mapeamento de telas](http://mapeamento-telas.md). Para o contrato de cada rota, abra o Swagger em `http://localhost:8080/swagger-ui/index.html`.

## Como usar numa tela

Padrão usado nas telas (exemplo de `Pedido.jsx`):

```
import { listarProdutos } from "../services/api";

const [carregando, setCarregando] = useState(true);
const [erro, setErro] = useState("");

useEffect(() => {
    async function carregar() {
        try {
            setProdutos(await listarProdutos());
        } catch (err) {
            setErro(err.message);          // texto já pronto para o usuário
        } finally {
            setCarregando(false);
        }
    }
    carregar();
}, []);
```

Toda tela que chama a API precisa de três estados: **carregando**, **erro** e **vazio**.

## Armadilhas

- A rota `GET /pedidos/consulta` devolve a lista com `statusPedido`; algumas telas buscam o nome do cliente à parte com `buscarClientes`, porque a lista não traz o nome.  
- Valores em dinheiro: o front trabalha em centavos e converte com `moeda()` (`utils/Pedidos.js`). Não faça conta com decimal do JavaScript.  
- Datas: o backend manda e recebe data local sem fuso (`2026-12-04T15:00:00`). Use `formatarData` e `agoraNaLoja` de `utils/Pedidos.js` e **não** converta para UTC.  
- `services/Clientes.jsx`, `Pedidos.jsx` e `Produtos.jsx` são arquivos antigos sem uso. Não os tome como modelo.