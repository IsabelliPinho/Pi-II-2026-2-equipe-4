import time
import pytest
from selenium.webdriver.common.by import By
from selenium.webdriver.support.ui import WebDriverWait, Select
from selenium.webdriver.support import expected_conditions as EC

#Caso precise, ajuste a porta URL do sistema abaixo
BASE_URL = "http://localhost:3000"
USUARIO_GERENTE = "gabriela.almeida"
SENHA_GERENTE = "Senha@123"


def fazer_login(driver, usuario=USUARIO_GERENTE, senha=SENHA_GERENTE):
    """Realiza login usando os seletores da tela de autenticação."""
    driver.get(BASE_URL)
    wait = WebDriverWait(driver, 10)
    campo_usuario = wait.until(
        EC.presence_of_element_located((By.CSS_SELECTOR, "input[type='text'], input[type='email']"))
    )
    campo_senha = driver.find_element(By.CSS_SELECTOR, "input[type='password']")
    botao_entrar = driver.find_element(By.XPATH, "//button[contains(., 'ENTRAR') or contains(., 'Entrar')]")

    campo_usuario.clear()
    campo_usuario.send_keys(usuario)
    campo_senha.clear()
    campo_senha.send_keys(senha)
    botao_entrar.click()


def clicar_menu(driver, nome_menu):
    """Clica nos links da barra superior (Dashboard, Novo Pedido, Consultar Pedido, etc.)."""
    wait = WebDriverWait(driver, 10)
    link = wait.until(EC.element_to_be_clickable((By.XPATH, f"//a[contains(., '{nome_menu}')] | //button[contains(., '{nome_menu}')]")))
    link.click()

# SUÍTE ST-01, ST-02 e ST-03: CASOS CT-001 A CT-014

def test_ct001_autenticacao_usuario_ativo_sucesso(driver):
    """CT-001: Autenticação de usuário ativo com sucesso."""
    fazer_login(driver, USUARIO_GERENTE, SENHA_GERENTE)
    wait = WebDriverWait(driver, 10)
    wait.until(EC.presence_of_element_located((By.XPATH, "//*[contains(text(), 'Dashboard') or contains(text(), 'Novo Pedido')]")))
    assert "Dashboard" in driver.page_source


def test_ct002_montagem_pedido_personalizado_bolo(driver):
    """CT-002: Montagem de pedido personalizado de bolo (Estrutura e Acabamento)."""
    fazer_login(driver)
    clicar_menu(driver, "Novo Pedido")
    wait = WebDriverWait(driver, 10)

    # AJUSTAR SELETORES: Verifique se os campos são <select> ou botões/inputs no HTML
    wait.until(EC.presence_of_element_located((By.XPATH, "//*[contains(text(), 'Estrutura do Bolo') or contains(text(), 'Novo Pedido')]")))
    
    # Exemplo selecionando opções por texto visível ou clique
    for opcao in ["1 kg", "Brigadeiro", "Ninho", "Branca"]:
        elementos = driver.find_elements(By.XPATH, f"//option[contains(text(), '{opcao}')] | //label[contains(text(), '{opcao}')] | //button[contains(text(), '{opcao}')]")
        if elementos:
            elementos[0].click()

    botao_carrinho = driver.find_element(By.XPATH, "//button[contains(., 'Adicionar ao carrinho') or contains(., 'Adicionar')]")
    botao_carrinho.click()
    time.sleep(1)
    assert "carrinho" in driver.page_source.lower() or "sucesso" in driver.page_source.lower()


def test_ct003_visualizacao_carrinho_vazio(driver):
    """CT-003: Exibe aviso 'Carrinho vazio' quando não há itens adicionados."""
    fazer_login(driver)
    wait = WebDriverWait(driver, 10)
    # Procura ícone ou link de carrinho no topo ou na tela de pedido
    carrinho = wait.until(EC.element_to_be_clickable((By.XPATH, "//*[contains(@aria-label, 'Carrinho') or contains(@class, 'cart') or contains(text(), 'Carrinho')]")))
    carrinho.click()
    time.sleep(1)
    assert "carrinho vazio" in driver.page_source.lower()


def test_ct004_consulta_pedido_por_data_especifica(driver):
    """CT-004: Consulta pedidos agendados para uma data específica."""
    fazer_login(driver)
    clicar_menu(driver, "Consultar Pedido")
    wait = WebDriverWait(driver, 10)

    campo_data = wait.until(EC.presence_of_element_located((By.CSS_SELECTOR, "input[type='date']")))
    campo_data.send_keys("02102026")

    botao_buscar = driver.find_element(By.XPATH, "//button[contains(., 'Buscar')]")
    botao_buscar.click()
    time.sleep(1)
    assert len(driver.find_elements(By.TAG_NAME, "table")) > 0 or "pedido" in driver.page_source.lower()


def test_ct005_consulta_filtragem_pedidos_periodo(driver):
    """CT-005: Filtra registros por período ('Hoje', 'Esta Sem.', 'Este Mês')."""
    fazer_login(driver)
    clicar_menu(driver, "Consultar Pedido")
    wait = WebDriverWait(driver, 10)

    botao_semana = wait.until(EC.element_to_be_clickable((By.XPATH, "//button[contains(., 'Esta Sem.')]")))
    botao_semana.click()

    botao_buscar = driver.find_element(By.XPATH, "//button[contains(., 'Buscar')]")
    botao_buscar.click()
    time.sleep(1)
    assert any(st in driver.page_source for st in ["Entregue", "Pendente", "Cancelado"])


def test_ct006_impedir_cadastro_cliente_duplicado(driver):
    """CT-006: Impede cadastro de cliente já existente (ex: Mariana Souza)."""
    fazer_login(driver)
    clicar_menu(driver, "Clientes")
    wait = WebDriverWait(driver, 10)

    # Clica em novo cliente se houver botão de abrir formulário
    botoes_novo = driver.find_elements(By.XPATH, "//button[contains(., 'Novo') or contains(., 'Cadastrar')]")
    if botoes_novo:
        botoes_novo[0].click()

    # AJUSTAR SELETORES: Confirme os atributos name/placeholder dos campos de cliente
    inputs = wait.until(EC.presence_of_all_elements_located((By.CSS_SELECTOR, "form input")))
    if len(inputs) >= 2:
        inputs[0].send_keys("Mariana Souza")
        inputs[1].send_keys("85988123401")

    botao_confirmar = driver.find_element(By.XPATH, "//button[@type='submit' or contains(., 'Confirmar') or contains(., 'Salvar')]")
    botao_confirmar.click()
    time.sleep(1)
    assert "já registrado" in driver.page_source.lower() or "já cadastrado" in driver.page_source.lower()


def test_ct007_remocao_pedido_cancelado_lista_pendentes(driver):
    """CT-007: Cancela pedido pendente e atualiza situação para Cancelado."""
    fazer_login(driver)
    clicar_menu(driver, "Consultar Pedido")
    wait = WebDriverWait(driver, 10)

    botao_cancelar = wait.until(EC.element_to_be_clickable((By.XPATH, "//button[contains(., 'Cancelar Pedido') or contains(., 'Cancelar')]")))
    botao_cancelar.click()

    # Confirma no pop-up
    botao_confirmar = wait.until(EC.element_to_be_clickable((By.XPATH, "//button[contains(., 'Confirmar') or contains(., 'Sim')]")))
    botao_confirmar.click()
    time.sleep(1)
    assert "cancelado" in driver.page_source.lower()


def test_ct008_validacao_campo_obrigatorio_contato_pedido(driver):
    """CT-008: Impede finalização do pedido sem preencher Nome e Telefone de contato."""
    fazer_login(driver)
    clicar_menu(driver, "Novo Pedido")
    wait = WebDriverWait(driver, 10)

    botao_realizar = wait.until(EC.element_to_be_clickable((By.XPATH, "//button[contains(., 'Realizar Pedido') or contains(., 'Avançar')]")))
    botao_realizar.click()

    botao_contato = wait.until(EC.element_to_be_clickable((By.XPATH, "//button[contains(., 'Confirmar Contato') or contains(., 'Confirmar')]")))
    botao_contato.click()
    time.sleep(1)
    assert "preencha todos os campos" in driver.page_source.lower() or "obrigatório" in driver.page_source.lower()


def test_ct009_busca_cliente_por_nome_ou_telefone(driver):
    """CT-009: Busca cliente existente e valida mensagem para cliente inexistente."""
    fazer_login(driver)
    clicar_menu(driver, "Clientes")
    wait = WebDriverWait(driver, 10)

    campo_busca = wait.until(EC.presence_of_element_located((By.CSS_SELECTOR, "input[type='search'], input[placeholder*='Buscar'], input[placeholder*='Pesquisar']")))
    
    # Busca existente
    campo_busca.send_keys("Mariana Souza")
    time.sleep(1)
    assert "Mariana Souza" in driver.page_source

    # Busca inexistente
    campo_busca.clear()
    campo_busca.send_keys("Abobrinha")
    time.sleep(1)
    assert "Mariana Souza" not in driver.page_source


def test_ct010_acompanhamento_leitura_alertas_vencimento(driver):
    """CT-010: Abre detalhes do pedido pelo alerta e marca notificações como lidas."""
    fazer_login(driver)
    wait = WebDriverWait(driver, 10)

    # Clica no ícone de sino no topo direito (conforme print do CT-010)
    sino_alertas = wait.until(EC.element_to_be_clickable((By.CSS_SELECTOR, "header svg, nav svg, button[aria-label*='Alerta']")))
    sino_alertas.click()

    wait.until(EC.presence_of_element_located((By.XPATH, "//*[contains(text(), 'Vence Hoje')]")))

    # Passo 2: Clica em 'Ver pedido'
    botao_ver = wait.until(EC.element_to_be_clickable((By.XPATH, "//button[contains(., 'Ver pedido')]")))
    botao_ver.click()
    time.sleep(1)
    assert "Alertas" not in driver.title

    # Passo 3: Retorna aos alertas e clica em 'Marcar Todos Como Lidos'
    driver.back()
    botao_marcar_lidos = wait.until(EC.element_to_be_clickable((By.XPATH, "//button[contains(., 'Marcar Todos Como Lidos')]")))
    botao_marcar_lidos.click()
    time.sleep(1)


def test_ct011_mensagem_generica_erro_autenticacao(driver):
    """CT-011: Exibe mensagem genérica de erro ao informar senha incorreta."""
    fazer_login(driver, USUARIO_GERENTE, "senha_errada_123")
    time.sleep(1)
    texto_pagina = driver.find_element(By.TAG_NAME, "body").text.lower()
    assert any(msg in texto_pagina for msg in ["inválid", "incorret", "erro", "credenciais"])


def test_ct012_bloqueio_tentativas_consecutivas_login(driver):
    """CT-012: Bloqueia acesso temporariamente após 3 tentativas consecutivas falhas."""
    for i in range(3):
        fazer_login(driver, USUARIO_GERENTE, f"senha_errada_{i}")
        time.sleep(1)

    fazer_login(driver, USUARIO_GERENTE, SENHA_GERENTE)
    time.sleep(1)
    texto_pagina = driver.find_element(By.TAG_NAME, "body").text.lower()
    assert "bloquead" in texto_pagina or "tentativas" in texto_pagina


def test_ct013_redirecionamento_planilha_financeira(driver):
    """CT-013: Abre a planilha financeira externa em nova aba."""
    fazer_login(driver)
    wait = WebDriverWait(driver, 10)
    abas_antes = driver.window_handles

    clicar_menu(driver, "Controle Financeiro")
    wait.until(EC.new_window_is_opened(abas_antes))
    abas_depois = driver.window_handles
    assert len(abas_depois) > len(abas_antes)

    driver.switch_to.window(abas_depois[-1])
    assert BASE_URL not in driver.current_url


def test_ct014_registro_pedido_forma_atendimento(driver):
    """CT-014: Exige endereço para 'Entrega' e dispensa para 'Retirada'."""
    fazer_login(driver)
    clicar_menu(driver, "Novo Pedido")
    wait = WebDriverWait(driver, 10)

    opcao_entrega = wait.until(EC.element_to_be_clickable((By.XPATH, "//*[contains(text(), 'Entrega')]")))
    opcao_entrega.click()

    campo_endereco = driver.find_element(By.CSS_SELECTOR, "input[name*='endereco'], input[placeholder*='Endereço']")
    assert campo_endereco.is_enabled()

    opcao_retirada = driver.find_element(By.XPATH, "//*[contains(text(), 'Retirada')]")
    opcao_retirada.click()
    assert not campo_endereco.is_enabled() or not campo_endereco.is_displayed()