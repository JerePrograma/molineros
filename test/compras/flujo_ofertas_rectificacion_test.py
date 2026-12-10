"""Ensayo de Compras en PostgreSQL 9.6.5 local, con bases nuevas y sin credenciales externas."""
import argparse
from datetime import datetime
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[2]
PG = Path(r"C:\Program Files (x86)\PostgreSQL\9.6\bin")


def ejecutar(argumentos, salida):
    resultado = subprocess.run([str(x) for x in argumentos], cwd=str(ROOT), capture_output=True)
    salida.write_bytes(resultado.stdout + resultado.stderr)
    if resultado.returncode:
        raise RuntimeError("Fallo %s. Ver %s" % (argumentos[0], salida))
    return resultado.stdout.decode("latin1").strip()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--puerto", required=True, type=int)
    args = parser.parse_args()
    if not 1024 <= args.puerto <= 65535:
        raise ValueError("Indique el puerto del PostgreSQL de prueba local.")
    sello = datetime.now().strftime("%Y%m%d%H%M%S")
    evidencia = ROOT / "tmp" / ("flujo_ofertas_" + sello)
    evidencia.mkdir()
    endpoint = ["-w", "-h", "127.0.0.1", "-p", str(args.puerto), "-U", "postgres"]
    version = ejecutar([PG / "psql.exe"] + endpoint + ["-X", "-At", "-c", "SHOW server_version_num"], evidencia / "version.log")
    if version != "90605":
        raise RuntimeError("La instancia de prueba debe ser PostgreSQL 9.6.5. Recibido: " + version)
    partes = []
    for archivo, nombre in [
        ("20261120_02_edicion_funciones.sql", "insertar_detalle_requerimiento"),
        ("20261120_05_comparativa_funciones.sql", "guardar_detalle_comparativa"),
        ("20261013_sector_nomenclador.sql", "validar_nomenclador_configurado"),
    ]:
        contenido = (ROOT / "docs/sql/compras" / archivo).read_text(encoding="latin1")
        inicio = re.search(r"CREATE OR REPLACE FUNCTION compras\." + nombre + r"\(", contenido)
        if not inicio:
            raise RuntimeError("No se encontro la dependencia real: " + nombre)
        cuerpo = contenido[inicio.start():]
        fin = re.search(r"\nCREATE (?:OR REPLACE )?FUNCTION ", cuerpo[1:])
        if fin:
            cuerpo = cuerpo[:fin.start() + 1]
        partes.append(cuerpo[:cuerpo.rfind(";") + 1])
    dependencias = evidencia / "funciones_renglon.sql"
    dependencias.write_bytes("\n\n".join(partes).encode("latin1"))
    for caso, archivo in [("renglones", "rectificacion_renglones_test.sql"), ("empresa", "cambio_empresa_rp_test.sql")]:
        base = "compras_test_adjudicado_flujo_" + caso + "_" + sello
        ejecutar([PG / "createdb.exe"] + endpoint + [base], evidencia / (caso + "_creacion.log"))
        ejecutar([PG / "psql.exe"] + endpoint + ["-X", "-d", base, "-v", "ON_ERROR_STOP=1", "-v",
            "funciones_renglon=" + dependencias.as_posix(), "-f", "test/compras/" + archivo], evidencia / (caso + ".log"))
        print("OK", caso, base)
    print("FLUJO_OFERTAS_SQL_OK", evidencia)


if __name__ == "__main__":
    main()
