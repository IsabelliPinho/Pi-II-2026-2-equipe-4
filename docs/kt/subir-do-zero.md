# Subir o sistema do zero

Este guia leva uma pessoa que nunca viu o projeto do clone do repositório até o login no sistema, usando apenas Git e Docker. Todos os comandos partem da **raiz do repositório** (a pasta que contém o `docker-compose.yml`).

## Pré-requisitos

| Item | Como conferir |
|---|---|
| Git instalado | `git --version` |
| Docker Desktop instalado e **aberto** (inclui o Docker Compose v2) | `docker compose version` |
| Portas livres no computador: 3000 (front), 8080 (API) e 5432 (banco) | nenhum outro programa usando essas portas |
| Internet no primeiro build | as imagens e dependências são baixadas |

Não é preciso instalar Java, Maven, Node nem PostgreSQL.

## Passo a passo

**1. Clonar o repositório e entrar na pasta**

```bash
git clone https://github.com/IsabelliPinho/Pi-II-2026-2-equipe-4.git
cd Pi-II-2026-2-equipe-4
```

Já tem o repositório? Veja a seção "Atualizar uma cópia antiga" mais abaixo.

**2. Criar o arquivo `.env`**

```bash
cp .env.example .env
```

No PowerShell: `Copy-Item .env.example .env`.

Pode deixar os valores como estão para uso local. Para trocar a senha do banco, veja [variaveis-de-ambiente.md](variaveis-de-ambiente.md). O `.env` nunca vai para o Git.

**3. Subir os três serviços**

```bash
docker compose up --build -d
```

O primeiro build leva alguns minutos (de 3 a 6 em uma máquina sem cache). Os seguintes levam menos de 1 minuto.

**4. Conferir se subiu**

```bash
docker compose ps
```

Devem aparecer três serviços: `db` (status `healthy`), `backend` e `frontend`, todos `Up`.

**5. Conferir a API**

Espere cerca de 1 minuto depois do `up` e abra http://localhost:8080/actuator/health. A resposta esperada contém `"status":"UP"`.

**6. Abrir o sistema e entrar**

Abra **http://localhost:3000** e entre com uma conta de demonstração:

| Perfil | Login | Senha |
|---|---|---|
| GERENTE | `gabriela.almeida` | `Senha@123` |
| FUNCIONARIO | `marina.costa` | `Senha@123` |

A gerente vê o menu completo (inclusive Controle Financeiro). A funcionária não vê o Controle Financeiro.

A documentação interativa da API fica em http://localhost:8080/swagger-ui/index.html.

## Como o banco é criado

Na primeira vez que o container do banco sobe com o volume vazio, o PostgreSQL executa em ordem os scripts de `db/init/` (`01` a `08`), que criam as tabelas, os índices, os perfis e os usuários de demonstração. Isso acontece **só quando o volume está vazio**. Os dados ficam no volume `db_data` e continuam existindo entre `docker compose down` e `up`.

O seed de demonstração final (`db/seed/09-demonstracao-final.sql`) não roda sozinho. Para carregá-lo, veja [seed.md](seed.md).

## Parar, reiniciar e apagar tudo

| O que fazer | Comando |
|---|---|
| Ver o que está rodando | `docker compose ps` |
| Parar mantendo os dados | `docker compose down` |
| Subir de novo | `docker compose up -d` |
| Parar e **apagar o banco** (volta ao estado inicial) | `docker compose down -v` |
| Recompilar depois de mudar o código | `docker compose up --build -d` |

## Atualizar uma cópia antiga

Quem já tinha o projeto de sprints anteriores deve atualizar tudo, porque o banco e o `.env` antigos não servem para a versão atual:

```bash
git checkout main
git pull
docker compose down -v
cp .env.example .env
docker compose up --build -d
```

No PowerShell, troque a quarta linha por `Copy-Item .env.example .env -Force`. O `down -v` apaga o banco antigo, e o `.env` precisa ser refeito porque o modelo mudou.

Para conferir que a cópia está atualizada, `git log --oneline -3` deve mostrar os commits mais recentes da `main`, e a pasta `db/` deve existir na raiz.

## Problemas comuns

| O que acontece | Causa provável | O que fazer |
|---|---|---|
| A página não abre | Endereço ou porta errados | Use http://localhost:3000. A porta 6080 era de uma versão antiga |
| A tela abre, mas o login ou os dados não funcionam | Só o front foi iniciado, ou o `docker compose` foi rodado dentro da pasta `frontend` | Rode `docker compose up --build -d` na raiz e confira que `ps` lista os três serviços |
| `port is already allocated` | Outro programa (ou containers de outra tentativa) usa a porta | Rode `docker compose down`; se persistir, feche o programa que usa a porta 3000, 8080 ou 5432 |
| `Cannot connect to the Docker daemon` ou erro de conexão com o Docker | Docker Desktop fechado | Abra o Docker Desktop, espere o ícone indicar que está rodando e repita |
| O login diz que os dados são inválidos, ou o usuário de demonstração não existe | Banco antigo guardado no volume | `docker compose down -v` e suba de novo |
| O `.env.example` fala em JavaFX ou porta 6080 | Branch antiga | `git checkout main && git pull` |
| O backend reinicia sozinho | Banco ainda iniciando, senha do banco diferente da gravada no volume, ou erro de configuração | `docker compose logs --tail=60 backend` mostra o motivo |
| Erro de autenticação do banco depois de mudar `POSTGRES_PASSWORD` | A senha só vale na primeira criação do volume | `docker compose down -v` (apaga os dados) e suba de novo |
| `docker: 'compose' is not a docker command` | Docker Compose v2 ausente | Atualize o Docker Desktop |
| O primeiro build parece parado | Download de dependências | Aguarde; acompanhe com `docker compose logs -f backend` |

Se nada disso resolver, copie o resultado de `docker compose ps` e de `docker compose logs --tail=60 backend` ao pedir ajuda. Mais sobre logs em [logs.md](logs.md).

## Ambiente do cliente (hospedado)

O sistema também está publicado para o cliente, e o acesso e a operação estão descritos em [../deploy.md](../deploy.md). No ambiente hospedado, a primeira requisição depois de um tempo parado pode levar cerca de 1 minuto, porque a instância gratuita "dorme".

## Verificação automática

A cada Pull Request para a `main`, o CI sobe o sistema do zero seguindo estes mesmos passos e confere a API, o login e a autorização. Veja [ci.md](ci.md).
