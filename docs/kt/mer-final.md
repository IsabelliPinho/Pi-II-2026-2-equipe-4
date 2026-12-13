# MER final do Gabi Cake

O modelo após a [migração 09](../../db/init/09-backend1.sql) tem 11 tabelas no esquema `public`. O diagrama mostra as chaves e as colunas usadas nos vínculos. O dicionário reúne os atributos restantes e as regras de cada tabela. [Dicionário de dados](dicionario-de-dados.md) · [Scripts de inicialização](../../db/init/)

```mermaid
erDiagram
    direction LR
    CLIENTE ||--o{ CLIENTE_TELEFONE : possui
    CLIENTE ||..o{ PEDIDO : realiza
    GERENTE |o..o{ PEDIDO : responde_por
    PEDIDO ||..o{ ITEM_PEDIDO : inclui
    PRODUTO ||..o{ ITEM_PEDIDO : compoe
    GERENTE |o..o| USUARIO : vincula
    USUARIO ||--o{ USUARIO_PERFIL : recebe
    PERFIL ||--o{ USUARIO_PERFIL : autoriza
    USUARIO ||..o{ SESSAO : abre

    CLIENTE {
        integer id PK
        varchar telefone "Principal"
    }
    CLIENTE_TELEFONE {
        integer cliente_id PK,FK
        integer ordem PK
        varchar telefone
    }
    GERENTE {
        integer id PK
    }
    PRODUTO {
        integer id PK
    }
    PEDIDO {
        integer id PK
        integer cliente_id FK
        integer gerente_id FK "Opcional conforme o status"
    }
    ITEM_PEDIDO {
        integer id PK
        integer pedido_id FK
        integer produto_id FK
        varchar andar
        varchar cobertura
        varchar decoracao
        varchar restricoes
    }
    USUARIO {
        integer id PK
        integer gerente_id FK,UK "Opcional"
    }
    PERFIL {
        integer id PK
    }
    USUARIO_PERFIL {
        integer usuario_id PK,FK
        integer perfil_id PK,FK
    }
    SESSAO {
        integer id PK
        integer usuario_id FK
    }
    CONFIGURACAO_LOJA {
        integer id PK "Apenas 1"
        numeric raio_entrega_km
        integer antecedencia_minima_horas
        varchar url_planilha_financeira
    }
```

## Cardinalidades e exclusão

| Vínculo | Cardinalidade no banco | Efeito ao excluir o registro referenciado |
|---|---|---|
| `cliente_telefone.cliente_id → cliente.id` | Cada cliente tem um número principal em `cliente` e zero ou mais adicionais. | `CASCADE` remove os números adicionais. |
| `pedido.cliente_id → cliente.id` | Cada pedido pertence a um cliente. Um cliente pode ter zero ou mais pedidos. | `RESTRICT` protege o cliente referenciado. |
| `pedido.gerente_id → gerente.id` | Cada pedido pode referenciar até um gerente. Um gerente pode estar em vários pedidos. | `RESTRICT` protege o gerente referenciado. |
| `item_pedido.pedido_id → pedido.id` | Cada item pertence a um pedido. A FK admite zero ou mais itens por pedido. | `CASCADE` remove os itens junto com o pedido. |
| `item_pedido.produto_id → produto.id` | Cada item referencia um produto. Um produto pode aparecer em vários itens. | `RESTRICT` protege o produto referenciado. |
| `usuario.gerente_id → gerente.id` | Vínculo opcional de um para um nos dois sentidos. A coluna é única. | `RESTRICT` protege o gerente vinculado à conta. |
| `usuario_perfil.usuario_id → usuario.id` | Cada vínculo pertence a um usuário. Um usuário pode ter vários vínculos. | `CASCADE` remove os vínculos do usuário excluído. |
| `usuario_perfil.perfil_id → perfil.id` | Cada vínculo aponta para um perfil. Vários usuários podem compartilhar o perfil. | `RESTRICT` protege o perfil em uso. |
| `sessao.usuario_id → usuario.id` | Cada sessão pertence a um usuário. O usuário pode ter zero ou mais sessões. | `CASCADE` remove as sessões do usuário excluído. |

As chaves estrangeiras usam `ON UPDATE CASCADE`, exceto `sessao.usuario_id`, que usa o padrão do PostgreSQL, `NO ACTION`. A chave primária composta de `usuario_perfil` admite apenas um vínculo para cada par de usuário e perfil. [Esquema inicial](../../db/init/01-schema.sql) · [Usuários e perfis](../../db/init/04-usuarios-perfis.sql) · [Sessões](../../db/init/07-requisitos-essenciais.sql)

O cadastro de pedidos exige ao menos um item pela API. Para `PENDENTE` e `CANCELADO`, o banco admite `gerente_id` vazio. Para `ATENDIDO`, a alternativa ao ID é um `nome_gerente` preenchido. Os demais status exigem a FK. [Serviço de pedidos](../../backend/src/main/java/com/gabicake/api/service/PedidoService.java) · [Regras de pedido](../../db/init/07-requisitos-essenciais.sql)

Ao receber o perfil `GERENTE`, uma conta sem vínculo ganha um registro de gerente na mesma transação. Se a migração encontrar um homônimo, ela interrompe a operação para que a equipe confira a identidade. Os pedidos antigos conservam o responsável. O perfil ativo determina a permissão da conta.

A tabela `configuracao_loja` guarda uma configuração global, com chave fixa `1`. Ela pode permanecer vazia até o cadastro da loja e fica sem vínculos físicos com as demais tabelas. [Configuração da loja](../../db/init/07-requisitos-essenciais.sql)
