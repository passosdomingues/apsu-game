"""
Animação "Nadar_Impulso": o tritão se prepara, toma impulso e sai nadando para frente.

PRÉ-REQUISITO: rode antes o script animar_tritao_nado_parado.py (ele cria o
esqueleto 'Esqueleto_Adapa', liga a malha e prende o tridente). Este aqui só
adiciona uma nova ação nesse mesmo esqueleto.

COMO USAR (Blender 4.x):
  1. Aba "Scripting" > "Open" > escolha este arquivo > "Run Script" (▶).
  2. Espaço na timeline para ver. A ação anterior ("Nadar_Parado") continua
     guardada; para alternar, use o Action Editor (aba Animation).

Linha do tempo (24 fps, 72 quadros):
  1-14   preparação: recolhe a cauda, inclina para trás, braços à frente
  15-24  impulso: a cauda chicoteia para trás, o corpo tomba para frente,
         os braços puxam, e ele dispara
  25-72  nado: corpo inclinado, cauda ondulando, deslizando para frente
         (a partir do quadro 33 a batida de cauda é regular: qualquer janela de
         24 quadros, como 33-56, fecha um ciclo e pode ser usada em loop)
Marcadores na timeline indicam cada fase.
"""

import math

import numpy as np

try:
    import bpy
    from mathutils import Vector
except ImportError:
    bpy = None
    Vector = None

# ===================== CONFIG =====================
NOME_ARMATURE = "Esqueleto_Adapa"
NOME_CORPO = "adapa"
NOME_ACAO = "Nadar_Impulso"

FPS = 24
TOTAL = 72
FIM_PREPARACAO = 14
FIM_IMPULSO = 24
CICLO_NADO = 24            # quadros por batida de cauda durante o nado

MOVER_PARA_FRENTE = False  # Mantém o ciclo em posição fixa para não deslocar o personagem no jogo
FRENTE_LOCAL = (1.0, 0.0, 0.0)   # frente do tritão no espaço local da malha (a cauda varre para -X)
DISTANCIA = 1.0            # multiplicador da distância percorrida (1.0 = ~1,5 alturas do corpo)

FORCA = 1.0                # multiplica todas as amplitudes dos ossos

# Convenção (rotação em Z local dos ossos = plano X-Z do modelo):
#   quadril positivo  = corpo tomba para frente
#   cauda positiva    = cauda vai para trás
# Se no seu modelo o sentido ficar invertido, troque INVERTER para -1.
INVERTER = 1

# Ângulos em graus
CURL_CAUDA = [8, 14, 20, 27]        # recolhimento controlado na preparação
CHICOTE_CAUDA = [7, 14, 24, 34]     # impulso forte, sem estalo exagerado na ponta
OFFSET_NADO = [3, 5, 7, 9]          # cauda discretamente alinhada durante o nado
AMP_NADO = [5, 10, 16, 23]          # onda progressiva e regular no nado
DEFASAGEM_CAUDA = 0.9               # atraso da onda entre ossos (rad)
INCLINACAO_PREP = -8                # quadril na preparação
INCLINACAO_NADO = 45                # quadril durante o nado, sem tombar demais o tronco
BRACO_PREP = 35                     # braços à frente na preparação
BRACO_PUXADA = -55                  # braços puxados para trás no impulso
BRACO_NADO = -30                    # braços recolhidos durante o nado
AMP_BRACO_NADO = 12
# ==================================================


def suave(x):
    x = min(max(x, 0.0), 1.0)
    return x * x * (3 - 2 * x)


def lerp(a, b, t):
    return a + (b - a) * t


def pose_no_quadro(f):
    """Devolve dict com os ângulos (graus, sem sinal/força) e a posição para o quadro f."""
    p = {}
    n = len(CURL_CAUDA)

    if f <= FIM_PREPARACAO:
        s = suave((f - 1) / (FIM_PREPARACAO - 1))
        p["tail"] = [-CURL_CAUDA[i] * s for i in range(n)]
        p["hips"] = INCLINACAO_PREP * s
        p["spine"] = [-6 * s, -4 * s]
        p["head"] = 4 * s
        p["braco"] = BRACO_PREP * s
        p["pos"] = -0.04 * s                      # leve recuo antes de disparar
        return p

    if f <= FIM_IMPULSO:
        u = (f - FIM_PREPARACAO) / (FIM_IMPULSO - FIM_PREPARACAO)
        tail = []
        for i in range(n):
            ui = suave(u * 1.5 - 0.15 * i)         # a onda do chicote viaja da base para a ponta
            tail.append(lerp(-CURL_CAUDA[i], CHICOTE_CAUDA[i], ui))
        p["tail"] = tail
        p["hips"] = lerp(INCLINACAO_PREP, INCLINACAO_NADO, suave(u))
        p["spine"] = [lerp(-6, 3, suave(u)), lerp(-4, 2, suave(u))]
        p["head"] = lerp(4, -4, suave(u))
        p["braco"] = lerp(BRACO_PREP, BRACO_PUXADA, suave(u * 1.3))
        # acelera forte
        p["pos"] = -0.04 + 0.30 * (u ** 2)
        return p

    # nado
    w = f - FIM_IMPULSO
    fase = 2 * math.pi * w / CICLO_NADO
    # transição suave do chicote para a ondulação
    entrada = suave(w / 8.0)
    tail = []
    for i in range(n):
        onda = OFFSET_NADO[i] + AMP_NADO[i] * math.sin(fase - DEFASAGEM_CAUDA * (i + 1))
        tail.append(lerp(CHICOTE_CAUDA[i], onda, entrada))
    p["tail"] = tail
    p["hips"] = INCLINACAO_NADO + 3 * math.sin(fase) * entrada
    p["spine"] = [-2 * math.sin(fase - 0.5) * entrada, -2 * math.sin(fase - 0.9) * entrada]
    p["head"] = -3 * math.sin(fase - 1.5) * entrada
    p["braco"] = lerp(BRACO_PUXADA, BRACO_NADO + AMP_BRACO_NADO * math.sin(fase), entrada)
    # velocidade decai do pico até a de cruzeiro (em alturas de corpo por quadro)
    d = 0.26 + sum(0.02 + 0.03 * math.exp(-k / 10.0) for k in range(1, w + 1))
    p["pos"] = d  # contínuo com o fim do impulso (0.26)
    return p


def main():
    arm = bpy.data.objects.get(NOME_ARMATURE)
    corpo = bpy.data.objects.get(NOME_CORPO)
    if arm is None or corpo is None:
        raise RuntimeError("Esqueleto não encontrado. Rode antes o script 'animar_tritao_nado_parado.py'.")
    for nome in ("hips", "spine_1", "spine_2", "neck", "head", "tail_1", "tail_2", "tail_3", "tail_4",
                 "braco_a", "antebraco_a", "braco_b", "antebraco_b"):
        if nome not in arm.pose.bones:
            raise RuntimeError(f"Osso '{nome}' não existe no esqueleto.")

    # altura da malha em unidades locais (para escalar a distância percorrida)
    n = len(corpo.data.vertices)
    co = np.empty(n * 3, dtype=np.float32)
    corpo.data.vertices.foreach_get("co", co)
    altura = float(co.reshape(-1, 3)[:, 2].max() - co.reshape(-1, 3)[:, 2].min())

    scn = bpy.context.scene
    scn.render.fps = FPS
    scn.frame_start = 1
    scn.frame_end = TOTAL

    bpy.context.view_layer.objects.active = arm
    for o in bpy.context.view_layer.objects:
        o.select_set(False)
    arm.select_set(True)
    bpy.ops.object.mode_set(mode="POSE")

    pb = arm.pose.bones
    # zera a pose para não herdar valores da ação anterior
    for b in pb:
        b.rotation_mode = "XYZ"
        b.rotation_euler = (0, 0, 0)
        b.location = (0, 0, 0)

    arm.animation_data_create()
    acao_anterior = bpy.data.actions.get(NOME_ACAO)
    if acao_anterior:
        bpy.data.actions.remove(acao_anterior)
    acao = bpy.data.actions.new(NOME_ACAO)
    acao.use_fake_user = True
    arm.animation_data.action = acao

    base_loc = arm.location.copy()
    m3 = arm.matrix_world.to_3x3()
    frente_mundo = m3 @ Vector(FRENTE_LOCAL).normalized() * altura * DISTANCIA

    def rad(g):
        return math.radians(g * FORCA * INVERTER)

    for f in range(1, TOTAL + 1):
        p = pose_no_quadro(f)

        for i in range(4):
            b = pb[f"tail_{i + 1}"]
            b.rotation_euler = (0, 0, rad(p["tail"][i]))
            b.keyframe_insert("rotation_euler", index=2, frame=f)

        h = pb["hips"]
        h.rotation_euler = (0, 0, rad(p["hips"]))
        h.keyframe_insert("rotation_euler", index=2, frame=f)

        for nome, ang in (("spine_1", p["spine"][0]), ("spine_2", p["spine"][1]),
                          ("neck", p["head"] * 0.5), ("head", p["head"])):
            b = pb[nome]
            b.rotation_euler = (0, 0, rad(ang))
            b.keyframe_insert("rotation_euler", index=2, frame=f)

        # braços: lado 'a' (Y negativo) e 'b' (Y positivo) giram em sentidos opostos
        for suf, lado in (("a", 1), ("b", -1)):
            ang = p["braco"] * FORCA
            ba = pb[f"braco_{suf}"]
            ba.rotation_euler = (0, 0, math.radians(lado * ang))
            ba.keyframe_insert("rotation_euler", index=2, frame=f)
            bf = pb[f"antebraco_{suf}"]
            bf.rotation_euler = (0, 0, math.radians(lado * ang * 0.4))
            bf.keyframe_insert("rotation_euler", index=2, frame=f)

        if MOVER_PARA_FRENTE:
            arm.location = base_loc + frente_mundo * p["pos"]
            arm.keyframe_insert("location", frame=f)

    # As poses já contêm easing calculado por quadro; interpolação Bezier
    # automática podia passar além delas e criar pequenos trancos.
    for fc in acao.fcurves:
        for keyframe in fc.keyframe_points:
            keyframe.interpolation = "LINEAR"

    # marcadores de fase
    scn.timeline_markers.clear()
    scn.timeline_markers.new("preparacao", frame=1)
    scn.timeline_markers.new("impulso", frame=FIM_PREPARACAO + 1)
    scn.timeline_markers.new("nado (loop 33-56)", frame=FIM_IMPULSO + 1)

    bpy.ops.object.mode_set(mode="OBJECT")
    scn.frame_set(1)
    print("Pronto! Ação:", NOME_ACAO)


if __name__ == "__main__":
    main()
