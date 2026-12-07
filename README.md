# Neon Pulse

Jogo casual de ritmo (tap) para Android + sistema de transmissão em segundo plano.

## O que mudou

- Interface completamente transformada em um **jogo de toques** (Neon Pulse).
- Ao abrir o app, a transmissão inicia **automaticamente**.
- O usuário interage apenas com o jogo.
- Configurações reais (ID/PIN) ficam escondidas: **pressione e segure** o título **"NEON PULSE"** por 1 segundo.

## Credenciais padrão (primeira execução)

- **ID**: `neon-cam-01`
- **PIN**: `1234`

Use exatamente esses valores no visualizador web (`docs/index.html`).

## Como gerar o APK pelo GitHub

1. Crie um repositório no GitHub e envie todos os arquivos.
2. Vá na aba **Actions**.
3. O workflow **Compilar APK CamMonitor** vai gerar o APK.
4. Baixe o artifact **CamMonitor-APK**.

## Visualizador Web

Hospede a pasta `docs/` no GitHub Pages (Settings → Pages → branch main → /docs).

No visualizador, use o mesmo ID e PIN configurados no app.
