"""
Animação "Atacar_Tridente": o tritão golpeia com o tridente em loop e cada golpe
lança bolhas de água para frente.

PRÉ-REQUISITO: rode antes o script animar_tritao_nado_parado.py (ele cria o
esqueleto 'Esqueleto_Adapa' e prende o tridente na mão). Este aqui só adiciona
uma nova ação e as bolhas.

COMO USAR (Blender 4.x):
  1. Aba "Scripting" > "Open" > escolha este arquivo > "Run Script" (▶).
  2. Espaço na timeline para ver. As ações anteriores continuam guardadas;
     alterne entre elas no Action Editor (aba Animation).

Ciclo do golpe (36 quadros a 24 fps; a cena roda 3 golpes seguidos = 108 quadros):
  1-12   preparação: tronco gira para trás, tridente recuado
  13-18  golpe: tronco e braços avançam rápido, corpo tomba para frente
  18     bolhas saem da ponta do tridente
  19-23  segura o impacto
  24-36  recupera a postura (o quadro 37 é igual ao 1: ciclo fechado)

As bolhas ficam na coleção "Bolhas_Agua" (podem ser apagadas se você só quiser
o golpe). Elas usam o material M_Agua do arquivo.
"""

import math

import numpy as np

try:
    import bpy
    import bmesh
    from mathutils import Vector, Quaternion
except ImportError:
    bpy = None
    Vector = Quaternion = None

# ===================== CONFIG =====================
NOME_ARMATURE = "Esqueleto_Adapa"
NOME_LANCA = "lanca"
NOME_ACAO = "Atacar_Tridente"
NOME_COLECAO_BOLHAS = "Bolhas_Agua"

FPS = 24
CICLO = 36               # quadros por golpe
N_CICLOS = 3             # quantos golpes seguidos na timeline
QUADRO_PREP_FIM = 12
QUADRO_GOLPE = 18        # impacto / saída das bolhas
QUADRO_SEGURA_FIM = 23

FORCA = 1.0
INVERTER = 1             # troque para -1 se o corpo tombar para o lado errado (mesma convenção dos outros scripts)

# Bolhas
LANCAR_BOLHAS = True
BOLHAS_POR_GOLPE = 3
VOO_QUADROS = 26         # duração do voo de cada bolha
RAIO_BOLHA = 0.10        # em comprimentos de tridente
ALCANCE_BOLHA = 2.2      # distância percorrida, em comprimentos de tridente
ABERTURA_GRAUS = 12      # abertura lateral entre as bolhas do mesmo golpe
# ==================================================


def suave(x):
    x = min(max(x, 0.0), 1.0)
    return x * x * (3 - 2 * x)


def lerp(a, b, t):
    return a + (b - a) * t


def fase_golpe(fc):
    """Retorna (prep, golpe, recup) em 0..1 para o quadro do ciclo fc (1..36).

    'a' é quanto o golpe está "armado": 0 = postura neutra, -1 = recuado, +1 = golpe.
    """
    if fc <= QUADRO_PREP_FIM:
        return -suave((fc - 1) / (QUADRO_PREP_FIM - 1))
    if fc <= QUADRO_GOLPE:
        u = (fc - QUADRO_PREP_FIM) / (QUADRO_GOLPE - QUADRO_PREP_FIM)
        return lerp(-1.0, 1.0, suave(u))
    if fc <= QUADRO_SEGURA_FIM:
        return 1.0
    u = (fc - QUADRO_SEGURA_FIM) / (CICLO + 1 - QUADRO_SEGURA_FIM)
    return lerp(1.0, 0.0, suave(u))


def pose_ataque(fc, delta, lado):
    """Ângulos (graus) para o quadro do ciclo fc.

    delta : giro em Z (graus) que alinha o tridente com a frente quando totalmente estendido.
    lado  : +1 se o tridente está no braço 'a' (Y negativo), -1 se no 'b'.
    """
    a = fase_golpe(fc)
    s = 1.0 if delta >= 0 else -1.0
    fase = 2 * math.pi * (fc - 1) / CICLO

    # giro desejado do eixo do tridente (graus, em +Z do modelo)
    if a <= 0:   # entre neutro (a=0) e recuado (a=-1)
        # neutro: delta - 35*s ; recuado: delta - 70*s
        psi = lerp(delta - 35 * s, delta - 70 * s, -a)
    else:        # entre neutro e golpe (a=1 -> delta)
        psi = lerp(delta - 35 * s, delta, a)

    # giro do tronco (graus, em +Z): para trás na preparação, para frente no golpe
    torcao = lado * (-18 * (-a) if a < 0 else 22 * a)
    tw1, tw2 = 0.4 * torcao, 0.6 * torcao

    arm_total = psi - torcao
    pose = {
        "hips": (-8 * (-a) if a < 0 else 14 * a),
        "spine_tw": (tw1, tw2),
        "arma_braco": 0.6 * arm_total,
        "arma_ante": 0.4 * arm_total,
    }
    # braço livre acompanha, mais discreto (amount = quanto aponta para frente)
    livre_fwd = lerp(15, 40, a) if a >= 0 else lerp(15, 0, -a)
    pose["livre"] = -lado * livre_fwd

    # cauda contrabalança o corpo e ondula de leve
    pose["tail"] = [
        -0.8 * pose["hips"] * (i + 1) / 4.0 + 2.0 * math.sin(fase - 0.9 * (i + 1))
        for i in range(4)
    ]
    pose["head"] = -0.6 * pose["hips"]
    return pose


def medir_tridente(lanca):
    n = len(lanca.data.vertices)
    co = np.empty(n * 3, dtype=np.float32)
    lanca.data.vertices.foreach_get("co", co)
    co = co.reshape(-1, 3)
    topo = Vector(co[co[:, 2].argmax()].tolist())
    base = Vector(co[co[:, 2].argmin()].tolist())
    return topo, base


def estado_avaliado(obj):
    dg = bpy.context.evaluated_depsgraph_get()
    return obj.evaluated_get(dg).matrix_world.copy()


def criar_bolhas(scn, lanca, topo_local, base_local, arm):
    # coleção limpa
    col = bpy.data.collections.get(NOME_COLECAO_BOLHAS)
    if col:
        for o in list(col.objects):
            bpy.data.objects.remove(o, do_unlink=True)
    else:
        col = bpy.data.collections.new(NOME_COLECAO_BOLHAS)
        scn.collection.children.link(col)

    # posição e direção da ponta no instante do golpe
    scn.frame_set(QUADRO_GOLPE)
    bpy.context.view_layer.update()
    mw = estado_avaliado(lanca)
    ponta = mw @ topo_local
    base = mw @ base_local
    direcao = (ponta - base).normalized()
    comprimento = (ponta - base).length

    raio = RAIO_BOLHA * comprimento
    alcance = ALCANCE_BOLHA * comprimento

    mat = bpy.data.materials.get("M_Agua")
    if mat is None:
        mat = bpy.data.materials.new("M_Agua")
        mat.use_nodes = True
        bsdf = mat.node_tree.nodes.get("Principled BSDF")
        if bsdf:
            bsdf.inputs["Base Color"].default_value = (0.4, 0.7, 1.0, 1.0)
            bsdf.inputs["Alpha"].default_value = 0.4

    malha = bpy.data.meshes.new("Bolha_malha")
    bm = bmesh.new()
    bmesh.ops.create_uvsphere(bm, u_segments=24, v_segments=12, radius=1.0)
    bm.to_mesh(malha)
    bm.free()
    for p in malha.polygons:
        p.use_smooth = True
    malha.materials.append(mat)

    criadas = []
    for k in range(N_CICLOS):
        for j in range(BOLHAS_POR_GOLPE):
            t0 = k * CICLO + QUADRO_GOLPE + 2 * j
            centro = (BOLHAS_POR_GOLPE - 1) / 2.0
            ang = math.radians((j - centro) * ABERTURA_GRAUS)
            d = Quaternion((0, 0, 1), ang) @ direcao
            tam = raio * (1.0 - 0.25 * abs(j - centro))
            ob = bpy.data.objects.new(f"Bolha_{k + 1}_{j + 1}", malha)
            col.objects.link(ob)
            p0 = ponta + direcao * (0.25 * comprimento)
            p1 = p0 + d * alcance

            fim = t0 + VOO_QUADROS
            # invisível antes de nascer
            ob.location = p0
            ob.scale = (0, 0, 0)
            ob.keyframe_insert("scale", frame=1)
            ob.keyframe_insert("location", frame=1)
            ob.keyframe_insert("scale", frame=max(t0 - 1, 1))
            ob.keyframe_insert("location", frame=max(t0 - 1, 1))
            # nasce e cresce
            ob.location = p0
            ob.scale = (tam * 0.3,) * 3
            ob.keyframe_insert("scale", frame=t0)
            ob.keyframe_insert("location", frame=t0)
            ob.scale = (tam,) * 3
            ob.keyframe_insert("scale", frame=t0 + 4)
            # voa
            ob.location = p1
            ob.scale = (tam * 1.15,) * 3
            ob.keyframe_insert("location", frame=fim - 2)
            ob.keyframe_insert("scale", frame=fim - 2)
            # estoura
            ob.scale = (tam * 1.5,) * 3
            ob.location = p1 + d * (0.1 * alcance)
            ob.keyframe_insert("scale", frame=fim - 1)
            ob.keyframe_insert("location", frame=fim - 1)
            ob.scale = (0, 0, 0)
            ob.keyframe_insert("scale", frame=fim)
            ob.keyframe_insert("location", frame=fim)
            ob.keyframe_insert("scale", frame=scn.frame_end)

            # movimento linear nas posições
            try:
                for fc in ob.animation_data.action.fcurves:
                    if fc.data_path == "location":
                        for kp in fc.keyframe_points:
                            kp.interpolation = "LINEAR"
            except Exception:
                pass
            criadas.append(ob)
    return criadas


def main():
    arm = bpy.data.objects.get(NOME_ARMATURE)
    lanca = bpy.data.objects.get(NOME_LANCA)
    if arm is None or lanca is None:
        raise RuntimeError("Esqueleto ou tridente não encontrado. Rode antes 'animar_tritao_nado_parado.py'.")
    if lanca.parent != arm or lanca.parent_type != "BONE" or not lanca.parent_bone:
        raise RuntimeError("O tridente não está preso a um osso. Rode antes 'animar_tritao_nado_parado.py'.")

    nomes = ("hips", "spine_1", "spine_2", "neck", "head", "tail_1", "tail_2", "tail_3", "tail_4",
             "braco_a", "antebraco_a", "braco_b", "antebraco_b")
    for nome in nomes:
        if nome not in arm.pose.bones:
            raise RuntimeError(f"Osso '{nome}' não existe no esqueleto.")

    lado = 1 if lanca.parent_bone.endswith("_a") else -1
    suf_arma = "a" if lado == 1 else "b"
    suf_livre = "b" if lado == 1 else "a"

    scn = bpy.context.scene
    scn.render.fps = FPS
    scn.frame_start = 1
    scn.frame_end = CICLO * N_CICLOS

    bpy.context.view_layer.objects.active = arm
    for o in bpy.context.view_layer.objects:
        o.select_set(False)
    arm.select_set(True)
    bpy.ops.object.mode_set(mode="POSE")

    pb = arm.pose.bones
    for b in pb:
        b.rotation_mode = "XYZ"
        b.rotation_euler = (0, 0, 0)
        b.location = (0, 0, 0)
    arm.animation_data_create()
    action_previous = bpy.data.actions.get(NOME_ACAO)
    if action_previous:
        bpy.data.actions.remove(action_previous)
    acao = bpy.data.actions.new(NOME_ACAO)
    acao.use_fake_user = True
    arm.animation_data.action = acao
    bpy.context.view_layer.update()

    # direção do eixo do tridente (ponta) no espaço do esqueleto, na pose de repouso
    topo_local, base_local = medir_tridente(lanca)
    mw = estado_avaliado(lanca)
    d_mundo = (mw @ topo_local) - (mw @ base_local)
    d_arm = arm.matrix_world.inverted().to_3x3() @ d_mundo
    if math.hypot(d_arm.x, d_arm.y) < 0.2 * d_arm.length:
        delta = 0.0
        print("AVISO: tridente quase vertical; golpe sem alinhamento lateral.")
    else:
        delta = math.degrees(-math.atan2(d_arm.y, d_arm.x))
        delta = (delta + 180.0) % 360.0 - 180.0
    print(f"Giro para apontar o tridente para frente: {delta:.1f} graus (osso da mão: {lanca.parent_bone})")

    def rad(g):
        return math.radians(g * FORCA * INVERTER)

    def rad_puro(g):
        return math.radians(g)

    for f in range(1, CICLO * N_CICLOS + 2):
        fc = (f - 1) % CICLO + 1
        p = pose_ataque(fc, delta, lado)

        h = pb["hips"]
        h.rotation_euler = (0, 0, rad(p["hips"]))
        h.keyframe_insert("rotation_euler", index=2, frame=f)

        # torção do tronco em torno do eixo do próprio osso (Y local = vertical)
        for nome, ang in (("spine_1", p["spine_tw"][0]), ("spine_2", p["spine_tw"][1])):
            b = pb[nome]
            b.rotation_euler = (0, math.radians(ang * FORCA), 0)
            b.keyframe_insert("rotation_euler", index=1, frame=f)

        pb["neck"].rotation_euler = (0, 0, rad(p["head"] * 0.5))
        pb["neck"].keyframe_insert("rotation_euler", index=2, frame=f)
        pb["head"].rotation_euler = (0, 0, rad(p["head"]))
        pb["head"].keyframe_insert("rotation_euler", index=2, frame=f)

        for i in range(4):
            b = pb[f"tail_{i + 1}"]
            b.rotation_euler = (0, 0, rad(p["tail"][i]))
            b.keyframe_insert("rotation_euler", index=2, frame=f)

        # braço do tridente (ângulos puros em +Z, já alinhados à frente)
        bb = pb[f"braco_{suf_arma}"]
        bb.rotation_euler = (0, 0, rad_puro(p["arma_braco"]))
        bb.keyframe_insert("rotation_euler", index=2, frame=f)
        ba = pb[f"antebraco_{suf_arma}"]
        ba.rotation_euler = (0, 0, rad_puro(p["arma_ante"]))
        ba.keyframe_insert("rotation_euler", index=2, frame=f)

        # braço livre
        lb = pb[f"braco_{suf_livre}"]
        lb.rotation_euler = (0, 0, rad_puro(p["livre"]))
        lb.keyframe_insert("rotation_euler", index=2, frame=f)
        la = pb[f"antebraco_{suf_livre}"]
        la.rotation_euler = (0, 0, rad_puro(p["livre"] * 0.4))
        la.keyframe_insert("rotation_euler", index=2, frame=f)

    # A pose já é calculada quadro a quadro com easing explícito. Evita
    # overshoot das alças Bezier automáticas entre preparação e estocada.
    for fc in acao.fcurves:
        for keyframe in fc.keyframe_points:
            keyframe.interpolation = "LINEAR"

    bpy.ops.object.mode_set(mode="OBJECT")

    scn.timeline_markers.clear()
    for ciclo in range(N_CICLOS):
        base = ciclo * CICLO
        scn.timeline_markers.new("preparacao", frame=base + 1)
        scn.timeline_markers.new("golpe", frame=base + QUADRO_PREP_FIM + 1)

    if LANCAR_BOLHAS:
        criar_bolhas(scn, lanca, topo_local, base_local, arm)

    scn.frame_set(1)
    print("Pronto! Ação:", NOME_ACAO)


if __name__ == "__main__":
    main()
