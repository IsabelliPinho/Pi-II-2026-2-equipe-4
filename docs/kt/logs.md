# Logs

Este guia mostra onde ver o que o sistema está fazendo, localmente (Docker Compose) e no ambiente hospedado, e como começar a investigar um problema. Os comandos partem da raiz do repositório.

## Ambiente local (Docker Compose)

Cada serviço (`db`, `backend` e `frontend`) escreve seus logs na saída padrão do container, e o Docker os guarda.

| O que fazer | Comando |
|---|---|
| Ver o estado dos containers | `docker compose ps` |
| Acompanhar o log do backend em tempo real | `docker compose logs -f backend` |
| Ver as últimas 60 linhas do backend | `docker compose logs --tail=60 backend` |
| Ver o log do banco | `docker compose logs --tail=60 db` |
| Ver o log do front (nginx) | `docker compose logs --tail=60 frontend` |
| Ver tudo de uma vez | `docker compose logs --tail=100` |
| Sair do modo `-f` | `Ctrl+C` (não para o container) |

O Docker Desktop também mostra os logs de cada container na aba **Containers**, ao clicar no nome dele.

Para filtrar por palavra, no Git Bash: `docker compose logs backend | grep -i error`. No PowerShell: `docker compose logs backend | Select-String -Pattern "error"`.

### O que aparece no log do backend

- **Inicialização:** o Spring Boot mostra o início da aplicação, a conexão com o banco e a linha `Started ApiApplication`. Se o backend não sobe, a causa aparece em uma linha `Caused by:` perto do fim.
- **Comandos SQL:** `spring.jpa.show-sql` vem ligado por padrão (`true`), então cada comando SQL executado é impresso. Isso ajuda a depurar, mas deixa o log extenso. Para desligar localmente, veja [variaveis-de-ambiente.md](variaveis-de-ambiente.md).
- **Erros da API:** as exceções de negócio são devolvidas ao cliente como JSON `{ "error": "...", "message": "..." }`. Os códigos mais comuns são `401` (sem token ou token inválido) e `403` (perfil sem permissão). A causa de um `500` aparece no log do backend.

### Verificar se a API está viva

Abra http://localhost:8080/actuator/health. A resposta esperada contém `"status":"UP"`. O `docker compose ps` mostra o `db` como `healthy` quando o banco aceita conexões.

## Ambiente hospedado

| Serviço | Onde ver os logs |
|---|---|
| Backend (Render) | No painel do Render, serviço `gabicake-api`, aba **Logs**. Mostra o log do build e o do serviço em execução, com busca por texto |
| Banco (Supabase) | No painel do projeto `GabiCake`, menu **Logs** (logs do Postgres e das conexões) |
| Frontend (Vercel) | No painel do projeto `gabicake`, aba **Deployments**, ao abrir uma versão, o log do build. O front é estático e não tem log de execução |

No ambiente hospedado, o SQL não é impresso (`SPRING_JPA_SHOW_SQL=false`), para não expor consulta nem dados.

A primeira requisição depois de um tempo parado pode levar cerca de 1 minuto, porque a instância gratuita do Render "dorme". Nos logs, isso aparece como o serviço reiniciando e o Spring Boot iniciando de novo. Não é um erro.

## Roteiro para investigar um problema

1. O sistema está de pé? `docker compose ps` (local) ou o status do serviço no Render.
2. A API responde? `/actuator/health` deve mostrar `UP`.
3. Qual é o erro? `docker compose logs --tail=60 backend` e procure o primeiro `ERROR` ou `Caused by:`.
4. O erro é de banco? Veja `docker compose logs --tail=60 db` e confira a senha e o `.env` ([variaveis-de-ambiente.md](variaveis-de-ambiente.md)).
5. O erro é `401` ou `403`? Confira o perfil do usuário e a matriz em [../autorizacao.md](../autorizacao.md).
6. Não resolveu? Ao pedir ajuda, anexe a saída de `docker compose ps` e as últimas 60 linhas do backend, sem senhas nem tokens.

## Cuidados

- Os logs podem conter nomes e dados de clientes. Antes de anexar em issue, PR ou conversa, apague dados reais. Prints do KT e de evidências usam só dados sintéticos.
- Nunca cole um token de sessão ou uma senha em um log, issue ou mensagem. Se um token vazar, encerre as sessões (veja [senhas-e-chaves.md](senhas-e-chaves.md)).
