# Medição dos requisitos não funcionais

Medição dos cinco RNFs do [Documento de Requisitos](../Documento%20de%20Requisitos.pdf), feita em 05/12/2026, sobre a versão que está na `main`. Cada RNF foi medido pela **métrica definida no próprio documento**. Quando a métrica não pôde ser medida por completo, a situação diz isso.

## Resumo

| RNF | Meta (Documento de Requisitos) | Situação | Resultado |
|---|---|---|---|
| RNF001 Desempenho | 95% das operações comuns em até 3 s | **Atendido** | 100% em até 3 s, nos dois ambientes |
| RNF002 Disponibilidade | 97% ao mês | **Não medido** | Há menos de um mês de operação hospedada e não havia monitoramento |
| RNF003 Segurança dos dados | 100% das áreas restritas exigem autenticação | **Atendido** | 12 de 12 rotas restritas responderam 401 sem token |
| RNF004 Usabilidade | 90% das tarefas principais em até 3 min | **Não medido** | Exige teste com uma pessoa usando o sistema |
| RNF005 Integridade dos dados | 100% dos testes preservam os dados e ao menos 3 backups por semana | **Parcial** | Testes de persistência passam no CI; backup existe, mas é manual |

## Como foi medido

A medição automática está em [`scripts/medir-rnf.sh`](../../scripts/medir-rnf.sh). Para repetir:

```bash
# Local (com o sistema no ar via Docker)
bash scripts/medir-rnf.sh http://localhost:8080

# Hospedado (informe o usuário e a senha reais, sem exibi-la na tela)
read -s -p "Senha: " SENHA; echo
LOGIN="gabriela.almeida" SENHA="$SENHA" bash scripts/medir-rnf.sh https://gabicake-api.onrender.com
unset SENHA
```

O script faz login, executa 40 requisições autenticadas em cada rota de consulta e registra o código HTTP e o tempo total de cada uma. Também chama 12 rotas restritas sem token. Nenhum token ou senha é impresso. As saídas completas estão em:

- [`rnf-medicao-local.txt`](rnf-medicao-local.txt) (05/12/2026, 10:42)
- [`rnf-medicao-hospedado.txt`](rnf-medicao-hospedado.txt) (05/12/2026, 12:06)

## RNF001 – Desempenho

**Meta:** pelo menos 95% das operações comuns (buscar cliente, consultar pedido, acessar a agenda) concluídas em até 3 segundos, com conexão estável.

Cada linha mostra 40 requisições com resposta 200. O p95 é o tempo abaixo do qual ficaram 95% das respostas.

| Operação | Local: em até 3 s | Local: p95 | Hospedado: em até 3 s | Hospedado: p95 |
|---|---|---|---|---|
| Buscar cliente | 40/40 | 0,096 s | 40/40 | 0,898 s |
| Consultar pedidos | 40/40 | 0,099 s | 40/40 | 0,986 s |
| Acessar agenda | 40/40 | 0,102 s | 40/40 | 0,514 s |
| Listar produtos | 40/40 | 0,092 s | 40/40 | 0,817 s |
| Lembretes de pedidos próximos | 40/40 | 0,035 s | 40/40 | 0,448 s |
| **Geral** | **200/200 (100%)** | | **200/200 (100%)** | |

**Situação: atendido**, nos dois ambientes. O pior p95 hospedado foi 0,99 s, bem abaixo dos 3 s.

Limites da medição:

- Foram 40 requisições por rota, em sequência, por um único usuário, com o volume de dados do seed (poucos registros). Não é um teste de carga com vários usuários simultâneos.
- A medição hospedada foi feita de uma conexão residencial, depois de a API ser acordada.
- **Partida a frio:** no plano gratuito do Render, a API "dorme" após cerca de 15 minutos sem uso. A primeira requisição depois disso leva cerca de 1 minuto. Esse caso fica **fora** desta medição e ultrapassa os 3 s. Ele é uma limitação conhecida do plano gratuito, descrita em [`docs/deploy.md`](../deploy.md).

## RNF002 – Disponibilidade

**Meta:** disponibilidade mínima de 97% ao mês, sem contar manutenção programada.

**Situação: não medido.** Dois motivos:

1. O ambiente hospedado está no ar desde 26/11/2026, ou seja, ainda não completou um mês.
2. Não havia monitoramento registrando quando a API ficou fora do ar, então não existe série histórica para calcular a porcentagem.

O que se sabe: o health check `/actuator/health` respondeu `UP` em todas as verificações feitas durante os testes, e o Render reinicia o serviço automaticamente se ele cair. Isso **não** substitui a medição mensal.

Para medir daqui para frente: usar um monitor externo gratuito que chame `https://gabicake-api.onrender.com/actuator/health` a cada 5 minutos e some o tempo fora do ar. Esse mesmo monitor também evita que o plano gratuito "durma", o que melhora a disponibilidade percebida.

## RNF003 – Segurança dos dados

**Meta:** 100% das áreas com dados restritos exigem autenticação; usuários não autenticados não conseguem ver clientes, pedidos ou dados financeiros.

O script chamou 12 rotas restritas **sem token**, nos dois ambientes. Todas responderam `401`:

| Método | Rota | Sem token |
|---|---|---|
| GET | `/clientes/busca` | 401 |
| GET | `/clientes/{id}` | 401 |
| POST | `/clientes/cadastro` | 401 |
| GET | `/listar/produtos` | 401 |
| GET | `/pedidos/consulta` | 401 |
| GET | `/pedidos/{id}` | 401 |
| POST | `/pedidos/cadastro` | 401 |
| GET | `/agenda` | 401 |
| GET | `/lembretes/pedidos-proximos` | 401 |
| POST | `/verificar/entrega` | 401 |
| GET | `/financeiro/acesso` | 401 |
| POST | `/usuarios/cadastro` | 401 |

**Situação: atendido** (12 de 12, nos dois ambientes). As únicas rotas públicas são o login, o `/actuator` e o preflight de CORS, definidas em `RegrasDeAcesso`.

Além da autenticação, o banco hospedado tem RLS ativado nas 10 tabelas públicas, e a senha de cada usuário é guardada como hash BCrypt. A separação entre os perfis (gerente e funcionário) é testada por `scripts/testar-autorizacao.sh` e descrita na matriz de autorização.

## RNF004 – Usabilidade

**Meta:** pelo menos 90% das tarefas principais (cadastrar pedido, localizar cliente, consultar agenda) feitas em até 3 minutos, após uma breve orientação.

**Situação: não medido.** Essa métrica só pode ser medida com uma pessoa usando o sistema e um cronômetro; não existe um comando que a substitua, e inventar um número seria incorreto.

Procedimento proposto, para quem for aplicar (QA ou grupo):

1. Escolher ao menos 3 pessoas que não participaram do desenvolvimento.
2. Dar uma orientação de cerca de 2 minutos sobre o sistema.
3. Pedir as três tarefas, uma de cada vez, e anotar o tempo de cada uma:
   - cadastrar um pedido;
   - localizar um cliente;
   - consultar a agenda de um dia.
4. A meta é atendida se pelo menos 90% das tarefas terminarem em até 3 minutos.

Use apenas dados sintéticos. Os tempos obtidos entram numa tabela nova neste arquivo.

## RNF005 – Integridade dos dados

**Meta:** em 100% dos testes de cadastro e alteração, os dados salvos permanecem como foram informados; e pelo menos 3 backups por semana.

**Situação: parcial.**

- **Testes de persistência: passam.** Os testes automatizados do backend rodam a cada Pull Request no CI. A execução do CI na `main` foi toda verde, incluindo `PersistenciaEssencialTest`, que testa a persistência das entidades essenciais (clientes, pedidos, itens de pedido, produtos, usuários, sessões e configuração da loja). Esse teste estava fora do pacote da aplicação e nunca tinha rodado no CI; foi corrigido junto com a criação do CI.
- **Backup: a ferramenta existe, a rotina não.** O `scripts/backup.sh` gera o backup do banco e gerou backups em 01, 08 e 09/11. Porém ele é **manual**: nenhuma tarefa agendada o executa. Portanto a meta de **3 backups por semana não é cumprida de forma automática**; só é cumprida se alguém rodar o script.
- **Banco hospedado:** o backup do `scripts/backup.sh` cobre o banco local em Docker. A política de backup do banco hospedado (Supabase, plano gratuito) não foi verificada nesta medição.

Para fechar este requisito: agendar o `scripts/backup.sh` (Agendador de Tarefas do Windows ou `cron`) ao menos 3 vezes por semana e verificar a política de backup do Supabase. Isso depende de decisão do grupo.

## Conclusão

- **Atendidos e comprovados:** RNF001 (desempenho) e RNF003 (segurança).
- **Parcial:** RNF005, com testes verdes e backup manual.
- **Não medidos, com motivo e plano:** RNF002 (falta de histórico e de monitor) e RNF004 (exige teste com usuários).
