# Assets arquivados — fora do runtime

Esta pasta guarda versões substituídas para histórico e comparação. Ela fica
fora de `src/main/resources` e de `tools/personagens/blends`, então o jogo e o
exportador oficial não conseguem carregar ou republicar estes arquivos por
engano.

Ao substituir outro personagem, mova a versão antiga para cá, atualize o
caminho ativo em `EnemyType`, deixe apenas o sprite de fallback atual em
`src/main/resources/sprites`, e confirme o OBJ, MTL e textura ativos no teste
`EnemyAssetVersionTest`.
