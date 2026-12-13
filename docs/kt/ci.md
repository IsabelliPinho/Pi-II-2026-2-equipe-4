# Integração contínua (CI)

O CI é um fluxo do GitHub Actions que valida o projeto automaticamente. Ele está em [`.github/workflows/ci.yml`](../../.github/workflows/ci.yml) e roda:

- em todo **Pull Request** para a `main`;
- em todo **push** direto na `main`.

O resultado aparece no próprio Pull Request, na aba **Checks** (e como ✔ ou ✘ ao lado do PR). Um PR com o CI vermelho não deve ser mesclado antes de a falha ser entendida.

## O que o CI faz

O fluxo tem dois jobs independentes, que rodam em paralelo:

| Job | O que faz | O que prova |
|---|---|---|
| **Backend - testes** | Instala o Java 25, entra em `backend/` e roda `mvn -B test` | O código compila e os testes automatizados passam. Os testes usam H2 em memória, então não precisam de banco |
| **Subida do zero com Docker** | Copia o `.env.example` para `.env`, roda `docker compose up --build -d`, espera a API, faz login, confere `401` sem token e `200` com token na rota `/listar/produtos`, erra a senha 3 vezes e confere que o login fica bloqueado (RN006) e confere que o front responde `200` | Um clone novo sobe só com Docker e funciona de ponta a ponta |

No fim do segundo job, o CI mostra o estado dos containers e as últimas 100 linhas dos logs, e depois derruba tudo (`docker compose down -v`).

O login do job usa a conta de demonstração do seed (`gabriela.almeida`, `Senha@123`), que é pública e só existe no ambiente de teste. O token nunca é impresso no log.

## Como ler uma falha

1. No Pull Request, clique em **Details** ao lado do check vermelho (ou abra a aba **Actions** do repositório e escolha a execução).
2. Clique no job que falhou e abra o passo marcado com ✘. O erro aparece no final do texto do passo.
3. Se o passo falho for **Rodar os testes**, procure por `FAIL`, `Tests run:` ou `ERROR` no texto. Ele indica a classe e o teste.
4. Se o passo falho for **Aguardar a API**, o log do backend é impresso logo em seguida. Procure a primeira exceção (`Caused by:`).
5. Se o passo falho for **login e autorização**, a linha `sem token: X | com token: Y` mostra os códigos recebidos. O esperado é `401` e `200`.

## Falhas mais comuns

| Passo | Causa provável | O que fazer |
|---|---|---|
| Rodar os testes | Um teste quebrou com a mudança do PR | Reproduza localmente (veja abaixo) e corrija o código ou o teste |
| Subir banco, backend e frontend | Erro de compilação ou de Dockerfile | Rode `docker compose up --build` localmente e leia o erro |
| Aguardar a API | O backend não iniciou: entidade diferente do banco (`validate`), script SQL com erro ou configuração faltando | Leia o log do backend impresso no passo |
| Bloqueio após 3 senhas erradas | O bloqueio de login (RN006) deixou de funcionar, ou o usuário `paulo.ribeiro` do seed mudou | Veja `UsuarioService.autenticar` e `db/init/06-seed-usuarios.sql` |
| Login e autorização | Seed alterado (usuário ou senha de demonstração diferentes) ou regra de autorização mudou | Confira `db/init/06-seed-usuarios.sql` e [../autorizacao.md](../autorizacao.md) |
| Conferir o frontend | Build do front falhou | Rode `npm run build` na pasta `frontend` e leia o erro |

## Reproduzir localmente

**Testes do backend** (precisa de JDK 25 e Maven, ou só do Docker):

```bash
cd backend
mvn test
```

Sem Java instalado, a partir da raiz:

```bash
docker run --rm -v "$PWD/backend":/app -w /app maven:3.9-eclipse-temurin-25 mvn -B test
```

No Git Bash do Windows, coloque `MSYS_NO_PATHCONV=1` antes do `docker run`, para o caminho do volume não ser convertido. Mais sobre testes em [backend.md](backend.md).

**Subida do zero:** siga [subir-do-zero.md](subir-do-zero.md). O job do CI repete esses mesmos passos.

## Como alterar o CI

- Para adicionar um passo (por exemplo, testes do front), edite `.github/workflows/ci.yml` em uma branch e abra um PR. O CI do próprio PR já usa o arquivo novo.
- O arquivo está em YAML: a indentação importa, e um erro de sintaxe aparece na aba **Actions** como falha do fluxo.
- A versão do Java do CI (`java-version: "25"`) deve acompanhar a do `backend/pom.xml` (`java.version`) e a do `backend/Dockerfile`.

## Proteger a `main` (opcional, feito pelo dono do repositório)

Em **Settings → Branches → Branch protection rules** da `main`, marque **Require status checks to pass before merging** e escolha os dois jobs. Assim, nenhum PR com o CI vermelho pode ser mesclado. Essa configuração exige permissão de administrador do repositório.
