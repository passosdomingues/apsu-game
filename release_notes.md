# As Águas de Apsu — v20261201-191700

> Jogo de ação e aventura subaquática 2.5D retro arcade — Mitologia Suméria, Java 21 LTS + JavaFX.

## Destaques desta versão

- **Estabilidade visual de portais e inimigos:** Portais de descida, naufrágio e baú permanecem sempre visíveis nos modos `FULL_3D`, `HYBRID` e `FULL_2D`, com pré-carregamento paralelo e sprites 2D de fallback idênticos às malhas 3D (sem troca aleatória de versão em peixe, enguia, caranguejo e medusa elétrica).
- **Novas músicas e áudio mais alto:** Trilha sonora revisada com ganho elevado nas Fases 1 a 5 (incluindo tema inédito da Fase 5 / Templo de Apsu) e novos temas para Vitória e Game Over.
- **Combate e animações refinados:** Inimigos exigem múltiplos golpes mesmo no modo Fácil, Kullullû tem batalha estendida, animações de morte para herói e inimigos, e diálogo com `X` (skip) e `P` (pausa) mapeados no teclado translúcido.
- **Instalador Windows em destaque:** Link direto para o `.exe` no topo da release, tabela multiplataforma (`.exe`, `.deb`, `.dmg`, `.jar`) e requisitos de hardware.

---

# 🚨 DOWNLOAD DIRETO WINDOWS (.EXE) — CLIQUE ABAIXO 🚨

<div align="center">

# 🪟 [⬇️ CLIQUE AQUI PARA BAIXAR O INSTALADOR WINDOWS (.EXE)](https://github.com/passosdomingues/apsu-game/releases/latest/download/apsu-game-windows-x64.exe)

### **Arquivo:** `apsu-game-windows-x64.exe` (aprox. 420 MB)
### **Compatibilidade:** Windows 10 e Windows 11 (64-bit)
### ⚡ **ZERO CONFIGURAÇÃO:** O Java 21 LTS e os módulos JavaFX vêm 100% embutidos. Basta baixar, dar dois cliques e jogar!

</div>

---

## 📥 Downloads Multiplataforma (Versão Oficial v20261201-191700)

| Plataforma | Pacote / Formato | Tamanho | Requer Java? | Link de Download Direto |
|---|---|---|---|---|
| 🪟 **Windows 10 / 11 (64-bit)** | **`.exe` (Instalador Nativo)** | ~420 MB | ❌ Não (JRE 21 embutido) | **[👉 Baixar .EXE Windows](https://github.com/passosdomingues/apsu-game/releases/latest/download/apsu-game-windows-x64.exe)** |
| 🐧 **Linux (Ubuntu / Debian / Mint)** | **`.deb` (Pacote Debian)** | ~423 MB | ❌ Não (JRE 21 embutido) | **[👉 Baixar .DEB Linux](https://github.com/passosdomingues/apsu-game/releases/latest/download/apsu-game-linux-x64.deb)** |
| 🍎 **macOS Apple Silicon (M1/M2/M3/M4)** | **`.dmg` (Disk Image)** | ~451 MB | ❌ Não (JRE 21 embutido) | **[👉 Baixar .DMG macOS ARM64](https://github.com/passosdomingues/apsu-game/releases/latest/download/apsu-game-macos-arm64.dmg)** |
| 🍎 **macOS Intel (x64)** | **`.dmg` (Disk Image)** | ~453 MB | ❌ Não (JRE 21 embutido) | **[👉 Baixar .DMG macOS Intel](https://github.com/passosdomingues/apsu-game/releases/latest/download/apsu-game-macos-x64.dmg)** |
| ☕ **Multiplataforma (JAR Leve)** | **`.jar` (Executável Java)** | ~17.5 MB | ✅ Sim (Java 21 LTS) | **[👉 Baixar .JAR Multiplataforma](https://github.com/passosdomingues/apsu-game/releases/latest/download/apsu-game-windows-x64.jar)** |

---

## 🖥️ Requisitos de Hardware e Sistema

| Componente | Requisitos Mínimos (2D Fallback) | Requisitos Recomendados (Híbrido 2.5D/3D a 60 FPS) | Requisitos Desejáveis (Hardware de Referência Testado — Lab B207) |
|---|---|---|---|
| **Sistema Operacional** | Windows 10 64-bit / Ubuntu 20.04+ / macOS 12+ | Windows 10/11 64-bit / Ubuntu 22.04+ / macOS 13+ | **Ubuntu 26.04.1 LTS (Kernel 7.0 / Wayland 64-bit) ou Windows 11 (64-bit)** |
| **Processador (CPU)** | Intel Core i3 / AMD Ryzen 3 (Dual-Core 2.0 GHz) | Intel Core i5 / AMD Ryzen 5 (Quad-Core 2.5 GHz+) | **Intel Core i5/i7 (10ª–12ª geração) ou AMD Ryzen 5/7 (4.0 GHz Turbo)** |
| **Memória RAM** | 4 GB RAM | 8 GB RAM Dual-Channel | **8 GB a 16 GB DDR4/DDR5 Dual-Channel** |
| **Placa de Vídeo (GPU)** | Gráficos integrados Intel HD Graphics 4000 ou superior | Intel Iris Xe / AMD Radeon Vega / NVIDIA GeForce GTX 1050 | **Intel UHD Graphics 630 / Iris Xe ou GPU dedicada NVIDIA/AMD com suporte OpenGL 3.3+** |
| **Armazenamento** | 600 MB de espaço livre em disco | 1.0 GB de espaço livre em disco | **1.5 GB de espaço livre em disco SSD NVMe / SATA III** |
| **Tela / Resolução** | 1280×720 (720p) | 1366×768 ou 1920×1080 (Full HD) a 60 FPS | **1366×768 ou 1920×1080 nativo a 60 FPS sem tearing** |
| **Teclado / Entrada** | Teclado padrão ABNT2 ou US-QWERTY | Teclado padrão com suporte a múltiplas teclas simultâneas | **Teclado USB padrão com resposta tátil e mapeamento translúcido ativo** |

---

## 🕹️ Controles do Jogo (Teclado Translúcido em Tempo Real)

| Tecla | Ação | Descrição |
|---|---|---|
| `W A S D` ou `↑ ← ↓ →` | **Navegação / Nado** | Move Adapa nas profundezas, vencendo empuxo e correntes |
| `Espaço` | **Disparar Bolhas** | Projétil purificador de curto/médio alcance contra corrupção |
| `Q` | **Ecolocalização (Sonar)** | Emite ondas sonares circulares que revelam baús e tabuletas ocultas |
| `E` | **Interação / Ação** | Conversa com Enki, abre baús de naufrágios e coleta tabuletas |
| `X` | **Pular (Skip)** | Pula imediatamente diálogos com Enki, cutscenes de câmera e tutorial da Fase 1 |
| `P` ou `ESC` | **Pausa / Menu** | Congela o jogo em tempo real e abre o menu de pausa |
| `M` | **Modo de Ataque** | Alterna entre **Disparo Único Frontal** e **Rajada Tripla em Leque** |
| `R` | **Reiniciar Fase** | Reinicia instantaneamente a fase atual |
| `Enter` | **Confirmar / Avançar** | Confirma opções de menu e avança linhas de diálogo |

---

## 🚀 Como Executar

### 🪟 Windows (.exe)
1. Baixe o instalador [`apsu-game-windows-x64.exe`](https://github.com/passosdomingues/apsu-game/releases/latest/download/apsu-game-windows-x64.exe).
2. Dê dois cliques no instalador e siga o assistente.
3. Inicie o jogo pelo atalho no Menu Iniciar ou na Área de Trabalho: **As Águas de Apsu**.
*(Se o Windows Defender SmartScreen exibir um aviso preventivo, clique em "Mais informações" → "Executar assim mesmo".)*

### 🐧 Linux (.deb)
```bash
sudo dpkg -i apsu-game-linux-x64.deb
apsu-game
```

### 🍎 macOS (.dmg)
1. Baixe o `.dmg` correspondente à sua arquitetura (Apple Silicon `macos-arm64.dmg` ou Intel `macos-x64.dmg`).
2. Dê dois cliques para montar a imagem e arraste o aplicativo para a pasta **Aplicativos**.
3. Inicie pelo Launchpad.

---

## 🗺️ Fases do Jogo

| # | Ambiente | Desafio Principal |
|---|---|---|
| **1** | **Águas Claras** (recife costeiro) | Tutorial guiado — primeira tabuleta sagrada oculta nos recifes |
| **2** | **Cavernas de Coral** (naufrágio) | Naufrágio ancestral e baú trancado que concede o poder das bolhas |
| **3** | **Correntes Abissais** | Fortes correntes marítimas, patrulha de enguias e tabuleta na fenda rochosa |
| **4** | **Abismo Vulcânico** | Rios de magma subaquático, gêiseres de vapor tóxico e combate ao Leviatã |
| **5** | **Templo de Apsu** | Duelo épico contra o Boss Kullullû em múltiplas fases de combate |

---

## 🔐 Verificação de Integridade (Checksums SHA-256)

Cada arquivo possui hash SHA-256 disponível para conferência:
```bash
sha256sum -c apsu-game-windows-x64.exe.sha256
sha256sum -c apsu-game-linux-x64.deb.sha256
```
