"""Genera el instalador de Compras para abrir desde disco en pgAdmin o psql."""

import argparse
from pathlib import Path
from tempfile import TemporaryDirectory
from zipfile import ZIP_DEFLATED, ZipFile


INSTALADOR_PSQL = "20261120_instalar_funciones_compras.psql"
ARCHIVO_SQL = "20261120_instalar_funciones_compras.sql"


def cuerpo_migracion(ruta):
    lineas = ruta.read_text(encoding="iso-8859-1").strip().splitlines()
    # Los originales se pueden ejecutar por separado. El instalador
    # reemplaza exclusivamente sus transacciones exteriores por una comun.
    comienzo = next((i for i, linea in enumerate(lineas)
                     if linea.strip() and not linea.lstrip().startswith("--")), None)
    if comienzo is None or lineas[comienzo].strip() != "BEGIN;" or lineas[-1].strip() != "COMMIT;":
        raise ValueError("Se esperaba una migracion completa con BEGIN y COMMIT en " + ruta.name)
    return "\n".join(lineas[comienzo + 1:-1]).strip()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("destino", type=Path, help="Ruta del archivo .sql o .zip de salida")
    incremental = parser.add_mutually_exclusive_group()
    incremental.add_argument("--incremental-abm", action="store_true", help="Actualizar Compras sobre la base del 30/11")
    incremental.add_argument("--incremental-ordenes", action="store_true", help="Aplicar solo 08 a 11 sobre la base con 01 a 07")
    args = parser.parse_args()
    destino = args.destino
    if destino.suffix.lower() not in (".sql", ".zip"):
        parser.error("La salida debe ser un archivo .sql o .zip")

    directorio = Path(__file__).resolve().parent
    guia = (directorio / INSTALADOR_PSQL).read_text(encoding="iso-8859-1")
    nombres = [linea.split(maxsplit=1)[1] for linea in guia.splitlines() if linea.startswith("\\ir ")]
    nombre_sql = ARCHIVO_SQL
    if args.incremental_ordenes:
        inicio = nombres.index("20261120_08_reapertura_orden_compra.sql")
        fin = nombres.index("20261120_11_descripciones_productos_orden.sql")
        nombres = nombres[inicio:fin + 1]
        nombre_sql = "20261120_actualizar_ordenes_compra_08_a_11.sql"
        secciones = [
            "-- PostgreSQL 9.6.5. Actualizacion incremental de Ordenes de Compra: migraciones 08 a 11.",
            "-- Requiere la reapertura de RP del 19/11 y las migraciones 01 a 07 del 20/11 instaladas.",
            "-- La tabla compras.orden_compra ya debe estar renombrada y tener baja_fecha y baja_usr.",
        ]
    elif args.incremental_abm:
        inicio = nombres.index("20261203_comparativa_condiciones_no_informadas.sql")
        nombres = nombres[inicio:]
        nombre_sql = "20261204_actualizar_abm_compras.sql"
        secciones = [
            "-- PostgreSQL 9.6.5. Rectificacion de expedientes de Compras.",
            "-- Requiere el instalador de noviembre con reapertura de RP/OC y cantidades adjudicadas.",
        ]
    else:
        secciones = [
            "-- PostgreSQL 9.6.5. Base de negocio con la reapertura de RP del 19/11 instalada.",
            "-- Acepta las cuatro tablas de OC con nombres anteriores o ya renombradas a orden_compra*.",
        ]
    secciones.extend((
        "-- En una ventana nueva de pgAdmin, abrir este archivo desde disco y ejecutar completo.",
        "-- Comprobar al final la marca FIN FUNCIONES COMPRAS.",
        "BEGIN;",
        "SET LOCAL client_min_messages = warning;",
    ))
    for nombre in nombres:
        secciones.extend(("", "-- " + nombre, cuerpo_migracion(directorio / nombre)))
    secciones.extend(("", "COMMIT; -- FIN FUNCIONES COMPRAS", ""))
    contenido = "\n".join(secciones).encode("iso-8859-1")
    with TemporaryDirectory(dir=str(destino.parent)) as temporal:
        archivo = Path(temporal) / destino.name
        if destino.suffix.lower() == ".zip":
            with ZipFile(str(archivo), "w", compression=ZIP_DEFLATED) as paquete:
                paquete.writestr(nombre_sql, contenido)
        else:
            archivo.write_bytes(contenido)
        archivo.replace(destino)
    print(str(destino.resolve()))


if __name__ == "__main__":
    main()
