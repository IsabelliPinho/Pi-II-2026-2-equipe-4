# Criar e aplicar migrações

O projeto versiona o esquema em arquivos SQL numerados em `db/init/`. O Docker Compose monta essa pasta no diretório de inicialização do PostgreSQL, que executa os arquivos em ordem de nome ao preparar um volume vazio. Para um volume existente, aplique os scripts pendentes com `psql`. No Compose, o Hibernate valida o esquema quando o backend inicia. [Docker Compose](../../docker-compose.yml) · [Reconstrução verificada](../evidencias/evidencia-ciclo-banco.txt)

## Ordem atual

| Arquivo | Efeito |
|---|---|
| [01-schema.sql](../../db/init/01-schema.sql) | Cria cliente, gerente, produto, pedido e item de pedido. |
| [02-seed.sql](../../db/init/02-seed.sql) | Carrega a massa inicial local. |
| [03-indices.sql](../../db/init/03-indices.sql) | Instala `pg_trgm` e cria os índices de busca de clientes. |
| [04-usuarios-perfis.sql](../../db/init/04-usuarios-perfis.sql) | Cria usuários, perfis e seus vínculos. Migra os gerentes cadastrados. |
| [05-senha-hash-gerente.sql](../../db/init/05-senha-hash-gerente.sql) | Exige formato BCrypt na coluna legada de senha do gerente. |
| [06-seed-usuarios.sql](../../db/init/06-seed-usuarios.sql) | Acrescenta funcionários de teste e verifica a presença de usuário ativo por perfil. |
| [07-requisitos-essenciais.sql](../../db/init/07-requisitos-essenciais.sql) | Ajusta pedidos e autenticação. Cria a configuração de loja e as sessões. |
| [08-unicidade-cadastros.sql](../../db/init/08-unicidade-cadastros.sql) | Define a unicidade normalizada para clientes, gerentes e produtos. |
| [09-backend1.sql](../../db/init/09-backend1.sql) | Adiciona telefones e personalizações, completa vínculos de gerentes e valida os status e o link financeiro. |
| [10-unidades.sql](../../db/init/10-unidades.sql) | Define a unidade de venda e armazena o valor de cada novo item de pedido. |

Na migração 10, os nomes que começam com Bolo, Torta ou Naked Cake passam a usar `KG`. Nomes iniciados por Cento usam `CENTO`. Os demais usam `UN`. A classificação só ocorre na migração de registros sem unidade. Confira o catálogo com `SELECT id, nome, preco, unidade FROM produto ORDER BY id`, especialmente se a loja adicionou itens próprios. Para produtos novos, informe a unidade na inclusão. O padrão é `UN`.

Os pedidos anteriores preservam os dados originais. Quando falta o valor gravado, a aprovação calcula uma estimativa com o catálogo atual. Para produtos vendidos por quilo sem peso registrado, considera 1 kg por item.

## Atualizar uma base local

A rotina [atualizar-banco.sh](../../scripts/atualizar-banco.sh) roda dentro do Docker, pelo perfil `manutencao`. Use Docker Compose v2 na raiz do projeto. O ambiente hospedado tem [procedimentos próprios](../deploy.md).

### 1. Conferir o destino

O [guia de instalação](subir-do-zero.md) explica como conferir o volume, o nome e o usuário. Um volume vazio recebe os scripts 01 a 10 na primeira inicialização do serviço `db`. Em volume existente, o PostgreSQL mantém os dados e não reaplica os arquivos de `db/init`.

```sh
docker compose up -d --wait db
docker compose run --rm atualizar-banco --verificar
```

Esse modo consulta os catálogos sem executar migrações. O comando sem argumento faz a mesma verificação. Leia o nome do banco exibido antes de prosseguir. O Compose pode iniciar o serviço `db` se estiver parado.

| Situação | Resultado esperado |
|---|---|
| Banco anterior à 07 ou sem os objetos básicos | A rotina para. Confirme o destino e planeje a recuperação da base antes de tentar novamente. |
| Versão 07 | Pendentes 08, 09 e 10 |
| Versão 08 | Pendentes 09 e 10 |
| Versão 09 | Pendente 10 |
| Versão 10 completa | Nenhuma migração nem novo backup |
| Falha de autenticação ou nome incorreto | A conexão TCP falha. Confira o `.env` e os nomes disponíveis. |

A rotina verifica tabelas e colunas da 07, os três índices únicos da 08 e os principais objetos da 09, incluindo os gatilhos e a tabela `cliente_telefone`. Também verifica a coluna de unidade, sua restrição e a coluna de valor dos itens na 10. A verificação não substitui uma auditoria de tipos, dados e restrições. Use-a apenas nas bases locais deste projeto.

### 2. Proteger os dados e aplicar

O destino padrão é `backups/migracoes/`, já ignorado pelo Git. Se o repositório estiver no OneDrive, use uma pasta privada fora da sincronização. No PowerShell, antes da atualização, rode

```powershell
$env:GABICAKE_BACKUP_DIR = Join-Path $env:LOCALAPPDATA 'GabiCake\backups'
New-Item -ItemType Directory -Force -Path $env:GABICAKE_BACKUP_DIR | Out-Null
```

Essa escolha vale para o terminal atual. Para persistir a pasta, defina `GABICAKE_BACKUP_DIR` no `.env` com caminho absoluto e barras normais. Consulte [variáveis](variaveis-de-ambiente.md).

Se houver pendências, combine uma janela sem acessos. Feche as conexões do DBeaver, pgAdmin e demais clientes. Execute uma linha por vez e pare ao primeiro erro.

```sh
docker compose stop backend
docker compose run --rm atualizar-banco --aplicar
```

No Linux, para gerar cópias com o proprietário do usuário local, crie a pasta de destino com seu usuário antes da primeira verificação. Ao aplicar, use `docker compose run --rm --user "$(id -u):$(id -g)" atualizar-banco --aplicar`.

A rotina recusa outras conexões de clientes à base. Antes de alterar o esquema, cria um arquivo `.dump` com `pg_dump`, lê o arquivo por inteiro com `pg_restore` e registra um SHA-256. Se a cópia falhar, nenhuma migração começa. Guarde o backup e seu `.sha256` em local privado. Eles não entram na rotação dos backups SQL.

Após **Banco atualizado até a migração 10**, execute

```sh
docker compose up -d --build
docker compose run --rm atualizar-banco --verificar
docker compose ps -a
```

Confira [a API pelo frontend](http://localhost:3000/api/actuator/health), faça login e abra um pedido existente. O esperado é encontrar 11 tabelas do projeto, incluindo `cliente_telefone`. O script opcional `db/seed/09-demonstracao-final.sql` fica fora da rotina.

### 3. Em caso de falha

- A rotina interrompe a execução no primeiro erro. Cada script tem sua própria transação. Se a 08 terminou e a 09 falhou, a 08 continua aplicada. Guarde o primeiro backup. Corrija a causa, execute `--verificar` e repita `--aplicar`.
- Se houver cadastros conflitantes, confira os IDs antes de qualquer correção. Os scripts preservam os registros conflitantes para revisão.
- Se aparecer erro ao criar `.atualizacao-em-curso`, confira a permissão da pasta e se alguém está atualizando. Após uma interrupção, confirme que nenhum processo usa a pasta antes de remover apenas esse diretório vazio.
- Se a validação final falhar, mantenha a API parada e confira os objetos e os logs. Evite reaplicar os scripts de carga ou apagar o volume.

### Testar a restauração em outra base

O `.dump` de migração usa `pg_restore`. O procedimento [com arquivos SQL](backup-restauracao.md) usa outro formato. Para testar um arquivo de migração no PowerShell, ajuste o caminho e o usuário e escolha um nome de banco de teste ainda inexistente. Pare se algum comando falhar.

```powershell
$arquivo = 'C:/caminho/para/arquivo.dump'
$esperado = ((Get-Content -LiteralPath "$arquivo.sha256" -Raw) -split '\s+')[0]
if ((Get-FileHash -LiteralPath $arquivo -Algorithm SHA256).Hash -ne $esperado) { throw 'Checksum divergente' }
docker compose cp "$arquivo" db:/tmp/conferencia.dump
if ($LASTEXITCODE -ne 0) { throw 'Falha ao copiar o backup' }
docker compose exec -T db createdb -U gabicake -T template0 gabicake_conferencia
if ($LASTEXITCODE -ne 0) { throw 'Escolha uma base nova e vazia' }
docker compose exec -T db pg_restore -U gabicake -d gabicake_conferencia -1 --exit-on-error /tmp/conferencia.dump
if ($LASTEXITCODE -ne 0) { throw 'Falha na restauração' }
docker compose exec -T db psql -U gabicake -d gabicake_conferencia -c "SELECT (SELECT count(*) FROM cliente) AS clientes, (SELECT count(*) FROM pedido) AS pedidos"
```

Compare com as contagens anteriores à migração. O backup representa o esquema da época da cópia. Planeje com a equipe qualquer troca da base em uso. A conferência acima mantém a base original intacta.

## Conferir dados antigos

* Os contatos principais ficam em `cliente.telefone`. Só números adicionais são gravados em `cliente_telefone`.
* A migração preserva os sete estados dos pedidos e deixa as personalizações antigas vazias.
* Se houver conflito de nome, confira a conta indicada no erro. Só associe um registro preexistente depois de comprovar a identidade e a disponibilidade do vínculo. A migração não associa homônimos automaticamente.
* Confira se `url_planilha_financeira` contém um link HTTPS válido ou `NULL`. A migração recusa links incompatíveis sem apagar o valor atual.
* A tabela adicional usa segurança por linha. Se a aplicação usar uma conta sem privilégios de proprietário, revise as permissões e as políticas dessa conta antes do deploy. Mantenha o acesso anônimo desabilitado.

```sql
-- A primeira consulta deve retornar uma tabela. A segunda deve retornar zero linhas.
SELECT to_regclass('public.cliente_telefone');
SELECT u.id FROM usuario u
JOIN usuario_perfil up ON up.usuario_id = u.id
JOIN perfil p ON p.id = up.perfil_id
WHERE p.nome = 'GERENTE' AND u.gerente_id IS NULL;
```

## Testar em uma base isolada

Execute os testes em uma base de teste com as migrações 01 a 10 e os dados de demonstração. A suíte SQL encerra as alterações de teste com `ROLLBACK`. Sequências de identidade podem avançar.

```bash
docker compose exec -T db sh -c 'psql -X -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"' < db/testes/testes-backend1.sql
cd backend
mvn test
```

Para repetir os testes de persistência com PostgreSQL, defina `SPRING_DATASOURCE_USERNAME` e `SPRING_DATASOURCE_PASSWORD` no ambiente de teste e ajuste o endereço do banco local. A classe usa `validate` para o banco externo. Apenas o H2 em memória usa `create-drop`.

```bash
PG_TEST_URL=jdbc:postgresql://localhost:5432/gabicake_teste \
PG_TEST_DRIVER=org.postgresql.Driver \
PG_TEST_DIALECT=org.hibernate.dialect.PostgreSQLDialect \
mvn test
```

## Próximas migrações

Reserve o próximo número em `db/init/` e inclua na rotina a detecção, a aplicação e o teste da nova versão. Preserve os scripts já publicados. Valide os dados existentes, documente a recuperação e atualize o mapeamento JPA, o [MER](mer-final.md), o [dicionário](dicionario-de-dados.md) e os testes. Verifique a aplicação em banco novo, a atualização de um banco preenchido e a reaplicação.
