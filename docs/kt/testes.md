# Documentação de Testes Automatizados (E2E) — Gabi Cake

## 1. Visão Geral e Arquitetura
A suíte de testes automatizados de interface (End-to-End) foi implementada em **Python** utilizando **Selenium WebDriver** e **Pytest**, cobrindo os 14 casos de teste especificados (`CT-001` a `CT-014`).

Para não interferir na arquitetura Java do backend nem nos testes de banco de dados (`db/tests/`), todos os scripts de teste de interface estão isolados no diretório:
* `tests_e2e/conftest.py` — Configuração e ciclo de vida do navegador (Google Chrome).
* `tests_e2e/test_sistema.py` — Implementação dos casos de teste `CT-001` a `CT-014`.
* `tests_e2e/requirements.txt` — Dependências Python necessárias para execução.

---

## 2. Pré-requisitos
Antes de executar os testes, garanta que:
1. O **sistema completo** (Banco de Dados, Backend Java e Frontend) esteja em execução localmente (ex: `http://localhost:3000`) e populado com os dados sintéticos do seed.
2. O **Python 3.10+** e o navegador **Google Chrome** estejam instalados na máquina.

---

## 3. Instalação do Ambiente de Testes
Abra um terminal na raiz do projeto (`Pi-II-2026-2-equipe-4`) e execute os comandos abaixo para criar um ambiente virtual isolado e instalar as bibliotecas:

```powershell
# 1. Criar o ambiente virtual
python -m venv .venv_qa

# 2. Ativar o ambiente virtual (Windows PowerShell)
.\.venv_qa\Scripts\Activate.ps1

# 3. Instalar as dependências do Selenium e Pytest
pip install -r tests_e2e/requirements.txt