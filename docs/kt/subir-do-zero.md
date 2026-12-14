# Instalar e atualizar o Gabi Cake localmente

Abra o Docker Desktop e use a pasta do `docker-compose.yml`. A imagem do PostgreSQL fornece as ferramentas de banco. Os comandos `docker compose` abaixo funcionam no PowerShell e no Bash. Pare ao primeiro erro.

## Primeira instalação

1. Extraia o ZIP ou [clone o repositório](../../README.md). Se já usou esta aplicação no computador, confira [Atualizar uma cópia antiga](#atualizar-uma-cópia-antiga) antes de iniciar.
2. Crie o `.env` somente se faltar. No PowerShell, execute

   ```powershell
   if (!(Test-Path .env)) { Copy-Item .env.example .env }
   notepad .env
   ```

   No Bash, use `test -f .env || cp .env.example .env` e edite o arquivo. O Git ignora o `.env`. Confira se o Windows salvou o nome correto, sem `.txt` no final.

3. Escolha uma senha local para `POSTGRES_PASSWORD`. Na primeira instalação o banco padrão é `gabicake`. Se a porta 5432 estiver ocupada, altere só `DB_HOST_PORT` para `5433`. [Todas as variáveis](variaveis-de-ambiente.md)
4. Confira a configuração e suba o projeto.

   ```sh
   docker compose config --quiet
   docker compose up -d --build
   docker compose ps -a
   ```

A primeira inicialização com volume vazio executa os scripts 01 a 09 de `db/init/` em ordem e inclui os dados de teste. A carga opcional em `db/seed/` segue [outro procedimento](seed.md).

## Conferir o acesso

Espere a API responder com `"status":"UP"`. Confira primeiro [a API direta](http://localhost:8080/actuator/health) e depois [a mesma rota pelo frontend](http://localhost:3000/api/actuator/health). Se apenas a primeira funcionar, confira o nginx, a porta 8080 e os logs do frontend.

Abra [o sistema](http://localhost:3000) e teste uma conta de demonstração da instalação local. As contas podem ser diferentes em bases já utilizadas.

| Perfil | Login | Senha de demonstração |
|---|---|---|
| Gerente | `gabriela.almeida` | `Senha@123` |
| Funcionária | `marina.costa` | `Senha@123` |

Apenas a gerente vê o controle financeiro. Confira as rotas em [Swagger](http://localhost:8080/swagger-ui/index.html). Para encerrar a aplicação mantendo os dados, use `docker compose down`.

## Atualizar uma cópia antiga

Um novo ZIP ou clone pode usar o mesmo volume Docker do projeto anterior. Recupere o `.env` da cópia que funcionava ou crie um a partir do modelo com a senha já gravada no banco. O Compose usa o projeto `gabicake` por padrão. Se trocou de máquina, contexto Docker ou nome de projeto, confirme o volume em `docker volume ls` antes de iniciar. Um volume vazio será inicializado automaticamente.

```sh
docker compose config --quiet
docker compose up -d --wait db
docker compose exec -T db psql -X -U gabicake -d postgres -P pager=off -c "SELECT datname FROM pg_database WHERE NOT datistemplate ORDER BY datname"
```

Se o usuário local for diferente, troque `-U gabicake` pelo proprietário correto. Use o nome exato do banco de trabalho. Por exemplo, se a lista mostra `gabicakeDB`, grave `POSTGRES_DB=gabicakeDB` no `.env` e repita `docker compose up -d --wait db`. Se o banco esperado não aparecer, confira o volume e as cópias de segurança antes de prosseguir.

```sh
docker compose run --rm atualizar-banco --verificar
```

- **Banco atualizado** — use `docker compose up -d --build` e confira o acesso.
- **Pendente** — siga [a rotina de migração](migracoes.md#atualizar-uma-base-local). Se o projeto estiver no OneDrive, escolha primeiro uma pasta privada de backup.
- **Erro** — preserve o volume e confira a tabela abaixo.

## Problemas comuns

| Sinal | Como agir |
|---|---|
| `POSTGRES_PASSWORD is missing a value` | Confira `.env` na raiz e se a variável tem valor. Variáveis do terminal têm prioridade sobre o arquivo. |
| `bind` ou `port is already allocated` na 5432 | Escolha outra `DB_HOST_PORT` e rode `docker compose up -d --wait db`. Mantenha a porta interna 5432. |
| `password authentication failed` | Confira a senha já gravada no volume. Se precisar trocá-la, use [o procedimento com senha oculta](senhas-e-chaves.md#senha-do-banco-local). |
| `database ... does not exist` | Liste os bancos via `postgres` e corrija `POSTGRES_DB`. Verifique as letras maiúsculas. |
| `Schema validation` ou falta de `cliente_telefone` | Rode a verificação de migrações. A versão 09 cria essa tabela e adiciona campos a `item_pedido`. |
| Backend em `Restarting`, HTTP 502 ou mensagem genérica de login | O estado `healthy` do banco indica que o servidor aceita conexões. Confira a senha, o destino, as migrações e os logs do backend. |
| API em `UP` e credenciais de login recusadas | Confira a conta usada e se está ativa. A senha do PostgreSQL é separada da senha da tela. |
| Docker indisponível | Inicie o Docker Desktop e confira `docker compose version`. |

```sh
docker compose ps -a
docker compose logs --tail=100 backend
docker compose logs --tail=20 frontend
```

Compartilhe apenas as linhas relevantes, sem senhas, tokens ou dados pessoais. Consulte [logs](logs.md), [CI](ci.md) e [ambiente hospedado](../deploy.md).
