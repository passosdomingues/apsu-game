# Validação final — Meshy, Kullullû e Arraião

Build e testes passaram em 30/11/2026; `scripts/run-harness.sh` também terminou com código 0. As capturas estão a 1366×768. Foram gravados 1.127 quadros JPEG: fases 1–5, fase 2 após abrir o baú e as três etapas do boss. `contato-fases-4-5.jpg` resume 36 amostras para revisão rápida.

## Alterações

- Duas gerações Meshy image-to-3D (15 créditos cada; 30 no total): Kullullû (`01a22cd1-744f-7037-bb3b-40fd95085e5c`) e Arraião Abissal (`01a22cd1-ad3c-72dd-8a1b-399f2e06e34a`). Saldo após as gerações: 738 créditos. O ledger está em `.harness-state/meshy-ledger.log`.
- Os modelos foram integrados nas fontes Blender e exportados por `make refresh-model` para OBJ/MTL com texturas baked. O renderer continua usando o pipeline e fallback existentes.
- Kullullû ganhou orientação vertical e fica voltado para o herói; conserva telegraphs, projéteis, hitbox, dano e os três padrões de ataque. O Arraião recebeu a nova malha texturizada; o ciclo procedural de asas existente continua ativo.
- Na correção seguinte, apliquei meia-volta nos dois modelos para que encarem o Adapa. O Arraião também foi tombado 90° no plano da tela; o ciclo das asas continua oscilando sobre essa pose. A revisão desta correção está em `docs/validacao/lote3-orientacao/`.
- A fase 1, controles e mecânicas não foram alterados.

## Revisão visual e limites

- A inspeção dos frames não encontrou flicker, clipping de HUD ou perda de telegraphs. Em fase 5, o boss permanece legível nas três etapas e o tridente/cauda estão visíveis.
- Meshy entregou malhas estáticas: movimento do corpo e da cauda permanece procedural. O modelo novo de Kullullû tem perfil lateral forte; não há poses Meshy dedicadas de dano ou morte. O novo Arraião também não recebe rig esquelético.
- O log de desempenho do JavaFX registra a migração automática de elementos secundários para 2D quando o p95 excede 33 ms por 10 s; o modo 3D da fase 2 é restaurado na transição seguinte. O fallback foi preservado.
- Sequências completas (110 MB) ficam nesta pasta local para inspeção quadro a quadro; o commit inclui este relatório e o contato visual, não a sequência pesada.

## Arquivos

- Imagens-chave: `01_menu_principal.png` a `13_vitoria.png`, `hero_*.png`.
- Sequências: `fase1-aguas-claras-frame-a-frame/`, `fase2-pos-bau-frame-a-frame/`, `fase3-correntes-frame-a-frame/`, `fase4-abismo-vulcanico-frame-a-frame/` e `fase5-kullullu-frame-a-frame/`.
- Para executar: `bash scripts/run-harness.sh` (configuração descoberta em `.harness-state/mapa.md`).
