# Changelog

Todas as mudanças relevantes do projeto `app-gerador-extrato` serão documentadas neste arquivo.

O formato segue [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/).

## [Unreleased]

## [1.2.0] - 2026-12-22

### Adicionado
- **Issue #14 (`chore(arch)`):**
  - Arquitetura e contratos base da v1.2 em `docs/ARCHITECTURE.md` (remoção lógica da logo mantendo Room v1, máscaras de PDF, fluxo OAuth `drive.appdata`, backup criptografado `AES-256-GCM` e agendamento `WorkManager`).
- **Issue #15 (`feat(backend)`):**
  - Backup diário automático (~00:00 via `WorkManager`) do banco de dados criptografado (`AES-256-GCM`, envelope `GEBK` v1) na pasta oculta `appDataFolder` do Google Drive.
  - Máscaras automáticas de CPF (`000.000.000-00`), CNPJ (`00.000.000/0000-00`) e telefone (`(00) 00000-0000` / `(00) 0000-0000`) na geração do PDF A4 (sem alterar `pixKey`).
- **Issue #16 (`feat(ui)`):**
  - Novo ícone do app (`mipmap-*` + Adaptive Icon `#014B50`).
  - Inputs de CPF/CNPJ (máx. 14) e telefone (máx. 11) aceitando apenas dígitos `0-9` com teclado numérico.
  - Interface de login Google, backup manual e restauração na tela de Perfil.
- **Issue #17 (`chore/17-integracao-v12`):**
  - Integração e QA da v1.2 aprovados com **93/93 testes unitários passando** e `app-release.apk` de **2,90 MB** validado com R8.

### Removido
- **Issues #15 e #16:**
  - Opção de logo da empresa removida da UI e do PDF (colunas anuláveis mantidas no Room v1 para preservar upgrades sem perda de dados).

### Alterado
- **Issue #18 (`docs/18-v12-docs`):**
  - Atualizados `README.md` (novidades v1.2.0, permissões, 93 testes, APK ~2,90 MB e guia OAuth 2.0 Android para Google Drive), `CHANGELOG.md` e `docs/ARCHITECTURE.md` (seção 6.4 alinhada para `GoogleAuthUtil.clearToken`).

## [1.1.0] - 2026-12-22

### Adicionado
- **Issue #8 (`feat(pdf,build)`):**
  - Fonte **Inter v4.1** embutida em `app/src/main/assets/fonts/` para renderização corporativa offline do PDF A4 (`PdfLayoutSpec`).
  - Build `release` com R8 e `shrinkResources` (`app/proguard-rules.pro` preservando `ServiceLoader`/`RoomAppContainerFactory`, Room e ZXing), gerando `app-release.apk` de ~2,42 MB assinado com chave debug para teste direto.
  - Publicação automática do artefato `app-gerador-extrato-release-apk` no GitHub Actions (`.github/workflows/build-apk.yml`).
- **Issue #9 (`perf(ui)`):**
  - Redimensionamento proporcional automático da logo ao salvar (máx. `300x180 px`, `LogoResizeSpec`) sem remoção prematura de snapshots históricos.
  - Otimizações de fluidez de scroll e navegação em Jetpack Compose.
- **Issue #10 (`chore/10-integracao-v11`):**
  - Correções dos apontamentos de QA da Issue #9 e bateria integrada validada com **70/70 testes unitários passando**.

### Alterado
- **Issue #8:**
  - Redesign corporativo do PDF A4 com nova paleta, correção da coluna `DESCRIÇÃO` e ocultação automática da coluna da logo quando não cadastrada.
- **Issue #11 (`docs/11-v11-docs`):**
  - Atualizados `README.md`, `CHANGELOG.md` e `docs/ARCHITECTURE.md` para refletir as entregas da v1.1.

## [1.0.0] - 2026-12-21

### Adicionado
- **Issue #5 (`docs/5-readme-changelog`):**
  - `README.md` completo na raiz com visão geral, funcionalidades, stack exata, build/testes, caminho do APK, estrutura de pacotes e checklist de smoke test manual.
  - `CHANGELOG.md` no padrão Keep a Changelog cobrindo as entregas das Issues #1 a #5.
- **Issue #4 (`chore/4-integracao-qa`):**
  - Testes de integração cobrindo `ServiceLoader`, esquema do Room, geração de QR Code PIX e fluxo ponta a ponta.
  - Correções de revisão de QA no back-end (Issue #2/#4) e na UI (confirmação, validações PIX e virada de data — Issue #3).
  - Bateria integrada validada com **60/60 testes unitários passando**.
- **Issue #3 (`feat/3-telas-compose-whatsapp`):**
  - Telas Jetpack Compose + Material 3 (Dashboard, Perfil da empresa, Clientes, Atividades, Registro de serviço, Confirmação e Detalhe).
  - Compartilhamento nativo gratuito de PDF via WhatsApp (`AndroidWhatsAppPdfSharer` com `Intent.ACTION_SEND` + `FileProvider`).
  - Testes unitários de front-end (ViewModels e formatação).
- **Issue #2 (`feat/2-persistencia-pix-pdf`):**
  - Persistência local Room (SQLite 100% offline) com snapshots imutáveis para histórico de serviços.
  - Gerador de payload PIX BR Code / EMV com CRC16-CCITT e renderização ZXing (`core:3.5.3`).
  - Gerador de PDF A4 nativo (`android.graphics.pdf.PdfDocument`) sem data de vencimento.
  - Registro `ServiceLoader` (`RoomAppContainerFactory`) e testes unitários de back-end.
- **Issue #1 (`chore/1-arquitetura-contratos`):**
  - Estrutura inicial do projeto Android (`minSdk 26`, `targetSdk 35`, sem permissão `INTERNET`, `allowBackup="false"`).
  - Contratos congelados de `domain/`, `di/`, `navigation/`, `pix/`, `pdf/` e `share/`.
  - Especificação arquitetural em `docs/ARCHITECTURE.md`.

### Alterado
- **Issue #5 (`docs/5-readme-changelog`):**
  - Atualizada a seção 4 de `docs/ARCHITECTURE.md` para refletir o comportamento real de visualização de PDF (`AndroidPdfViewer` abrindo o arquivo em leitor externo via `Intent.ACTION_VIEW` + `FileProvider`, em vez de `PdfRenderer` embutido).
