"""
Rig + animação "Nadar parado" para o tritão (objeto 'adapa') com tridente ('lanca').

COMO USAR (Blender 4.x):
  1. Abra o 01_adapa_heroi.blend.
  2. Aba "Scripting" > "Open" > escolha este arquivo > "Run Script" (▶).
  3. Aperte a barra de espaço na timeline para ver a animação em loop.

O que o script faz:
  - Mede a malha do tritão e cria um esqueleto que acompanha a curva da cauda
    (quadril, coluna, pescoço, cabeça, 4 ossos de cauda e 2 braços).
  - Liga a malha ao esqueleto com pesos automáticos.
  - Prende o tridente na mão mais próxima.
  - Cria a ação "Nadar_Parado" (48 quadros, 24 fps, loop perfeito):
    a cauda ondula em onda, o corpo balança de leve, os braços fazem remada suave.

Ajustes: mexa só nos valores da seção CONFIG abaixo e rode de novo
(o script apaga o esqueleto anterior 'Esqueleto_Adapa' antes de recriar).
"""

import math

import numpy as np

try:
    import bpy
    from mathutils import Vector
except ImportError:  # permite testar a análise fora do Blender
    bpy = None
    Vector = None

# ===================== CONFIG =====================
NOME_CORPO = "adapa"
NOME_LANCA = "lanca"
NOME_ARMATURE = "Esqueleto_Adapa"
NOME_ACAO = "Nadar_Parado"

QUADROS = 48            # duração do ciclo
FPS = 24
FORCA = 1.0             # multiplica todas as amplitudes (0.5 = mais suave, 1.5 = mais forte)

# Eixos do MODELO (espaço local da malha). No arquivo enviado:
#   cabeça em +Z, braços abertos em ±Y, cauda varrendo para -X.
# Plano da ondulação da cauda: normal = Y local (cauda balança no plano X-Z, "chicote" para frente/trás).
# Para ondular de lado, troque para (1, 0, 0).
NORMAL_ONDA = (0.0, 1.0, 0.0)

# Amplitudes em graus (antes de multiplicar por FORCA)
AMP_CAUDA = [2, 4, 6, 9]         # cauda em repouso, com onda lenta e discreta
DEFASAGEM_CAUDA = 0.9            # radianos de atraso entre ossos (a onda "viaja")
AMP_QUADRIL = 3
AMP_COLUNA = 2
AMP_CABECA = 3
AMP_BRACO_CIMA = 10
AMP_ANTEBRACO = 16
BOB_QUADRIL = 0.010              # sobe/desce do quadril, em unidades locais da malha

# Posições ao longo da altura (0 = ponta da cauda, 1 = topo da cabeça)
T_CAUDA = [0.45, 0.34, 0.23, 0.12, 0.02]     # início do quadril para baixo
T_COLUNA = [0.45, 0.55, 0.68, 0.80, 0.88, 0.99]  # quadril, coluna1, coluna2, pescoço, cabeça
T_OMBRO = 0.72
# ==================================================


def analisar(co):
    """Recebe vértices (N,3) em espaço local e devolve pontos-chave dos ossos."""
    zmin, zmax = co[:, 2].min(), co[:, 2].max()
    altura = zmax - zmin

    def centro_em(t):
        z = zmin + t * altura
        meia = altura * 0.05
        m = np.abs(co[:, 2] - z) < meia
        while m.sum() < 5 and meia < altura:
            meia *= 1.5
            m = np.abs(co[:, 2] - z) < meia
        return np.array([co[m, 0].mean(), co[m, 1].mean(), z])

    cauda = [centro_em(t) for t in T_CAUDA]
    coluna = [centro_em(t) for t in T_COLUNA]
    ombro = centro_em(T_OMBRO)

    # braços: pontas laterais (Y) na faixa do tronco/ombros, ignorando vértices isolados
    faixa = (co[:, 2] > zmin + 0.60 * altura) & (co[:, 2] < zmin + 0.92 * altura)
    c = co[faixa]
    y_lo, y_hi = np.percentile(c[:, 1], [1.5, 98.5])
    ponta_neg = c[c[:, 1] <= y_lo].mean(axis=0)
    ponta_pos = c[c[:, 1] >= y_hi].mean(axis=0)

    return {
        "cauda": cauda,        # 5 pontos, de cima (quadril) para a ponta
        "coluna": coluna,      # 6 pontos, de baixo (quadril) para cima (topo da cabeça)
        "ombro": ombro,
        "ponta_neg": ponta_neg,
        "ponta_pos": ponta_pos,
        "altura": altura,
    }


def v(a):
    return Vector((float(a[0]), float(a[1]), float(a[2])))


def construir_esqueleto(corpo, pontos):
    # remove esqueleto anterior
    antigo = bpy.data.objects.get(NOME_ARMATURE)
    if antigo:
        bpy.data.objects.remove(antigo, do_unlink=True)

    arm_data = bpy.data.armatures.new(NOME_ARMATURE)
    arm = bpy.data.objects.new(NOME_ARMATURE, arm_data)
    bpy.context.collection.objects.link(arm)
    arm.matrix_world = corpo.matrix_world.copy()  # mesmo espaço da malha
    arm.show_in_front = True

    bpy.context.view_layer.objects.active = arm
    for o in bpy.context.view_layer.objects:
        o.select_set(False)
    arm.select_set(True)
    bpy.ops.object.mode_set(mode="EDIT")
    eb = arm_data.edit_bones

    normal = Vector(NORMAL_ONDA).normalized()

    def osso(nome, cabeca, ponta, pai=None, conectar=False, roll_ref=normal):
        b = eb.new(nome)
        b.head = v(cabeca)
        b.tail = v(ponta)
        if (b.tail - b.head).length < 1e-4:
            b.tail = b.head + Vector((0, 0, 0.01))
        b.align_roll(roll_ref)
        if pai:
            b.parent = eb[pai]
            b.use_connect = conectar
        return b

    c = pontos["coluna"]
    osso("hips", c[0], c[1])
    osso("spine_1", c[1], c[2], "hips", True)
    osso("spine_2", c[2], c[3], "spine_1", True)
    osso("neck", c[3], c[4], "spine_2", True)
    osso("head", c[4], c[5], "neck", True)

    t = pontos["cauda"]
    osso("tail_1", t[0], t[1], "hips", False)
    osso("tail_2", t[1], t[2], "tail_1", True)
    osso("tail_3", t[2], t[3], "tail_2", True)
    osso("tail_4", t[3], t[4], "tail_3", True)

    # braços: roll alinhado com Z do mundo-local para balançar para cima/baixo
    ombro = pontos["ombro"]
    z_ref = Vector((0, 0, 1))
    for sufixo, ponta in (("a", pontos["ponta_neg"]), ("b", pontos["ponta_pos"])):
        cotovelo = (ombro + ponta) / 2.0
        osso(f"braco_{sufixo}", ombro, cotovelo, "spine_2", False, z_ref)
        osso(f"antebraco_{sufixo}", cotovelo, ponta, f"braco_{sufixo}", True, z_ref)

    bpy.ops.object.mode_set(mode="OBJECT")
    return arm


def ligar_malha(corpo, arm):
    for o in bpy.context.view_layer.objects:
        o.select_set(False)
    corpo.select_set(True)
    arm.select_set(True)
    bpy.context.view_layer.objects.active = arm
    try:
        bpy.ops.object.parent_set(type="ARMATURE_AUTO")
    except Exception as e:  # falha do "bone heat" em malhas problemáticas
        print("Pesos automáticos falharam, usando envelope:", e)
        bpy.ops.object.parent_set(type="ARMATURE_ENVELOPE")

    sem_peso = sum(1 for vt in corpo.data.vertices if len(vt.groups) == 0)
    total = len(corpo.data.vertices)
    print(f"Vértices sem peso: {sem_peso} de {total}")
    if sem_peso > 0.03 * total:
        print("AVISO: muitos vértices sem peso. Use Weight Paint > Weights > Normalize/Smooth "
              "ou rode de novo depois de 'Mesh > Clean Up > Merge by Distance' no tritão.")


def prender_lanca(arm, lanca, pontos):
    if lanca is None:
        return
    inv = arm.matrix_world.inverted()
    centro_mundo = lanca.matrix_world @ Vector(
        np.mean([list(vt.co) for vt in lanca.data.vertices], axis=0).tolist()
    )
    p = inv @ centro_mundo
    d_neg = (p - v(pontos["ponta_neg"])).length
    d_pos = (p - v(pontos["ponta_pos"])).length
    osso_mao = "antebraco_a" if d_neg <= d_pos else "antebraco_b"

    for o in bpy.context.view_layer.objects:
        o.select_set(False)
    lanca.select_set(True)
    arm.select_set(True)
    bpy.context.view_layer.objects.active = arm
    arm.data.bones.active = arm.data.bones[osso_mao]
    bpy.ops.object.parent_set(type="BONE", keep_transform=True)
    print("Tridente preso em", osso_mao)


def animar(arm):
    scn = bpy.context.scene
    scn.render.fps = FPS
    scn.frame_start = 1
    scn.frame_end = QUADROS

    bpy.context.view_layer.objects.active = arm
    bpy.ops.object.mode_set(mode="POSE")

    pb = arm.pose.bones
    for b in pb:
        b.rotation_mode = "XYZ"

    arm.animation_data_create()
    acao_anterior = bpy.data.actions.get(NOME_ACAO)
    if acao_anterior:
        bpy.data.actions.remove(acao_anterior)
    acao = bpy.data.actions.new(NOME_ACAO)
    acao.use_fake_user = True
    arm.animation_data.action = acao

    def rad(g):
        return math.radians(g * FORCA)

    # Amostrar cada frame evita que as curvas Bezier inventem acelerações
    # entre poses distantes durante um movimento que deveria ser periódico.
    passo = 1
    quadros = list(range(1, QUADROS + 2, passo))
    if quadros[-1] != QUADROS + 1:
        quadros.append(QUADROS + 1)

    for f in quadros:
        fase = 2 * math.pi * (f - 1) / QUADROS

        # cauda: onda viajando da base para a ponta
        for i, amp in enumerate(AMP_CAUDA):
            b = pb[f"tail_{i + 1}"]
            b.rotation_euler = (0, 0, rad(amp) * math.sin(fase - DEFASAGEM_CAUDA * (i + 1)))
            b.keyframe_insert("rotation_euler", index=2, frame=f)

        # quadril balança e sobe/desce (o dobro da frequência)
        h = pb["hips"]
        h.rotation_euler = (0, 0, rad(AMP_QUADRIL) * math.sin(fase))
        h.location = (0, BOB_QUADRIL * FORCA * math.sin(2 * fase), 0)
        h.keyframe_insert("rotation_euler", index=2, frame=f)
        h.keyframe_insert("location", index=1, frame=f)

        # coluna e cabeça compensam
        for nome, amp, atraso in (("spine_1", AMP_COLUNA, 0.5), ("spine_2", AMP_COLUNA, 0.9),
                                  ("neck", AMP_CABECA * 0.5, 1.2), ("head", AMP_CABECA, 1.5)):
            b = pb[nome]
            b.rotation_euler = (0, 0, -rad(amp) * math.sin(fase - atraso))
            b.keyframe_insert("rotation_euler", index=2, frame=f)

        # braços: remada suave (um lado defasado do outro)
        for suf, deslocamento in (("a", 0.0), ("b", math.pi)):
            ba = pb[f"braco_{suf}"]
            ba.rotation_euler = (rad(AMP_BRACO_CIMA) * math.sin(fase + deslocamento), 0, 0)
            ba.keyframe_insert("rotation_euler", index=0, frame=f)
            bf = pb[f"antebraco_{suf}"]
            bf.rotation_euler = (rad(AMP_ANTEBRACO) * math.sin(fase + deslocamento - 0.8), 0, 0)
            bf.keyframe_insert("rotation_euler", index=0, frame=f)

    # loop perfeito
    try:
        for fc in acao.fcurves:
            for keyframe in fc.keyframe_points:
                keyframe.interpolation = "LINEAR"
            fc.modifiers.new("CYCLES")
    except Exception as e:
        print("Não consegui adicionar modificador Cycles (a animação ainda funciona):", e)

    bpy.ops.object.mode_set(mode="OBJECT")
    scn.frame_set(1)


def main():
    corpo = bpy.data.objects.get(NOME_CORPO)
    if corpo is None or corpo.type != "MESH":
        raise RuntimeError(f"Objeto de malha '{NOME_CORPO}' não encontrado.")
    lanca = bpy.data.objects.get(NOME_LANCA)

    n = len(corpo.data.vertices)
    co = np.empty(n * 3, dtype=np.float32)
    corpo.data.vertices.foreach_get("co", co)
    co = co.reshape(-1, 3)

    pontos = analisar(co)
    arm = construir_esqueleto(corpo, pontos)
    ligar_malha(corpo, arm)
    prender_lanca(arm, lanca, pontos)
    animar(arm)
    print("Pronto! Ação:", NOME_ACAO)


if __name__ == "__main__":
    main()
