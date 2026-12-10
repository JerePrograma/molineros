"""Dos ABM reservan una misma ficha. Ejecutar en una base local de prueba vacia."""
import argparse
import os
from pathlib import Path
import re
import subprocess
import time

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("database")
parser.add_argument("port", type=int)
parser.add_argument("psql")
args = parser.parse_args()
if not re.fullmatch(r"compras_orden_test_rubro_[a-z0-9_]+", args.database):
    parser.error("Indique una base sintetica compras_orden_test_rubro_... vacia.")
psql = [args.psql, "-XwqAt", "-h", "127.0.0.1", "-p", str(args.port), "-d", args.database,
        "-v", "ON_ERROR_STOP=1"]
here = Path(__file__).resolve().parent


def consultar(sql):
    return subprocess.check_output(psql + ["-c", sql], text=True, timeout=20).strip()


def esperar(sql, proceso):
    limite = time.monotonic() + 30
    while time.monotonic() < limite and proceso.poll() is None:
        if consultar(sql) == "t":
            return
        time.sleep(0.05)
    raise AssertionError("No se observo el punto de sincronizacion: " + sql)


def simultaneas(req, confirmar_primero):
    def operacion(usuario):
        return ("SELECT compras.registrar_excepcion_rubro_cotizacion(%d,7,'Especial','%s',2);\n"
                "SELECT compras.cotizacion_insertar_notificacion(%d,7,'PENDIENTE',NULL,'%s');\n"
                % (req, usuario, req, usuario))

    primero = subprocess.Popen(psql, stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True,
                               env=dict(os.environ, PGAPPNAME="excepcion_abm_primero"))
    segundo = None
    try:
        primero.stdin.write("BEGIN;\n" + operacion("primero"))
        primero.stdin.flush()
        esperar("SELECT EXISTS (SELECT 1 FROM pg_stat_activity WHERE datname=current_database() "
                "AND application_name='excepcion_abm_primero' AND state='idle in transaction' "
                "AND query LIKE 'SELECT compras.cotizacion_insertar_notificacion%')", primero)

        segundo = subprocess.Popen(psql, stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True,
                                   env=dict(os.environ, PGAPPNAME="excepcion_abm_segundo"))
        segundo.stdin.write("BEGIN;\n" + operacion("segundo") + "COMMIT;\n")
        segundo.stdin.flush()
        esperar("SELECT EXISTS (SELECT 1 FROM pg_stat_activity a JOIN pg_stat_activity b "
                "ON a.pid=ANY(pg_blocking_pids(b.pid)) WHERE a.datname=current_database() "
                "AND b.datname=current_database() AND a.application_name='excepcion_abm_primero' "
                "AND b.application_name='excepcion_abm_segundo')", segundo)
        salida_primero = primero.communicate("COMMIT;\n" if confirmar_primero else "ROLLBACK;\n", timeout=20)[0]
        salida_segundo = segundo.communicate(timeout=20)[0]
        assert primero.returncode == 0 and salida_primero.splitlines() == ["1", "1"], salida_primero
        assert segundo.returncode == 0 and salida_segundo.splitlines() == (
            ["0", "0"] if confirmar_primero else ["1", "1"]), salida_segundo
    finally:
        for proceso in (primero, segundo):
            if proceso is not None and proceso.poll() is None:
                proceso.kill()
                proceso.communicate()

    ganador = "primero" if confirmar_primero else "segundo"
    assert consultar("SELECT usuario FROM compras.requerimiento_excepcion_rubro "
                     "WHERE id_requerimiento=%d AND id_prestador=7" % req) == ganador
    assert consultar("SELECT alta_usr FROM compras.requerimiento_cotizacion_prestador "
                     "WHERE id_requerimiento=%d AND id_prestador=7 AND estado_envio='PENDIENTE' "
                     "AND intentos=0 AND fecha_envio IS NULL" % req) == ganador
    print("OK contencion verificada, excepcion y reserva unicas para", ganador)


if consultar("SELECT current_setting('server_version_num')") != "90605":
    raise RuntimeError("Se requiere el PostgreSQL 9.6.5 sintetico.")
if consultar("SELECT to_regnamespace('compras') IS NULL") != "t":
    raise RuntimeError("La base debe estar vacia.")
subprocess.run(psql + ["-f", str(here / "prestador_incorporado_test.sql")], check=True)
# Instalar la misma primitiva de reserva que invoca el ServiceImpl, sobre el esquema minimo.
origen = here.parents[1] / "docs/sql/compras/20261120_04_rp_notificaciones_funciones.sql"
funciones = origen.read_text(encoding="latin-1")
inicio = funciones.index("CREATE OR REPLACE FUNCTION compras.cotizacion_insertar_notificacion(")
fin = funciones.index("\n$$;", inicio) + len("\n$$;")
consultar(funciones[inicio:fin])
consultar("INSERT INTO compras.requerimiento VALUES (6,2,NULL),(7,2,NULL); "
          "INSERT INTO compras.requerimiento_detalle VALUES (6,7,NULL),(7,7,NULL)")
simultaneas(6, True)
simultaneas(7, False)
