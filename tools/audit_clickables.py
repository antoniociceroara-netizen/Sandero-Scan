#!/usr/bin/env python3
"""Auditoria de clicáveis do Sandero Atuadores.

Verifica no código-fonte que todo objeto visualmente clicável tem
listener, área de toque mínima e retorno. Não substitui teste no
celular; é guarda de regressão para botão morto ou cartão sem ação.
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "app/src/main/java/br/com/antonio/sanderoatuadores"
main = (SRC / "MainActivity.java").read_text(encoding="utf-8")
car3d = (SRC / "Car3DView.java").read_text(encoding="utf-8")

failures = []


def check(cond, label):
    print(("OK   " if cond else "FALHA") + " " + label)
    if not cond:
        failures.append(label)


def count(pattern, text=main):
    return len(re.findall(pattern, text))


print("== Inventário de call sites ==")
for label, pattern in [
    ("primaryButton", r"primaryButton\("),
    ("ghostButton", r"ghostButton\("),
    ("quickButton", r"quickButton\("),
    ("setOnClickListener", r"setOnClickListener"),
    ("setOnCheckedChangeListener", r"setOnCheckedChangeListener"),
    ("setClickable(true)", r"setClickable\(true\)"),
    ("AlertDialog.Builder", r"AlertDialog\.Builder"),
    ("setPositiveButton", r"setPositiveButton"),
    ("setNegativeButton", r"setNegativeButton"),
    ("setNeutralButton", r"setNeutralButton"),
    ("checkboxes (check)", r"check\(box,"),
    ("EditText", r"new EditText"),
]:
    print(f"  {label}: {count(pattern)}")

print("== Regras ==")
check("setOnClickListener(null)" not in main,
      "nenhum listener nulo")
check(not re.search(r"(primaryButton|ghostButton|quickButton)\([^;]*,\s*null\)", main),
      "nenhum botão criado sem listener")
check(count(r"button\.setOnClickListener\(listener\)") == 2,
      "baseButton e quickButton ligam o listener recebido")
check(count(r"setMinHeight\(dp\(52\)\)") >= 3,
      "botões e checkboxes com altura mínima de 52dp")
check("box.setMinHeight(dp(52))" in main,
      "checkbox do checklist com área de toque de 52dp")
check('primaryButton("Enviar"' in main and 'sendTerminalCommand()' in main,
      "terminal enviar clicável")
check('ghostButton("Copiar log"' in main and 'copyTerminalLog()' in main,
      "terminal copiar log clicável")
check('ghostButton("Limpar"' in main and 'clearTerminalLog()' in main,
      "terminal limpar clicável")
check('ghostButton("Diagnóstico de conexão"' in main
      and 'runConnectionDiagnostic()' in main,
      "terminal diagnóstico clicável")
check('ghostButton("Compartilhar log"' in main
      and 'shareConnectionLog(logText)' in main,
      "terminal compartilhar clicável")
check('ghostButton("Terminal", v -> showModule(4))' in main,
      "terminal aba clicável")
check('v -> showModule(4)' in main and '"Terminal / log"' in main,
      "terminal log botão clicável")
check(count(r"setOnCheckedChangeListener") >= 14,
      "checklists atualizam o botão ao marcar/desmarcar")

for module in range(5):
    check(f"showModule({module})" in main, f"aba módulo {module} ligada")
check("showSection(0)" in main and "showSection(1)" in main
      and "showSection(2)" not in main
      and 'ghostButton("Gráficos"' not in main,
      "sem aba Gráficos duplicada: gráfico em Dados ao vivo")
check("chooseChartSensor()" in main and "refreshChart()" in main
      and "syncChartSelectionToCard()" in main
      and "selectChartSensorFromKey(key)" in main,
      "gráfico integrado: seleção por botão/cartão e atualização")
check('"Limpar registro"' in main and "clearSensorSamples()" in main,
      "gráfico: limpar registro clicável")

for label in ["Conectar", "Escolher", "Desconectar", "Terminal / log", "Recentrar",
              "Ler UCH", "Restaurar backup", "Selecionar todos",
              "Limpar seleção", "Aplicar selecionados",
              "Restaurar pré-ajuste", "Teste do atuador", "Parar leitura",
              "Retomar leitura", "Ler falhas", "Adicionar distância",
              "Hodômetro inicial", "Importar texto", "Compartilhar",
              "CSV", "Editar", "Excluir", "Testar", "Alterar",
              "Terminal", "Enviar", "Copiar log", "Limpar",
              "Diagnóstico de conexão", "Compartilhar log"]:
    check(f'"{label}"' in main, f'botão "{label}" presente')

# Cartões/linhas: clique no objeto inteiro, não só no texto/botão.
for label, pattern in [
    ("seletor atuador motor clicável", r"compactActuatorButton\("),
    ("cartão UCH atuador clicável", r"item\.setOnClickListener\(v -> selectUchActuator\(actuator\)\)"),
    ("cartão sensor clicável", r"item\.setOnClickListener\(v -> selectSensor\("),
    ("linha config/parâmetro UCH clicável", r"item\.setOnClickListener\(listener\)"),
    ("rótulos config/parâmetro UCH clicáveis", r"labels\.setOnClickListener\(listener\)"),
    ("estado/falha somente leitura com retorno", r"somente leitura\"\)\)"),
    ("cartão histórico Km clicável", r"item\.setOnClickListener\(v -> editMileageRecord\(record\)\)"),
    ("cartão Painel com retorno", r"sem diagnóstico eletrônico\"\)\)"),
    ("seletor seleciona e confirma", r"selectTest\(test\);[\s\S]{0,220}confirmTest\(test\);"),
    ("cilindro lateral seleciona e confirma", r"confirmTest\(cylinderTest\(number\), number\)"),
    ("item padrão UCH selecionável", r"box\.setOnCheckedChangeListener\(\(button, checked\)"),
    ("item padrão não ajustável com retorno", r"não ajustável\"\)\)"),
]:
    check(count(pattern) >= 1, label)

check("setClickable(true)" in car3d and "onTouchEvent" in car3d
      and "performClick" in car3d,
      "modelo 3D recebe toque (girar/zoom)")
check("requestDisallowInterceptTouchEvent" in main,
      "modelo 3D não briga com a rolagem da tela")
check('toast("Aguardando operação")' in main,
      "toque durante operação ocupada tem retorno")
check('toast("Já conectado")' in main and '"Já desconectado"' in main,
      "conectar/desconectar repetido tem retorno")
check("Sem aplicativo para compartilhar" in main,
      "compartilhar sem aplicativo não quebra")

if failures:
    print(f"\nAUDITORIA FALHOU: {len(failures)} item(ns)")
    sys.exit(1)
print("\nAuditoria de clicáveis OK")
