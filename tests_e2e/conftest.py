import pytest
from selenium import webdriver

@pytest.fixture
def driver():
    navegador = webdriver.Chrome()
    navegador.implicitly_wait(5)
    navegador.maximize_window()
    yield navegador
    navegador.quit()