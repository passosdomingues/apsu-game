# Revisão visual — inimigos, Kullullû e fases

Capturas feitas a 1366×768 e 60 quadros/s. Os `frame_*.jpg` preservam cada quadro da sequência; `contact.png` mostra amostras espaçadas para inspeção rápida.

- Fase 1: `fase1-aguas-claras-frame-a-frame/` (120 quadros).
- Fase 2 após abrir o baú: `fase2-pos-bau-frame-a-frame/` (347 quadros, interação real e poder de bolhas).
- Fase 3: `fase3-correntes-frame-a-frame/` (120 quadros).
- Fase 4: `fase4-abismo-vulcanico-frame-a-frame/` (180 quadros; Arraião no trecho inicial).
- Fase 5: `fase5-kullullu-frame-a-frame/` — 120 quadros por etapa: Obsidiana Fria, Fusão Vulcânica e Fúria de Apsu.
- Telas finais: `12_game_over.png` e `13_vitoria.png`.
- Capturas de interface e poses do herói: `01_*.png` a `11_*.png` e `hero_*.png`.

## Avaliação

- O Arraião já era instanciado na abertura da fase 4 e como reforço da fase 3. A deformação localizada nas extremidades das asas agora dá um ciclo de nado à malha existente; seu tamanho de exibição foi aumentado sem mudar hitbox ou dano.
- Kullullû mantém os três ataques e telegraphs existentes. O deslocamento horizontal e vertical cresce por etapa e pausa durante a janela de aviso, para preservar a leitura de esquiva. O teste de entidade confirma amplitude progressiva e retomada sem salto.
- Os frames revelam o principal limite visual restante: o modelo atual do boss tem silhueta vertical e ocupa parte do HUD em alguns enquadramentos. A próxima melhoria indicada é refazer apenas a malha/texture de Kullullû e do Arraião usando os renders existentes como referência, mantendo o OBJ/MTL e as animações procedurais do runtime.
- O pipeline procedural auditado não depende de LLM/API. A cena de recifes usa semente fixa 42; funções compartilhadas recebem `random.Random(seed)`. O gerador mestre chama scripts Blender sequencialmente. Meshy é a etapa externa e variável.
- Game Over e Vitória renderizam corretamente, mas são telas estáticas simples; entram no lote visual seguinte.
