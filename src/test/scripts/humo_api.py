#!/usr/bin/env python3
"""J-18: pruebas de humo extremo a extremo contra el backend GameRest en ejecución.

Recorre los flujos principales con datos NUEVOS (todo lleva el prefijo QA-<corrida>)
y reporta PASS/FAIL por requisito. No borra ni modifica datos existentes: solo
crea jugadores, videojuegos, equipos, partidas, un torneo y reseñas propios, y
como mucho los modifica o desactiva a ellos. No cierra temporadas ni toca torneos
ajenos. Solo usa la librería estándar de Python 3.

Uso:
    python3 src/test/scripts/humo_api.py [--base http://localhost:8081] [--json salida.json]

Código de salida: 0 si todo pasa, 1 si alguna verificación falla.
"""

import argparse
import datetime as dt
import json
import sys
import time
import traceback
import urllib.error
import urllib.request

BASE = "http://localhost:8081"
CLAVE = "Qa1234!x"
RESULTADOS = []  # (rf, descripcion, ok, detalle)


# ---------------------------------------------------------------- utilidades

class Respuesta:
    def __init__(self, estado, cabeceras, cuerpo):
        self.estado = estado
        self.cabeceras = cabeceras
        self.texto = cuerpo
        try:
            self.json = json.loads(cuerpo) if cuerpo else None
        except ValueError:
            self.json = None

    def __repr__(self):
        return f"HTTP {self.estado} {self.texto[:160]}"


def http(metodo, ruta, cuerpo=None, token=None, cabeceras=None):
    datos = None if cuerpo is None else json.dumps(cuerpo).encode("utf-8")
    peticion = urllib.request.Request(BASE + ruta, data=datos, method=metodo)
    if datos is not None:
        peticion.add_header("Content-Type", "application/json")
    if token:
        peticion.add_header("Authorization", "Bearer " + token)
    for k, v in (cabeceras or {}).items():
        peticion.add_header(k, v)
    try:
        with urllib.request.urlopen(peticion, timeout=60) as r:
            return Respuesta(r.status, dict(r.headers), r.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        return Respuesta(e.code, dict(e.headers), e.read().decode("utf-8"))


def check(rf, descripcion, condicion, detalle=""):
    ok = bool(condicion)
    RESULTADOS.append((rf, descripcion, ok, "" if ok else str(detalle)))
    print(f"  [{'PASS' if ok else 'FAIL'}] {rf:<6} {descripcion}" + ("" if ok else f"  -> {detalle}"))
    return ok


def es_problema(r, estado):
    """Respuesta de error con forma ProblemDetail y el estado esperado."""
    return (r.estado == estado and isinstance(r.json, dict)
            and r.json.get("status") == estado and bool(r.json.get("detail")))


def seccion(nombre):
    print(f"\n== {nombre}")


def ejecutar(nombre, funcion, ctx):
    seccion(nombre)
    try:
        funcion(ctx)
    except Exception as e:  # una sección rota no detiene las demás
        traceback.print_exc()
        check("ERROR", f"{nombre}: excepción no controlada", False, repr(e))


def total_pagina(r):
    """Total de elementos de una Page de Spring Data (formato directo o VIA_DTO)."""
    j = r.json or {}
    if "totalElements" in j:
        return j["totalElements"]
    return (j.get("page") or {}).get("totalElements")


def jugador(ctx, i):
    return ctx["jugadores"][i]


def login(ctx, i):
    j = jugador(ctx, i)
    if not j.get("token"):
        r = http("POST", "/api/jugadores/login", {"correo": j["correo"], "password": CLAVE})
        j["token"] = (r.json or {}).get("token")
    return j["token"]


def partida(ctx, a, b, *, ganador="a", metricas_a=None, metricas_b=None, estado="FINALIZADA",
            equipo_a=None, torneo=None, modo="Duelo", videojuego=None, token=None):
    """Registra una partida A contra B en el videojuego de partidas."""
    res_a, res_b = ("VICTORIA", "DERROTA") if ganador == "a" else ("DERROTA", "VICTORIA")
    cuerpo = {
        "videojuegoId": videojuego or ctx["juego"],
        "fecha": dt.datetime.now().replace(microsecond=0).isoformat(),
        "duracionMinutos": 12,
        "modo": modo,
        "resultado": "VICTORIA",
        "estado": estado,
        "participantes": [
            {"jugadorId": a, "equipoId": equipo_a, "resultadoIndividual": res_a,
             "metricas": {"goles": 3} if metricas_a is None else metricas_a},
            {"jugadorId": b, "resultadoIndividual": res_b,
             "metricas": {"goles": 1} if metricas_b is None else metricas_b},
        ],
    }
    if torneo:
        cuerpo["torneoId"] = torneo
    r = http("POST", "/api/partidas", cuerpo, token or ctx["token"])
    if r.estado in (200, 201) and estado == "FINALIZADA" and (videojuego or ctx["juego"]) == ctx["juego"]:
        ctx.setdefault("finalizadas", []).append((a, b))  # para comprobar los reportes
    return r


# ------------------------------------------------------------------ secciones

def salud(ctx):
    r = http("GET", "/actuator/health")
    comp = (r.json or {}).get("components", {})
    check("J-01", "health UP", r.estado == 200 and r.json.get("status") == "UP", r)
    check("J-01", "MongoDB conectado", comp.get("mongo", {}).get("status") == "UP", comp.get("mongo"))
    check("J-01", "Redis conectado", comp.get("redis", {}).get("status") == "UP", comp.get("redis"))


def jugadores_y_sesion(ctx):
    run = ctx["run"]
    # RF-06: 17 jugadores nuevos (16 para el torneo + 1 sin inscribir)
    ctx["jugadores"] = []
    creados = 0
    for i in range(17):
        datos = {"alias": f"QA-{run}-J{i:02d}", "correo": f"qa.{run}.j{i:02d}@qa.gamerest.test",
                 "password": CLAVE, "pais": "Colombia", "plataformas": ["PC"],
                 "generosFavoritos": ["Deportes"]}
        r = http("POST", "/api/jugadores/registro", datos)
        if r.estado == 201:
            creados += 1
            ctx["jugadores"].append({**datos, "id": r.json["id"], "resp": r.json})
        else:
            print("     registro falló:", r)
    check("RF-06", "registrar 17 jugadores QA (201)", creados == 17, f"{creados}/17")
    j0 = jugador(ctx, 0)["resp"]
    check("RF-06", "la respuesta no expone la contraseña ni su hash",
          not any(k for k in j0 if "password" in k.lower()), list(j0))
    est = j0.get("estadisticas") or {}
    check("RF-06", "estadísticas iniciales en cero y fecha de registro asignada",
          est.get("partidasJugadas") == 0 and est.get("victorias") == 0 and j0.get("fechaRegistro"), j0)

    r = http("POST", "/api/jugadores/registro", {"alias": f"QA-{run}-otro",
             "correo": jugador(ctx, 0)["correo"], "password": CLAVE})
    check("RF-06", "correo repetido -> 409", es_problema(r, 409), r)
    r = http("POST", "/api/jugadores/registro", {"alias": jugador(ctx, 0)["alias"],
             "correo": f"qa.{run}.otro@qa.gamerest.test", "password": CLAVE})
    check("RF-06", "alias repetido -> 409", es_problema(r, 409), r)
    r = http("POST", "/api/jugadores/registro", {"alias": "", "correo": "no-es-correo"})
    check("RF-06", "campos inválidos -> 400 con 'errores' por campo",
          es_problema(r, 400) and {"alias", "correo", "password"} <= set((r.json or {}).get("errores", {})), r)

    # RF-07: login
    r = http("POST", "/api/jugadores/login", {"correo": jugador(ctx, 0)["correo"], "password": CLAVE})
    check("RF-07", "login correcto devuelve token Bearer",
          r.estado == 200 and r.json.get("token") and r.json.get("tipo") == "Bearer", r)
    ctx["token"] = jugador(ctx, 0)["token"] = (r.json or {}).get("token")
    r = http("POST", "/api/jugadores/login", {"correo": jugador(ctx, 0)["correo"], "password": "mala"})
    check("RF-07", "contraseña incorrecta -> 401", es_problema(r, 401), r)
    r = http("POST", "/api/jugadores/login", {"correo": "aztecapro@demo.gamerest.com", "password": "Demo1234!"})
    check("RF-07", "login de la cuenta demo aztecapro", r.estado == 200 and r.json.get("token"), r)

    # RF-38: sesión en Redis con expiración
    r = http("GET", "/api/jugadores/sesion", token=ctx["token"])
    exp = (r.json or {}).get("expiraEnSegundos", -1)
    check("RF-38", "GET /sesion con token: jugador y segundos restantes (0, 24h]",
          r.estado == 200 and r.json.get("jugadorId") == jugador(ctx, 0)["id"] and 0 < exp <= 86400, r)
    check("RF-38", "GET /sesion sin token -> 401", es_problema(http("GET", "/api/jugadores/sesion"), 401))

    # Logout: el token deja de servir (sesión borrada en Redis)
    t16 = login(ctx, 16)
    check("RF-38", "sesión del J16 activa antes del logout", http("GET", "/api/jugadores/sesion", token=t16).estado == 200)
    r = http("POST", "/api/jugadores/logout", token=t16)
    check("RF-07", "logout -> 204", r.estado == 204, r)
    r = http("GET", "/api/jugadores/sesion", token=t16)
    check("RF-38", "tras logout GET /sesion -> 401", es_problema(r, 401), r)
    r = http("POST", "/api/videojuegos", {}, token=t16)
    check("RF-38", "tras logout una escritura -> 401", es_problema(r, 401), r)
    jugador(ctx, 16)["token"] = None

    # RF-07: escrituras sin token
    r = http("POST", "/api/videojuegos", {"titulo": "QA"})
    check("RF-07", "escritura sin token -> 401 ProblemDetail", es_problema(r, 401), r)
    r = http("POST", "/api/videojuegos", {}, cabeceras={"Authorization": "Bearer token.falso.x"})
    check("RF-07", "token inválido -> 401", es_problema(r, 401), r)
    # DEF-01: la misma escritura con la ruta codificada (%61 = 'a') no debe saltarse el filtro.
    # El cuerpo vacío es inválido, así que aunque se salte el filtro no se crea nada.
    r = http("POST", "/%61pi/videojuegos", {})
    check("RF-07", "DEF-01 ruta codificada /%61pi/videojuegos sin token -> 401", r.estado == 401, r)

    # RF-08
    tk0, id0, id1 = ctx["token"], jugador(ctx, 0)["id"], jugador(ctx, 1)["id"]
    r = http("PUT", f"/api/jugadores/{id0}", {"alias": jugador(ctx, 0)["alias"], "correo": jugador(ctx, 0)["correo"],
             "pais": "Perú", "plataformas": ["PC", "PS5"], "generosFavoritos": ["Deportes"]}, tk0)
    check("RF-08", "actualizar el propio perfil", r.estado == 200 and r.json.get("pais") == "Perú", r)
    r = http("PUT", f"/api/jugadores/{id1}", {"alias": "QA-hack", "correo": "hack@qa.gamerest.test"}, tk0)
    check("RF-08", "modificar el perfil de otro jugador -> 403", es_problema(r, 403), r)
    r = http("GET", f"/api/jugadores/{id0}")
    check("RF-08", "consultar perfil", r.estado == 200 and r.json.get("alias") == jugador(ctx, 0)["alias"], r)

    # RF-10
    r = http("GET", f"/api/jugadores/buscar?alias=QA-{run}")
    check("RF-10", "buscar por alias encuentra los 17 jugadores QA", r.estado == 200 and len(r.json) == 17,
          f"{r.estado} {len(r.json or [])}")
    r = http("GET", "/api/jugadores/pais/Per%C3%BA")
    check("RF-10", "filtrar por país", r.estado == 200 and any(j["id"] == id0 for j in r.json), r)
    r = http("GET", "/api/jugadores/plataforma/PS5")
    check("RF-10", "filtrar por plataforma", r.estado == 200 and any(j["id"] == id0 for j in r.json), r)
    for ruta in ("/api/jugadores/genero/Deportes", "/api/jugadores/nivel/1"):
        r = http("GET", ruta)
        check("RF-10", f"GET {ruta}", r.estado == 200 and isinstance(r.json, list), r)


def videojuegos(ctx):
    run, tk = ctx["run"], ctx["token"]
    metricas = [{"nombre": "oro", "tipo": "NUMERO", "obligatoria": True},
                {"nombre": "rol", "tipo": "TEXTO", "obligatoria": False}]
    base = {"titulo": f"QA-{run} Juego CRUD", "genero": "MOBA", "plataformas": ["PC"],
            "desarrolladora": f"QA-{run} Studio", "fechaLanzamiento": "2026-01-15", "modos": ["Normal"],
            "atributosEspecificos": {"campeones": ["Ana", "Leo"], "roles": ["Top", "Mid"]},
            "metricasPartida": metricas}
    r = http("POST", "/api/videojuegos", base, tk)
    ok = check("RF-01", "registrar videojuego -> 201", r.estado == 201, r)
    vid = r.json["id"] if ok else None
    check("RF-02", "atributos específicos por género guardados",
          ok and r.json.get("atributosEspecificos", {}).get("campeones") == ["Ana", "Leo"], r)
    check("RF-03", "esquema de métricas guardado (nombre, tipo, obligatoria)",
          ok and [m["nombre"] for m in r.json.get("metricasPartida", [])] == ["oro", "rol"], r)
    check("RF-01", "título repetido -> 409", es_problema(http("POST", "/api/videojuegos", base, tk), 409))
    r = http("POST", "/api/videojuegos", {**base, "titulo": f"QA-{run} x", "genero": "Ajedrez"}, tk)
    check("RF-01", "género no soportado -> 400", es_problema(r, 400), r)
    r = http("POST", "/api/videojuegos", {**base, "titulo": f"QA-{run} x", "plataformas": [], "modos": []}, tk)
    check("RF-01", "sin plataformas ni modos -> 400 con errores",
          es_problema(r, 400) and {"plataformas", "modos"} <= set((r.json or {}).get("errores", {})), r)
    r = http("POST", "/api/videojuegos", {**base, "titulo": f"QA-{run} x",
             "metricasPartida": metricas + [{"nombre": "ORO", "tipo": "NUMERO", "obligatoria": False}]}, tk)
    check("RF-03", "métrica con nombre repetido -> 400", es_problema(r, 400), r)
    r = http("POST", "/api/videojuegos", {**base, "titulo": f"QA-{run} x",
             "metricasPartida": [{"nombre": "oro", "obligatoria": True}]}, tk)
    check("RF-03", "métrica sin tipo -> 400", es_problema(r, 400), r)

    if vid:
        check("RF-04", "consultar detalle", http("GET", f"/api/videojuegos/{vid}").estado == 200)
        r = http("PUT", f"/api/videojuegos/{vid}", {**base, "desarrolladora": f"QA-{run} Studio2",
                 "atributosEspecificos": {"campeones": ["Ana"], "roles": ["Top"]}}, tk)
        check("RF-04", "actualizar videojuego", r.estado == 200 and r.json.get("desarrolladora") == f"QA-{run} Studio2", r)
        for ruta in ("/api/videojuegos/genero/MOBA", "/api/videojuegos/plataforma/PC",
                     f"/api/videojuegos/desarrolladora/QA-{run}%20Studio2"):
            r = http("GET", ruta)
            check("RF-04", f"filtro {ruta.split('/')[3]} incluye el juego QA",
                  r.estado == 200 and any(v["id"] == vid for v in r.json), r)
        r = http("DELETE", f"/api/videojuegos/{vid}", token=tk)
        check("RF-04", "eliminar (desactivar) -> 204", r.estado == 204, r)
        r = http("GET", "/api/videojuegos")
        check("RF-04", "el juego desactivado ya no se lista", r.estado == 200 and all(v["id"] != vid for v in r.json))
        r = http("GET", f"/api/videojuegos/{vid}")
        check("RF-04", "DEF-05 consultar un juego desactivado -> 404", r.estado == 404, r)

    # RF-05: Steam es un servicio externo
    r = http("GET", "/api/videojuegos/steam/730")
    check("RF-05", "consultar un juego en la API de Steam (appid 730)", r.estado == 200 and r.json, r)

    # Videojuego de partidas, con los cuatro tipos de métrica
    r = http("POST", "/api/videojuegos", {
        "titulo": f"QA-{run} Futbol", "genero": "DEPORTES", "plataformas": ["PC"], "modos": ["Duelo"],
        "atributosEspecificos": {"estadios": ["QA Arena"]},
        "metricasPartida": [{"nombre": "goles", "tipo": "NUMERO", "obligatoria": True},
                            {"nombre": "precision", "tipo": "PORCENTAJE", "obligatoria": False},
                            {"nombre": "posesion", "tipo": "TIEMPO", "obligatoria": False},
                            {"nombre": "rol", "tipo": "TEXTO", "obligatoria": False}]}, tk)
    check("RF-01", "registrar el videojuego de partidas (4 tipos de métrica)", r.estado == 201, r)
    ctx["juego"] = r.json["id"]


def equipos(ctx):
    run = ctx["run"]
    t0, t1, t2 = login(ctx, 0), login(ctx, 1), login(ctx, 2)
    id0, id1, id9 = jugador(ctx, 0)["id"], jugador(ctx, 1)["id"], jugador(ctx, 9)["id"]
    datos = {"nombre": f"QA-{run} Equipo", "tag": f"Q{run[-4:]}", "pais": "Colombia", "capitanId": id0}
    r = http("POST", "/api/equipos", {**datos, "capitanId": id1}, t0)
    check("RF-16", "crear equipo con otro jugador como capitán -> 403", es_problema(r, 403), r)
    r = http("POST", "/api/equipos", datos, t0)
    ok = check("RF-16", "crear equipo -> 201, creador capitán y primer miembro",
               r.estado == 201 and r.json["capitanId"] == id0 and r.json["miembros"][0]["jugadorId"] == id0, r)
    if not ok:
        return
    eq = ctx["equipo"] = r.json["id"]
    check("RF-16", "fecha de creación asignada", bool(r.json.get("fechaCreacion")))
    r = http("POST", "/api/equipos", {**datos, "tag": "QX" + run[-3:], "capitanId": id1}, t1)
    check("RF-16", "nombre de equipo repetido -> 409", es_problema(r, 409), r)

    r = http("POST", f"/api/equipos/{eq}/miembros", {"jugadorId": id1, "rol": "Defensa"}, t0)
    check("RF-17", "el capitán agrega un miembro", r.estado == 200 and
          sum(1 for m in r.json["miembros"] if not m.get("fechaSalida")) == 2, r)
    r = http("POST", f"/api/equipos/{eq}/miembros", {"jugadorId": id1, "rol": "Defensa"}, t0)
    check("RF-17", "agregar dos veces al mismo jugador -> 400", es_problema(r, 400), r)
    r = http("POST", f"/api/equipos/{eq}/miembros", {"jugadorId": jugador(ctx, 3)["id"], "rol": "X"}, t2)
    check("RF-17", "un no capitán no agrega miembros -> 403", es_problema(r, 403), r)
    r = http("POST", "/api/equipos", {"nombre": f"QA-{run} Otro", "tag": "QO" + run[-3:], "pais": "Perú",
             "capitanId": id1}, t1)
    check("RF-17", "un miembro no puede crear/estar en otro equipo -> 400", es_problema(r, 400), r)

    r = http("PUT", f"/api/equipos/{eq}/capitan", {"nuevoCapitanId": id1}, t0)
    check("RF-18", "transferir la capitanía a un miembro", r.estado == 200 and r.json["capitanId"] == id1, r)
    r = http("PUT", f"/api/equipos/{eq}/capitan", {"nuevoCapitanId": jugador(ctx, 5)["id"]}, t1)
    check("RF-18", "nuevo capitán que no es miembro -> 400", es_problema(r, 400), r)
    r = http("DELETE", f"/api/equipos/{eq}/miembros/{id0}", token=t1)
    check("RF-17", "el nuevo capitán retira al anterior", r.estado == 200, r)
    r = http("GET", f"/api/equipos/{eq}/miembros/historial")
    salida = [m for m in (r.json or []) if m["jugadorId"] == id0]
    check("RF-17", "el retirado queda en el historial con fecha de salida",
          r.estado == 200 and salida and salida[0].get("fechaSalida"), r)
    r = http("GET", f"/api/equipos/{eq}/miembros")
    check("RF-19", "miembros activos = 1", r.estado == 200 and [m["jugadorId"] for m in r.json] == [id1], r)

    # RF-33: solicitud de ingreso
    t9 = login(ctx, 9)
    r = http("POST", f"/api/equipos/{eq}/solicitudes", token=t9)
    check("RF-33", "solicitar unirse a un equipo -> 201", r.estado == 201, r)
    r = http("POST", f"/api/equipos/{eq}/solicitudes", token=t9)
    check("RF-33", "segunda solicitud pendiente -> rechazada (4xx)", 400 <= r.estado < 500, r)
    r = http("GET", f"/api/equipos/{eq}/solicitudes")
    check("RF-33", "listar solicitudes pendientes", r.estado == 200 and any(s.get("jugadorId") == id9 for s in r.json), r)
    r = http("PUT", f"/api/equipos/{eq}/solicitudes/{id9}/aceptar", token=t1)
    check("RF-33", "el capitán acepta la solicitud", r.estado == 200, r)
    r = http("GET", f"/api/equipos/{eq}/miembros")
    check("RF-33", "el aceptado pasa a ser miembro", r.estado == 200 and any(m["jugadorId"] == id9 for m in r.json), r)


def temporadas(ctx):
    tk = ctx["token"]
    r = http("GET", "/api/temporadas")
    hoy = dt.date.today().isoformat()
    actual = [t for t in (r.json or []) if t["estado"] == "ACTIVA" and t["fechaInicio"] <= hoy <= t["fechaFin"]]
    check("RF-25", "consultar temporadas y hallar la activa de hoy", r.estado == 200 and len(actual) == 1, r)
    ctx["temporada"] = actual[0]["id"] if actual else None
    ctx["temporada_rango"] = (actual[0]["fechaInicio"], actual[0]["fechaFin"]) if actual else None
    r = http("GET", "/api/temporadas/estado/ACTIVA")
    check("RF-25", "DEF-07 solo hay una temporada ACTIVA a la vez (datos de Atlas)",
          r.estado == 200 and len(r.json) == 1, [t["nombre"] for t in (r.json or [])])
    if ctx["temporada"]:
        r = http("GET", f"/api/temporadas/{ctx['temporada']}")
        check("RF-25", "consultar temporada por id", r.estado == 200, r)
        ini = dt.date.fromisoformat(ctx["temporada_rango"][0]) + dt.timedelta(days=1)
        r = http("POST", "/api/temporadas", {"nombre": f"QA-{ctx['run']} Solapada",
                 "fechaInicio": ini.isoformat(), "fechaFin": (ini + dt.timedelta(days=10)).isoformat()}, tk)
        check("RF-25", "temporada con fechas solapadas -> 400", es_problema(r, 400) and "superpon" in r.json["detail"], r)
    r = http("POST", "/api/temporadas", {"nombre": f"QA-{ctx['run']} Invertida",
             "fechaInicio": "2031-05-10", "fechaFin": "2031-05-01"}, tk)
    check("RF-25", "fecha de inicio posterior al fin -> 400", es_problema(r, 400), r)
    r = http("POST", "/api/temporadas", {}, tk)
    check("RF-25", "temporada sin campos -> 400 con errores",
          es_problema(r, 400) and {"nombre", "fechaInicio", "fechaFin"} <= set(r.json.get("errores", {})), r)


def partidas(ctx):
    tk = ctx["token"]
    j = {i: jugador(ctx, i)["id"] for i in range(17)}
    buenas_a = {"goles": 3, "precision": 55.5, "posesion": "00:03:20", "rol": "Delantero"}
    r = partida(ctx, j[2], j[3], metricas_a=buenas_a)
    ok = check("RF-11", "registrar partida válida (2xx)", r.estado in (200, 201), r)
    check("RF-11", "DEF-06 registrar partida responde 201 Created", r.estado == 201, r.estado)
    if ok:
        ctx["partida1"] = r.json["id"]
        check("RF-11", "temporada asignada sola según la fecha", r.json.get("temporadaId") == ctx["temporada"], r.json.get("temporadaId"))
        check("RF-12", "métricas guardadas con su tipo", r.json["participantes"][0]["metricas"] == buenas_a, r.json["participantes"][0])

    casos = [
        ("métrica no definida en el esquema", {"goles": 1, "vuelos": 2}, "vuelos"),
        ("falta métrica obligatoria", {"precision": 10}, "goles"),
        ("tipo NUMERO con texto", {"goles": "tres"}, "goles"),
        ("PORCENTAJE fuera de 0-100", {"goles": 1, "precision": 150}, "precision"),
        ("TIEMPO sin formato HH:mm:ss", {"goles": 1, "posesion": "3 minutos"}, "posesion"),
        ("TEXTO con número", {"goles": 1, "rol": 7}, "rol"),
    ]
    for nombre, metricas, campo in casos:
        r = partida(ctx, j[2], j[3], metricas_a=metricas)
        check("RF-12", f"{nombre} -> 400 indicando la métrica",
              es_problema(r, 400) and campo in r.json["detail"], r)
    r = partida(ctx, j[2], j[3], modo="Torneo")
    check("RF-11", "modo que no es del videojuego -> 400", es_problema(r, 400), r)
    r = partida(ctx, j[2], "000000000000000000000000")
    check("RF-11", "jugador inexistente -> 400", es_problema(r, 400), r)
    r = partida(ctx, j[2], j[2])
    check("RF-11", "jugador repetido en la partida -> 400", es_problema(r, 400), r)
    r = http("POST", "/api/partidas", {}, tk)
    check("RF-11", "partida sin campos -> 400 con errores",
          es_problema(r, 400) and {"videojuegoId", "fecha", "participantes"} <= set(r.json.get("errores", {})), r)
    r = http("GET", f"/api/partidas/jugador/{j[3]}/historial")
    check("RF-12", "las partidas inválidas no se registraron", r.estado == 200 and total_pagina(r) == 1, r)

    # RF-09 / RF-15
    a, b = http("GET", f"/api/jugadores/{j[2]}").json, http("GET", f"/api/jugadores/{j[3]}").json
    ea, eb = a["estadisticas"], b["estadisticas"]
    check("RF-09", "ganador: 1 partida, 1 victoria, +10 de habilidad, 0.2 h",
          ea["partidasJugadas"] == 1 and ea["victorias"] == 1 and ea["puntajeHabilidad"] == 10
          and abs(ea["horasJugadas"] - 0.2) < 1e-6, ea)
    check("RF-09", "perdedor: 1 derrota y habilidad mínima 0",
          eb["partidasJugadas"] == 1 and eb["derrotas"] == 1 and eb["puntajeHabilidad"] == 0, eb)

    # RF-30 / RF-31
    logros = {l["nombre"]: l["id"] for l in http("GET", "/api/logros").json}
    primera = logros.get("Primera sangre")
    check("RF-30", "logro 'Primera sangre' otorgado al jugar la primera partida",
          primera and any(l["logroId"] == primera and l.get("fechaObtencion") for l in a.get("logros") or []), a.get("logros"))
    check("RF-31", "los logros del jugador se consultan con su fecha (perfil)", bool(a.get("logros")), a.get("logros"))

    # RF-14
    r = http("GET", f"/api/partidas/jugador/{j[2]}/historial?pagina=0&tamano=5")
    check("RF-14", "historial del jugador paginado", r.estado == 200 and total_pagina(r) == 1, r)
    r = http("GET", f"/api/partidas/videojuego/{ctx['juego']}/historial")
    check("RF-14", "historial del videojuego", r.estado == 200 and total_pagina(r) == 1, r)
    r = http("GET", f"/api/partidas/jugador/{j[2]}/historial?pagina=-1")
    check("RF-14", "página negativa -> 400", es_problema(r, 400), r)

    # RF-27: estadísticas por temporada tras registrar la partida
    r = http("GET", f"/api/estadisticas-temporada/jugador/{j[2]}")
    fila = [e for e in (r.json or []) if e["temporadaId"] == ctx["temporada"] and e["videojuegoId"] == ctx["juego"]]
    check("RF-27", "fila de estadísticas por temporada creada (1 partida, 1 victoria)",
          r.estado == 200 and fila and fila[0]["partidasJugadas"] == 1 and fila[0]["victorias"] == 1, r)
    check("RF-27", "métricas promedio acumuladas (goles=3)",
          fila and (fila[0].get("metricasPromedio") or {}).get("goles") == 3, fila)
    r = http("GET", f"/api/estadisticas-temporada/temporada/{ctx['temporada']}")
    check("RF-27", "consultar estadísticas de la temporada", r.estado == 200 and any(e["jugadorId"] == j[2] for e in r.json))

    # RF-13: una partida CANCELADA no afecta las estadísticas
    r = partida(ctx, j[4], j[5], estado="CANCELADA")
    check("RF-13", "registrar partida CANCELADA", r.estado in (200, 201), r)
    e5 = http("GET", f"/api/jugadores/{j[5]}").json["estadisticas"]
    check("RF-13", "la partida cancelada no suma estadísticas", e5["partidasJugadas"] == 0, e5)

    # RF-19 / RF-15: estadísticas del equipo al finalizar una partida
    if ctx.get("equipo"):
        antes = http("GET", f"/api/equipos/{ctx['equipo']}/estadisticas").json
        r = partida(ctx, j[1], j[4], equipo_a=ctx["equipo"])
        check("RF-11", "partida con equipo del participante", r.estado in (200, 201), r)
        despues = http("GET", f"/api/equipos/{ctx['equipo']}/estadisticas").json
        check("RF-19", "DEF-02 las estadísticas del equipo suman la partida ganada",
              (despues.get("partidasJugadas") or 0) == (antes.get("partidasJugadas") or 0) + 1
              and (despues.get("victorias") or 0) == (antes.get("victorias") or 0) + 1, f"antes={antes} después={despues}")
        r = partida(ctx, j[2], j[4], equipo_a=ctx["equipo"])
        check("RF-11", "jugador que no es miembro del equipo indicado -> 400", es_problema(r, 400), r)


def rankings(ctx):
    juego, tk = ctx["juego"], ctx["token"]
    j = {i: jugador(ctx, i)["id"] for i in range(17)}
    r = http("GET", f"/api/rankings/videojuego/{juego}?limite=50")
    vivo = {e["jugadorId"]: e["puntos"] for e in (r.json or [])}
    check("RF-36", "ranking en vivo del videojuego: 3 puntos por victoria, 0 por derrota",
          r.estado == 200 and vivo.get(j[2]) == 3 and vivo.get(j[3]) == 0, vivo)
    check("RF-36", "la partida CANCELADA no entra al ranking", j[5] not in vivo, vivo)
    r = http("GET", f"/api/rankings/videojuego/{juego}/jugadores/{j[2]}")
    check("RF-36", "posición de un jugador", r.estado == 200 and r.json["puntos"] == 3 and r.json["posicion"] >= 1, r)
    r = http("GET", f"/api/rankings/videojuego/{juego}/jugadores/{j[15]}")
    check("RF-36", "jugador fuera del ranking -> 404", es_problema(r, 404), r)
    r = http("GET", f"/api/rankings/temporada/{ctx['temporada']}/jugadores/{j[2]}")
    check("RF-36", "ranking por temporada incluye la partida", r.estado == 200 and r.json["puntos"] >= 3, r)
    r = http("POST", f"/api/rankings/videojuego/{juego}/reconstruir?limite=50")
    check("RF-36", "reconstruir sin token -> 401", es_problema(r, 401), r)
    r = http("POST", f"/api/rankings/videojuego/{juego}/reconstruir?limite=50", token=tk)
    reconstruido = {e["jugadorId"]: e["puntos"] for e in (r.json or [])}
    check("RF-36", "ranking en vivo (Redis) == reconstruido desde MongoDB",
          r.estado == 200 and reconstruido == vivo, f"vivo={vivo} reconstruido={reconstruido}")
    r = http("GET", "/api/rankings/pais/x")
    check("RF-36", "tipo de ranking inválido -> 400", es_problema(r, 400), r)


def partidas_en_curso(ctx):
    juego, tk = ctx["juego"], ctx["token"]
    j = {i: jugador(ctx, i)["id"] for i in range(17)}
    r = http("POST", "/api/partidas/en-curso", {"videojuegoId": juego, "modo": "Duelo",
             "participantes": [{"jugadorId": j[5]}, {"jugadorId": j[6]}]}, tk)
    ok = check("RF-37", "iniciar partida en curso -> 201", r.estado == 201, r)
    if not ok:
        return
    pid = r.json["id"]
    r = http("GET", f"/api/partidas/en-curso/{pid}")
    check("RF-37", "consultar partida en curso (participantes y tiempo)",
          r.estado == 200 and len(r.json["participantes"]) == 2 and r.json["tiempoTranscurridoSegundos"] >= 0, r)
    r = http("PUT", f"/api/partidas/en-curso/{pid}/marcador", {"marcador": {j[5]: 1, j[6]: 0}}, tk)
    check("RF-37", "actualizar marcador parcial", r.estado == 200 and r.json["marcador"].get(j[5]) == 1, r)
    r = http("GET", f"/api/partidas/en-curso?videojuegoId={juego}")
    check("RF-37", "listar partidas en curso del videojuego", r.estado == 200 and any(p["id"] == pid for p in r.json), r)
    r = http("POST", "/api/partidas/en-curso", {"videojuegoId": juego, "modo": "Duelo",
             "participantes": [{"jugadorId": j[5]}, {"jugadorId": j[7]}]}, tk)
    check("RF-37", "un jugador no puede estar en dos partidas en curso -> 409", es_problema(r, 409), r)
    r = http("POST", "/api/partidas/en-curso", {"videojuegoId": juego, "modo": "Duelo"}, tk)
    check("RF-37", "DEF-03 iniciar sin participantes -> 400 (validación)", es_problema(r, 400), r)
    r = http("POST", "/api/partidas/en-curso", {"videojuegoId": juego, "modo": "Duelo",
             "participantes": [{"jugadorId": j[7]}]}, tk)
    check("RF-37", "un solo participante -> 400", es_problema(r, 400), r)

    def cierre(a, b, metricas_a, mapa=None):
        cuerpo = {"resultado": "VICTORIA", "participantes": [
            {"jugadorId": a, "resultadoIndividual": "VICTORIA", "metricas": metricas_a},
            {"jugadorId": b, "resultadoIndividual": "DERROTA", "metricas": {"goles": 0}}]}
        if mapa:
            cuerpo["mapa"] = mapa
        return cuerpo

    r = http("POST", f"/api/partidas/en-curso/{pid}/finalizar", cierre(j[5], j[6], {}, "Estadio QA"), tk)
    check("RF-13", "finalizar con métricas inválidas -> 400", es_problema(r, 400), r)
    check("RF-13", "tras el fallo la partida sigue en curso", http("GET", f"/api/partidas/en-curso/{pid}").estado == 200)
    r = http("POST", f"/api/partidas/en-curso/{pid}/finalizar", cierre(j[5], j[6], {"goles": 2}, "Estadio QA"), tk)
    ok = check("RF-13", "finalizar -> 201 y queda FINALIZADA en MongoDB",
               r.estado == 201 and r.json.get("estado") == "FINALIZADA", r)
    nueva = r.json.get("id") if ok else None
    if ok:
        ctx.setdefault("finalizadas", []).append((j[5], j[6]))
    check("RF-13", "al finalizar sale de Redis (404)", es_problema(http("GET", f"/api/partidas/en-curso/{pid}"), 404))
    r = http("GET", f"/api/partidas/jugador/{j[5]}/historial")
    check("RF-13", "la partida finalizada aparece en el historial",
          r.estado == 200 and any(p["id"] == nueva and p["estado"] == "FINALIZADA" for p in r.json.get("content", [])), r)
    e5 = http("GET", f"/api/jugadores/{j[5]}").json["estadisticas"]
    check("RF-15", "al finalizar se actualizan las estadísticas del jugador", e5["victorias"] == 1, e5)
    r = http("GET", f"/api/rankings/videojuego/{juego}/jugadores/{j[5]}")
    check("RF-15", "al finalizar se actualiza el ranking en vivo", r.estado == 200 and r.json["puntos"] == 3, r)

    # DEF-04: "mapa" es opcional al iniciar y al finalizar, pero si falta en ambos
    # el cierre falla (Objects.requireNonNullElse con los dos nulos). Las partidas
    # creadas por el emparejamiento nunca tienen mapa.
    r = http("POST", "/api/partidas/en-curso", {"videojuegoId": juego, "modo": "Duelo",
             "participantes": [{"jugadorId": j[10]}, {"jugadorId": j[11]}]}, tk)
    if check("RF-37", "iniciar partida en curso sin mapa", r.estado == 201, r):
        pid2 = r.json["id"]
        r = http("POST", f"/api/partidas/en-curso/{pid2}/finalizar", cierre(j[10], j[11], {"goles": 1}), tk)
        if check("RF-13", "DEF-04 finalizar una partida en curso sin mapa -> 201", r.estado == 201, r):
            ctx.setdefault("finalizadas", []).append((j[10], j[11]))
        else:
            http("DELETE", f"/api/partidas/en-curso/{pid2}", token=tk)  # limpieza

    # Cancelar: se descarta sin registrarse
    antes = total_pagina(http("GET", f"/api/partidas/jugador/{j[11]}/historial"))
    r = http("POST", "/api/partidas/en-curso", {"videojuegoId": juego, "modo": "Duelo",
             "participantes": [{"jugadorId": j[11]}, {"jugadorId": j[10]}]}, tk)
    if check("RF-37", "iniciar otra partida en curso", r.estado == 201, r):
        pid3 = r.json["id"]
        check("RF-13", "cancelar partida en curso -> 204", http("DELETE", f"/api/partidas/en-curso/{pid3}", token=tk).estado == 204)
        check("RF-13", "la cancelada no se registra",
              total_pagina(http("GET", f"/api/partidas/jugador/{j[11]}/historial")) == antes)


def emparejamiento(ctx):
    juego = ctx["juego"]
    t7, t8 = login(ctx, 7), login(ctx, 8)
    id7, id8 = jugador(ctx, 7)["id"], jugador(ctx, 8)["id"]
    cola = {"videojuegoId": juego, "modo": "Duelo"}
    check("RF-39", "GET /emparejamiento/estado sin token -> 401",
          es_problema(http("GET", "/api/emparejamiento/estado"), 401))
    r = http("POST", "/api/emparejamiento/cola", cola, t7)
    check("RF-39", "entrar a la cola -> EN_COLA", r.estado == 200 and r.json["estado"] == "EN_COLA", r)
    r = http("GET", "/api/emparejamiento/estado", token=t7)
    check("RF-39", "estado del jugador en cola", r.estado == 200 and r.json["estado"] == "EN_COLA" and r.json["posicion"] == 1, r)
    check("RF-39", "entrar dos veces -> 409", es_problema(http("POST", "/api/emparejamiento/cola", cola, t7), 409))
    r = http("GET", f"/api/emparejamiento/cola?videojuegoId={juego}&modo=Duelo")
    check("RF-39", "listar la cola", r.estado == 200 and [e["jugadorId"] for e in r.json] == [id7], r)
    check("RF-39", "salir de la cola -> 204", http("DELETE", "/api/emparejamiento/cola", token=t7).estado == 204)
    check("RF-39", "salir sin estar en cola -> 404", es_problema(http("DELETE", "/api/emparejamiento/cola", token=t7), 404))
    r = http("POST", "/api/emparejamiento/cola", {"videojuegoId": juego, "modo": "Ranked"}, t7)
    check("RF-39", "modo que no es del videojuego -> 400", es_problema(r, 400), r)

    http("POST", "/api/emparejamiento/cola", cola, t7)
    r = http("POST", "/api/emparejamiento/cola", cola, t8)
    ok = check("RF-39", "dos jugadores con habilidad similar quedan EMPAREJADOS",
               r.estado == 200 and r.json["estado"] == "EMPAREJADO"
               and {p["jugadorId"] for p in r.json["partida"]["participantes"]} == {id7, id8}, r)
    r2 = http("GET", "/api/emparejamiento/estado", token=t7)
    check("RF-39", "el otro jugador ve su partida", r2.estado == 200 and r2.json["estado"] == "EMPAREJADO", r2)
    if ok:  # limpieza: la partida creada por el emparejamiento se descarta
        http("DELETE", f"/api/partidas/en-curso/{r.json['partida']['id']}", token=t7)


def cache_reportes(ctx):
    juego, tk = ctx["juego"], ctx["token"]
    j2, j3 = jugador(ctx, 2)["id"], jugador(ctx, 3)["id"]
    ruta = f"/api/reportes/top-victorias?videojuego={juego}&limite=7"
    r1, r2 = http("GET", ruta), http("GET", ruta)
    check("RF-40", "primera consulta X-Cache: MISS", r1.estado == 200 and r1.cabeceras.get("X-Cache") == "MISS", r1.cabeceras.get("X-Cache"))
    check("RF-40", "segunda consulta X-Cache: HIT con el mismo resultado",
          r2.cabeceras.get("X-Cache") == "HIT" and r2.json == r1.json, r2.cabeceras.get("X-Cache"))
    antes = {e["jugadorId"]: e["victorias"] for e in r1.json}
    r = partida(ctx, j2, j3)
    check("RF-40", "registrar una partida nueva", r.estado in (200, 201), r)
    r3 = http("GET", ruta)
    despues = {e["jugadorId"]: e["victorias"] for e in r3.json}
    check("RF-40", "la partida invalida la caché (MISS) y el reporte refleja la victoria",
          r3.cabeceras.get("X-Cache") == "MISS" and despues.get(j2) == antes.get(j2, 0) + 1,
          f"{r3.cabeceras.get('X-Cache')} antes={antes.get(j2)} después={despues.get(j2)}")
    # DEF-10: el clasificador (RF-49) solo depende de "jugadores", y las estadísticas
    # del jugador se actualizan con updateOne (sin evento de Spring Data): una
    # partida nueva no invalida ese reporte y queda desactualizado hasta el TTL.
    ruta49 = "/api/reportes/clasificador-jugadores?criterio=pais"

    def colombia():
        rr = http("GET", ruta49)
        g = next((x for x in rr.json or [] if x["grupo"] == "Colombia"), {})
        return rr.cabeceras.get("X-Cache"), g.get("jugadores"), g.get("promedioPartidas")

    colombia()
    antes49 = colombia()
    r = partida(ctx, jugador(ctx, 14)["id"], jugador(ctx, 15)["id"])
    check("RF-40", "registrar una partida de dos jugadores de Colombia", r.estado in (200, 201), r)
    despues49 = colombia()
    check("RF-40", "DEF-10 la partida invalida el clasificador de jugadores (RF-49)",
          despues49[0] == "MISS" and despues49[2] != antes49[2], f"antes={antes49} después={despues49}")

    check("RF-40", "vaciar la caché sin token -> 401", es_problema(http("DELETE", "/api/reportes/cache"), 401))
    r = http("DELETE", "/api/reportes/cache", token=tk)
    check("RF-40", "vaciar la caché con token", r.estado == 200 and "reportesBorrados" in r.json, r)
    check("RF-40", "tras vaciar, la consulta vuelve a MISS", http("GET", ruta).cabeceras.get("X-Cache") == "MISS")


def reportes(ctx):
    juego, temp = ctx["juego"], ctx["temporada"]
    j = {i: jugador(ctx, i)["id"] for i in range(17)}
    hoy = dt.date.today().isoformat()
    # Comprobación contra lo escrito en MongoDB: partidas FINALIZADA que este
    # script registró en el juego QA hasta aquí y jugadores distintos en ellas
    fin = ctx.get("finalizadas", [])
    esperadas = len(fin)
    unicos = len({x for par in fin for x in par})
    print(f"     (el script registró {esperadas} partidas finalizadas con {unicos} jugadores distintos)")

    r = http("GET", f"/api/reportes/top-victorias?videojuego={juego}&limite=50")
    fila = next((e for e in (r.json or []) if e["jugadorId"] == j[2]), None)
    check("RF-41", "top victorias: J02 con 2 victorias en 2 partidas (100 %)",
          r.estado == 200 and fila and fila["victorias"] == 2 and fila["partidas"] == 2
          and fila["porcentajeVictorias"] == 100, fila)
    r = http("GET", f"/api/reportes/top-victorias?temporada={temp}&limite=5")
    check("RF-41", "top victorias por temporada", r.estado == 200 and len(r.json) <= 5, r)

    r = http("GET", "/api/reportes/juegos-populares?limite=100")
    fila = next((e for e in (r.json or []) if e["videojuegoId"] == juego), None)
    check("RF-42", f"juegos populares: el juego QA con {esperadas} partidas y {unicos} jugadores únicos",
          r.estado == 200 and fila and fila["partidas"] == esperadas and fila["jugadoresUnicos"] == unicos, fila)
    check("RF-42", "horas jugadas acumuladas (> 0)", fila and fila["horasJugadas"] > 0, fila)

    r = http("GET", f"/api/reportes/rendimiento-temporada?temporada={temp}&videojuego={juego}")
    fila = (r.json or [{}])[0] if r.estado == 200 else {}
    check("RF-43", "rendimiento por temporada (jugadores) del juego QA",
          r.estado == 200 and fila.get("partidas", 0) >= 1 and fila.get("tipo") == "jugador", r)
    r = http("GET", f"/api/reportes/rendimiento-temporada?temporada={temp}&videojuego={juego}&tipo=equipo")
    check("RF-43", "rendimiento por temporada (equipos)", r.estado == 200, r)

    r = http("GET", f"/api/reportes/mejores-equipos?videojuego={juego}&limite=50")
    fila = next((e for e in (r.json or []) if e["equipoId"] == ctx.get("equipo")), None)
    check("RF-44", "mejores equipos: el equipo QA con 1 partida y 1 victoria",
          r.estado == 200 and fila and fila["partidas"] == 1 and fila["victorias"] == 1, fila)

    r = http("GET", "/api/reportes/estadisticas-genero")
    fila = next((e for e in (r.json or []) if e["genero"] == "DEPORTES"), None)
    check("RF-45", "estadísticas por género incluyen DEPORTES",
          r.estado == 200 and fila and fila["partidas"] >= esperadas, fila)

    r = http("GET", f"/api/reportes/partidas?desde={hoy}&hasta={hoy}&videojuego={juego}")
    contenido = (r.json or {}).get("contenido", [])
    check("RF-46", "partidas del rango en orden cronológico",
          r.estado == 200 and [p["fecha"] for p in contenido] == sorted(p["fecha"] for p in contenido), r)
    check("RF-46", f"DEF-09 solo cuenta partidas jugadas (FINALIZADA): {esperadas}",
          r.estado == 200 and r.json["totalElementos"] == esperadas,
          f"total={(r.json or {}).get('totalElementos')} estados={[p['estado'] for p in contenido]}")
    r = http("GET", f"/api/reportes/partidas?desde={hoy}&hasta=2020-01-01")
    check("RF-46", "desde posterior a hasta -> 400", es_problema(r, 400), r)

    r = http("GET", f"/api/jugadores/{j[2]}/evolucion?videojuego={juego}")
    fila = next((t for t in (r.json or {}).get("temporadas", []) if t["temporadaId"] == temp), None)
    check("RF-47", "evolución del jugador por temporada (2 victorias)",
          r.estado == 200 and fila and fila["victorias"] == 2, r)
    check("RF-28", "la evolución incluye habilidad y métricas promedio",
          fila and fila.get("puntajeHabilidad") is not None and "goles" in (fila.get("metricasPromedio") or {}), fila)

    for criterio in ("pais", "plataforma", "genero", "nivel", "habilidad"):
        r = http("GET", f"/api/reportes/clasificador-jugadores?criterio={criterio}")
        check("RF-49", f"clasificador por {criterio}", r.estado == 200 and isinstance(r.json, list) and r.json, r)
    r = http("GET", "/api/reportes/clasificador-jugadores?criterio=pais")
    check("RF-49", "el grupo Perú incluye al jugador QA actualizado",
          any(g["grupo"] == "Perú" and g["jugadores"] >= 1 for g in r.json or []), r)
    check("RF-49", "criterio inválido -> 400",
          es_problema(http("GET", "/api/reportes/clasificador-jugadores?criterio=color"), 400))


def torneo(ctx):
    run, juego, temp, tk = ctx["run"], ctx["juego"], ctx["temporada"], ctx["token"]
    j = {i: jugador(ctx, i)["id"] for i in range(17)}
    hoy = dt.date.today()
    fin = ctx["temporada_rango"][1]
    datos = {"nombre": f"QA-{run} Liga", "videojuegoId": juego, "temporadaId": temp,
             "fechaInicio": hoy.isoformat(), "fechaFin": fin, "formato": "LIGA", "tipo": "INDIVIDUAL"}
    r = http("POST", "/api/torneos", {**datos, "fechaFin": "2099-01-01"}, tk)
    check("RF-20", "fechas fuera de la temporada -> 400", es_problema(r, 400), r)
    r = http("POST", "/api/torneos", {**datos, "videojuegoId": "000000000000000000000000"}, tk)
    check("RF-20", "videojuego inexistente -> 400", es_problema(r, 400), r)
    r = http("POST", "/api/torneos", datos, tk)
    ok = check("RF-20", "crear torneo -> 201 en INSCRIPCIONES", r.estado == 201 and r.json["estado"] == "INSCRIPCIONES", r)
    if not ok:
        return
    tid = ctx["torneo"] = r.json["id"]

    inscritos = sum(http("POST", f"/api/torneos/{tid}/inscritos", {"participanteId": j[i]}, tk).estado == 201
                    for i in range(15))
    check("RF-21", "inscribir 15 jugadores", inscritos == 15, inscritos)
    r = http("POST", f"/api/torneos/{tid}/iniciar", token=tk)
    check("RF-24", "iniciar con 15 inscritos (mínimo 16) -> 409", es_problema(r, 409), r)
    check("RF-21", "inscribir al 16.º", http("POST", f"/api/torneos/{tid}/inscritos", {"participanteId": j[15]}, tk).estado == 201)
    r = http("POST", f"/api/torneos/{tid}/inscritos", {"participanteId": j[15]}, tk)
    check("RF-21", "inscripción duplicada -> 409", es_problema(r, 409), r)
    if ctx.get("equipo"):
        r = http("POST", f"/api/torneos/{tid}/inscritos", {"participanteId": ctx["equipo"]}, tk)
        check("RF-21", "un equipo en torneo individual -> 400", es_problema(r, 400), r)
    r = http("POST", f"/api/torneos/{tid}/iniciar", token=tk)
    check("RF-24", "iniciar con 16 -> EN_CURSO", r.estado == 200 and r.json["estado"] == "EN_CURSO", r)
    r = http("POST", f"/api/torneos/{tid}/inscritos", {"participanteId": j[16]}, tk)
    check("RF-21", "inscribir con el torneo iniciado -> 409", es_problema(r, 409), r)

    r = http("POST", f"/api/torneos/{tid}/fases", {"nombre": "Jornada X", "enfrentamientos": [
        {"participanteAId": j[12], "participanteBId": j[16]}]}, tk)
    check("RF-22", "enfrentamiento con un no inscrito -> 4xx", 400 <= r.estado < 500 and r.json and r.json.get("detail"), r)
    r = http("POST", f"/api/torneos/{tid}/fases", {"nombre": "Jornada 1", "enfrentamientos": [
        {"participanteAId": j[12], "participanteBId": j[13]},
        {"participanteAId": j[14], "participanteBId": j[15]}]}, tk)
    check("RF-22", "programar la jornada 1 -> 201", r.estado == 201 and len(r.json["fases"]) == 1, r)

    r = partida(ctx, j[12], j[16], torneo=tid)
    check("RF-11", "partida de torneo con un jugador no inscrito -> 400", es_problema(r, 400), r)
    r = partida(ctx, j[12], j[13], torneo=tid)
    ok = check("RF-11", "partida del torneo (J12 gana a J13)", r.estado in (200, 201), r)
    pid = r.json["id"] if ok else None

    r = http("GET", f"/api/torneos/{tid}")
    enf = r.json["fases"][0]["enfrentamientos"][0] if r.estado == 200 else {}
    check("RF-22", "D-05 la partida se asocia sola al enfrentamiento (ganador y partidaId)",
          enf.get("ganadorId") == j[12] and enf.get("partidaId") == pid, enf)
    r = http("GET", f"/api/torneos/{tid}/clasificacion")
    tabla = {f["participanteId"]: f for f in (r.json or [])}
    check("RF-23", "clasificación recalculada: J12 1.º con 3 puntos, J13 con 1 derrota",
          r.estado == 200 and tabla.get(j[12], {}).get("posicion") == 1 and tabla[j[12]]["puntos"] == 3
          and tabla.get(j[13], {}).get("perdidos") == 1, r)
    check("RF-48", "la clasificación incluye a los 16 inscritos", len(tabla) == 16, len(tabla))
    check("RF-23", "DEF-08 la tabla incluye empates y diferencia",
          all("empates" in f and "diferencia" in f for f in tabla.values()), list(next(iter(tabla.values()), {})))
    r = http("GET", f"/api/rankings/torneo/{tid}")
    check("RF-36", "ranking en vivo del torneo", r.estado == 200 and r.json and r.json[0]["jugadorId"] == j[12], r)

    r = http("POST", f"/api/torneos/{tid}/finalizar", token=tk)
    check("RF-24", "finalizar sin cuerpo calcula el campeón (líder único J12)",
          r.estado == 200 and r.json["estado"] == "FINALIZADO" and r.json["ganadorId"] == j[12], r)
    r = http("POST", f"/api/torneos/{tid}/finalizar", token=tk)
    check("RF-24", "finalizar dos veces -> 409", es_problema(r, 409), r)
    campeon = http("GET", f"/api/jugadores/{j[12]}").json
    check("RF-24", "al campeón se le suma un torneo ganado", campeon["estadisticas"].get("torneosGanados") == 1,
          campeon["estadisticas"])
    logros = {l["nombre"]: l["id"] for l in http("GET", "/api/logros").json}
    check("RF-30", "logro 'Campeón de torneo' otorgado al finalizar",
          any(l["logroId"] == logros.get("Campeón de torneo") for l in campeon.get("logros") or []), campeon.get("logros"))


def logros_comunidad_resenas(ctx):
    run, juego, tk = ctx["run"], ctx["juego"], ctx["token"]
    t2, t3 = login(ctx, 2), login(ctx, 3)
    id2, id3 = jugador(ctx, 2)["id"], jugador(ctx, 3)["id"]

    # RF-29: catálogo de logros (objetivo inalcanzable; se elimina al final)
    logro = {"nombre": f"QA-{run} Logro", "descripcion": "Prueba J-18",
             "condicion": {"tipo": "PARTIDAS_JUGADAS", "valorObjetivo": 999999}, "puntos": 1}
    r = http("POST", "/api/logros", {**logro, "puntos": 0}, tk)
    check("RF-29", "logro con puntos 0 -> 400", es_problema(r, 400), r)
    r = http("POST", "/api/logros", logro, tk)
    if check("RF-29", "crear logro -> 201", r.estado == 201, r):
        lid = r.json["id"]
        check("RF-29", "consultar logro", http("GET", f"/api/logros/{lid}").estado == 200)
        r = http("PUT", f"/api/logros/{lid}", {**logro, "puntos": 2}, tk)
        check("RF-29", "actualizar logro", r.estado == 200 and r.json["puntos"] == 2, r)
        check("RF-29", "eliminar logro -> 204", http("DELETE", f"/api/logros/{lid}", token=tk).estado == 204)
        check("RF-29", "logro eliminado -> 404", es_problema(http("GET", f"/api/logros/{lid}"), 404))

    # RF-32
    check("RF-32", "seguir a otro jugador -> 204", http("POST", f"/api/jugadores/{id3}/seguir", token=t2).estado == 204)
    r = http("POST", f"/api/jugadores/{id3}/seguir", token=t2)
    check("RF-32", "seguir dos veces -> 4xx", 400 <= r.estado < 500, r)
    r = http("POST", f"/api/jugadores/{id2}/seguir", token=t2)
    check("RF-32", "seguirse a sí mismo -> 400", es_problema(r, 400), r)
    r = http("GET", f"/api/jugadores/{id2}/siguiendo")
    check("RF-32", "consultar a quién sigue", r.estado == 200 and any(x["id"] == id3 for x in r.json), r)
    r = http("GET", f"/api/jugadores/{id3}/seguidores")
    check("RF-32", "consultar seguidores", r.estado == 200 and any(x["id"] == id2 for x in r.json), r)
    check("RF-32", "dejar de seguir -> 204", http("DELETE", f"/api/jugadores/{id3}/seguir", token=t2).estado == 204)

    # RF-34 / RF-35
    r = http("POST", f"/api/videojuegos/{juego}/resenas", {"calificacion": 6, "comentario": "x"}, t2)
    check("RF-34", "calificación 6 -> 400", es_problema(r, 400), r)
    r = http("POST", f"/api/videojuegos/{juego}/resenas", {"calificacion": 5, "comentario": "QA: excelente"}, t2)
    ok = check("RF-34", "publicar reseña -> 201", r.estado == 201, r)
    rid = r.json["id"] if ok else None
    r = http("POST", f"/api/videojuegos/{juego}/resenas", {"calificacion": 4, "comentario": "otra"}, t2)
    check("RF-34", "segunda reseña del mismo jugador -> 409", es_problema(r, 409), r)
    if rid:
        r = http("PUT", f"/api/resenas/{rid}", {"calificacion": 1, "comentario": "hack"}, t3)
        check("RF-34", "editar la reseña de otro -> 403", es_problema(r, 403), r)
    check("RF-34", "otro jugador publica su reseña",
          http("POST", f"/api/videojuegos/{juego}/resenas", {"calificacion": 3, "comentario": "QA: normal"}, t3).estado == 201)
    r = http("GET", f"/api/videojuegos/{juego}/resenas?orden=calificacion")
    check("RF-35", "reseñas con promedio 4.0, ordenadas por calificación",
          r.estado == 200 and r.json["total"] == 2 and r.json["promedio"] == 4.0
          and [x["calificacion"] for x in r.json["resenas"]] == [5, 3], r)


# ----------------------------------------------------------------- principal

def main():
    global BASE
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--base", default=BASE)
    p.add_argument("--json", help="guardar los resultados en este archivo")
    args = p.parse_args()
    BASE = args.base.rstrip("/")

    ctx = {"run": dt.datetime.now().strftime("%m%d%H%M%S")}
    inicio = time.time()
    print(f"GameRest - pruebas de humo J-18 contra {BASE} (corrida QA-{ctx['run']})")

    pasos = [("Salud (MongoDB y Redis)", salud),
             ("Jugadores, login, logout y sesión", jugadores_y_sesion),
             ("Videojuegos", videojuegos),
             ("Equipos y solicitudes", equipos),
             ("Temporadas (solo lectura + validaciones)", temporadas),
             ("Partidas, métricas y estadísticas", partidas),
             ("Rankings en vivo", rankings),
             ("Partidas en curso", partidas_en_curso),
             ("Cola de emparejamiento", emparejamiento),
             ("Caché de reportes", cache_reportes),
             ("Reportes RF-41 a RF-49", reportes),
             ("Torneo QA (liga individual de 16)", torneo),
             ("Logros, comunidad y reseñas", logros_comunidad_resenas)]
    for n, (nombre, funcion) in enumerate(pasos):
        # Desde Videojuegos hace falta sesión; desde Equipos, además, el juego QA
        necesita = ([] if n < 2 else ["token"]) + ([] if n < 3 else ["juego"])
        faltan = [k for k in necesita if not ctx.get(k)]
        if faltan:
            seccion(nombre)
            check("ERROR", f"{nombre}: omitida, falta {faltan}", False)
            continue
        ejecutar(nombre, funcion, ctx)

    total = len(RESULTADOS)
    pasan = sum(1 for r in RESULTADOS if r[2])
    print("\n== Resumen por requisito")
    por_rf = {}
    for rf, _, ok, _ in RESULTADOS:
        a = por_rf.setdefault(rf, [0, 0])
        a[0 if ok else 1] += 1
    for rf in sorted(por_rf):
        ok, ko = por_rf[rf]
        print(f"  {rf:<6} {'PASS' if ko == 0 else 'FAIL'}  ({ok} ok, {ko} fallos)")
    print(f"\nTOTAL: {pasan}/{total} PASS, {total - pasan} FAIL  ({time.time() - inicio:.1f} s)  corrida QA-{ctx['run']}")
    if total - pasan:
        print("Fallos:")
        for rf, d, ok, det in RESULTADOS:
            if not ok:
                print(f"  - {rf} {d}: {det[:300]}")
    if args.json:
        with open(args.json, "w", encoding="utf-8") as f:
            json.dump({"corrida": ctx["run"], "base": BASE, "pasan": pasan, "total": total,
                       "resultados": [dict(rf=a, prueba=b, ok=c, detalle=d) for a, b, c, d in RESULTADOS]},
                      f, ensure_ascii=False, indent=2)
    return 0 if pasan == total else 1


if __name__ == "__main__":
    sys.exit(main())
