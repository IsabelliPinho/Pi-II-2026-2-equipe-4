# Usuários e perfis

Como o acesso ao sistema é organizado, como criar um usuário e o que cada perfil pode fazer. Os comandos partem da raiz do repositório. Para trocar senhas e encerrar sessões, veja [senhas-e-chaves.md](senhas-e-chaves.md).

## Visão geral

- Quem entra no sistema é um **usuário**, com `login` e senha.
- Cada usuário tem um ou mais **perfis**. Existem dois: `GERENTE` e `FUNCIONARIO`.
- O perfil decide quais rotas da API o usuário pode chamar. A regra está em `backend/src/main/java/com/gabicake/api/security/RegrasDeAcesso.java`, baseada na Matriz de Autorização (`docs/Matriz de Autorização.pdf`, citada no código).
- Depois do login, o sistema entrega um **token de sessão**. O front o envia a cada requisição e a API confere o token e o perfil.

## Tabelas

Criadas em `db/init/04-usuarios-perfis.sql` (e `sessao` em `db/init/07-requisitos-essenciais.sql`).

| Tabela | Para que serve | Colunas principais |
|---|---|---|
| `perfil` | Lista de perfis | `id`, `nome` (maiúsculas, único), `descricao` |
| `usuario` | Quem pode entrar | `id`, `login`, `senha_hash`, `nome`, `ativo`, `gerente_id`, `criado_em`, `tentativas_falhas`, `bloqueado_ate` |
| `usuario_perfil` | Liga usuário a perfil (N:N) | `usuario_id`, `perfil_id` |
| `sessao` | Sessões abertas | `usuario_id`, `token_hash`, `criada_em`, `ultimo_acesso_em` e a data de expiração |

Regras que o próprio banco garante:

- `login`: único, de 3 a 60 caracteres, só letras minúsculas, números, ponto, hífen e sublinhado.
- `senha_hash`: precisa ter formato de hash BCrypt. **A senha pura nunca é gravada.**
- Um perfil que está em uso não pode ser apagado. Apagar um usuário apaga seus vínculos de perfil e suas sessões.
- `ativo = false` impede o login **sem apagar** o usuário.
- `gerente_id` liga o usuário ao registro de gerente (fica vazio para funcionário). Os gerentes que já existiam foram convertidos em usuários pelo script do banco.

## Perfis

| Perfil | O que pode |
|---|---|
| `GERENTE` | Tudo: clientes, pedidos (inclusive cancelar), agenda, lembretes, verificação de entrega, financeiro e cadastro de usuários |
| `FUNCIONARIO` | Clientes, pedidos (cadastrar, consultar e alterar), agenda, lembretes e verificação de entrega. **Não** acessa o financeiro, **não** cria usuários e **não** cancela pedidos |

O cancelamento de pedido é verificado no controller, além da matriz. Rotas que não aparecem na matriz exigem apenas estar autenticado. As rotas públicas são só o login (`POST /auth/login`), o `/actuator` e o preflight de CORS.

## Contas do ambiente de demonstração

Os scripts de `db/init` e de `db/seed` criam contas **só para demonstração local**. A senha delas (`Senha@123`) é pública e **não vale no ambiente hospedado**.

| Login | Perfil | Situação |
|---|---|---|
| `gabriela.almeida` (e os outros 9 gerentes do seed) | `GERENTE` | ativa |
| `marina.costa` | `FUNCIONARIO` | ativa |
| `paulo.ribeiro` | `FUNCIONARIO` | ativa |
| `renata.dias` | `FUNCIONARIO` | **inativa** (não consegue entrar) |

## Criar um usuário

### Pela API (recomendado)

Só um **gerente** pode criar usuários (`POST /usuarios/cadastro`). O corpo tem quatro campos: `nome`, `login`, `senha` e `perfil` (`GERENTE` ou `FUNCIONARIO`). No Git Bash, com o sistema no ar em `http://localhost:8080`:

```bash
API=http://localhost:8080

# 1) login de um gerente (a senha é digitada sem aparecer na tela)
read -s -p "Senha do gerente: " SENHA_GERENTE; echo
TOKEN=$(curl -s -X POST "$API/auth/login" -H "Content-Type: application/json" \
  -d "{\"login\":\"gabriela.almeida\",\"senha\":\"$SENHA_GERENTE\"}" \
  | sed -E 's/.*"token":"([^"]*)".*/\1/')
unset SENHA_GERENTE

# 2) senha do novo usuário
read -s -p "Senha do novo usuário: " SENHA_NOVA; echo

# 3) criar
curl -s -X POST "$API/usuarios/cadastro" \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer $TOKEN" \
  -d "{\"nome\":\"Nome Sobrenome\",\"login\":\"nome.sobrenome\",\"senha\":\"$SENHA_NOVA\",\"perfil\":\"FUNCIONARIO\"}"
unset SENHA_NOVA TOKEN
```

Sucesso devolve o usuário criado (código `201`). Para o ambiente hospedado, use `API=https://gabicake-api.onrender.com`.

O que a API valida:

- `nome`: obrigatório, até 120 caracteres.
- `login`: o formato acima. É convertido para minúsculas e os espaços das pontas são removidos.
- `senha`: de **8 caracteres no mínimo** até 72 bytes (limite do BCrypt).
- `perfil`: precisa existir na tabela `perfil`.
- Login repetido é recusado, com a mensagem "Já existe um usuário com este login."

Os erros voltam em JSON, com os campos `error` e `message`. Sem token, a API responde `401`. Com o token de um funcionário, responde `403`.

### Pelo banco (Supabase)

Use quando não houver nenhum gerente com acesso. No **SQL Editor** do Supabase, troque o login, o nome, o perfil e a senha. Mantenha os `$pw$` em volta da senha, para caracteres especiais não quebrarem o comando:

```sql
insert into usuario (login, senha_hash, nome)
values ('nome.sobrenome',
        extensions.crypt($pw$SENHA_AQUI$pw$, extensions.gen_salt('bf', 10)),
        'Nome Sobrenome');

insert into usuario_perfil (usuario_id, perfil_id)
select u.id, p.id from usuario u, perfil p
where u.login = 'nome.sobrenome' and p.nome = 'FUNCIONARIO';
```

Depois de rodar, apague a senha do texto do editor. Nunca coloque senha real em print, issue ou commit.

## Consultar usuários

```sql
select u.login, u.nome, u.ativo, string_agg(p.nome, ', ') as perfis
from usuario u
left join usuario_perfil up on up.usuario_id = u.id
left join perfil p on p.id = up.perfil_id
group by u.id
order by u.login;
```

No ambiente local, rode no container do banco:

```bash
docker compose exec -T db sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"' <<'SQL'
select login, nome, ativo from usuario order by login;
SQL
```

## Desativar e reativar

```sql
update usuario set ativo = false where login = 'nome.sobrenome';  -- desativa
update usuario set ativo = true  where login = 'nome.sobrenome';  -- reativa
```

Um usuário inativo recebe a mesma mensagem de uma senha errada. Para derrubar as sessões que ele já tinha abertas, veja [senhas-e-chaves.md](senhas-e-chaves.md).

## Criar um novo perfil

Um perfil novo exige **banco e código**, porque as permissões ficam no código:

1. Inserir o perfil no banco, com nome em maiúsculas e sublinhados (por exemplo, `ATENDENTE`) e uma descrição:
   ```sql
   insert into perfil (nome, descricao) values ('ATENDENTE', 'Descrição do perfil.');
   ```
2. Declarar o nome em `security/Perfis.java`.
3. Incluir o perfil nos conjuntos de permissão de `security/RegrasDeAcesso.java` (por exemplo, o conjunto `TODOS`). Sem isso, o usuário faz login, mas as rotas o recusam com `403`.
4. Rodar os testes (`mvn test`), reconstruir e publicar, como em [subir-do-zero.md](subir-do-zero.md). O CI confere o resultado: [ci.md](ci.md).

## Sessões

- O token de sessão é um valor aleatório de 32 bytes. No banco fica só o **hash SHA-256** dele, nunca o token.
- A sessão vale **8 horas** no total e expira após **30 minutos sem uso**.
- `POST /auth/logout` encerra a sessão atual.
- O sistema **não usa chave de assinatura**: o token não é um JWT, é um valor opaco que só a API consegue validar consultando a tabela `sessao`.

## Limitações conhecidas

- **Bloqueio por tentativas de login não está implementado.** O Documento de Requisitos (RF012 e RN006) prevê bloquear temporariamente o acesso após 3 tentativas erradas. As colunas `tentativas_falhas` e `bloqueado_ate` existem no banco e na entidade, mas **nenhuma regra de login as usa**: um login com senha errada devolve sempre "Dados de acesso inválidos." e pode ser repetido sem limite.
- A API **não tem rota para trocar senha** nem para desativar usuário. Isso é feito pelo banco, como descrito aqui e em [senhas-e-chaves.md](senhas-e-chaves.md).
