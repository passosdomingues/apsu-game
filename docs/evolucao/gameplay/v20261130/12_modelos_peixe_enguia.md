# Peixe sombrio e enguia abissal — 2026-11-30

- Meshy gerou novos OBJ com `meshy-t2` + `meshy-n1`, alvo de 12 mil faces.
- Peixe: task `01a22e28-8f91-7315-9bc5-ca7a956abf60`, 12.573 faces.
- Enguia: task `01a22e28-8b80-745b-8981-762df94f5efd`, 13.051 faces; eixo longo rotacionado para o eixo horizontal usado pelo runtime.
- As texturas novas vieram nos mapas de cor 2K do Meshy.
- As versões antigas de modelo, textura, sprite, frames, blend e render foram removidas do repositório neste lote; não ficam disponíveis para o runtime nem para exportações futuras.
- Os nomes ativos `peixe_sombrio_meshy` e `enguia_abissal_meshy` isolam o runtime dos nomes legados. `EnemyAssetVersionTest` verifica os caminhos OBJ/MTL/textura e a ausência dos caminhos antigos.
- `EnemyFacing` e o fallback 2D usam a direção do herói para orientar inimigos direcionais.
- O harness capturou 259 quadros dos sete inimigos, cobrindo repouso dos dois lados do herói, perseguição, ataque, dano e morte em `docs/validacao/parte1-heroi/inimigos/`.
