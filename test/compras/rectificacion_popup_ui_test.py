"""Prueba de DOM con jQuery/Liferay.Popup locales y respuestas HTTP simuladas.
Ejecutar python test/compras/rectificacion_popup_ui_test.py y abrir la URL indicada.
No usa la sesion del portal, la DB, Document Library ni SMTP.
"""
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
import json
import re

ROOT = Path(__file__).resolve().parents[2]
RUNTIME_JS = Path("C:/apache-tomcat-8.5.23/webapps/ROOT/html/js")
VISTAS = ROOT / "ext-web/docroot/html/portlet/compras/requerimientos/partials"
ACTIVOS = ["jquery/jquery.js", "jquery/ui.core.js", "jquery/ui.draggable.js", "jquery/ui.resizable.js", "jquery/ui.dialog.js", "liferay/popup.js"]


def script_jsp(nombre):
    s = (VISTAS / nombre).read_bytes().decode("latin1")
    s = re.search(r'<script type="text/javascript">([\s\S]*?)</script>', s).group(1)
    return s.replace("<portlet:namespace />", "t_")


def pagina():
    scripts = "".join('<script src="/legacy/' + nombre + '"></script>' for nombre in ACTIVOS)
    total = (VISTAS / "requerimiento_compra_total_presupuesto.jspf").read_bytes().decode("latin1")
    acciones = (VISTAS / "requerimiento_compra_acciones_componente.jsp").read_bytes().decode("latin1")
    inicio_menu = acciones.index('<span class="compras-menu-rectificar"')
    fin_menu = acciones.index('<% if (botoneraPuedeVerComparativa)', inicio_menu)
    menu = acciones[inicio_menu:fin_menu].replace("<portlet:namespace />", "t_")
    menu = re.sub(r"<%= .*?botoneraIdRequerimientoActual %>", "120", menu)
    menu = re.sub(r"<%= HtmlUtil.escape\(.*?\) %>", "/fragmento", menu)
    etiqueta_rp = re.compile(r'<%= guardarRpActual \? "([^"]+)" : "([^"]+)" %>')
    menu_guardar_rp = re.sub(r"<%.*?%>", "", etiqueta_rp.sub(r"\1", menu), flags=re.S)
    menu = re.sub(r"<%.*?%>", "", etiqueta_rp.sub(r"\2", menu), flags=re.S)
    inicio = acciones.index("function <portlet:namespace />enlazarCamposOfertaCompra(")
    fin = acciones.index("var <portlet:namespace />popupComparativaCompra", inicio)
    oferta = (total + acciones[inicio:fin]).replace("<portlet:namespace />", "t_")
    arranque = '<script>var Liferay={Util:{isArray:function(v){return Object.prototype.toString.call(v)==="[object Array]";}},zIndex:{ALERT:10000}};var t_enviandoOperacionCompra=false,t_operacionCompraIncierta=false;</script>'
    return ('<!doctype html><html><head><meta charset="utf-8"><title>Pruebas de rectificacion en la ficha</title>'
        '<style>body{font:13px Arial;margin:16px}.ui-dialog{background:#fff;border:1px solid #999;padding:12px}.ui-dialog-titlebar{padding:8px;background:#ddd}.ui-widget-overlay{position:absolute;top:0;left:0;background:#555;opacity:.4}.portlet-msg-error{color:#a00}.portlet-msg-success{color:#060}.lfr-table td{padding:5px}fieldset{margin:10px}</style>'
        + '<script>var menuRectificarPrueba=' + json.dumps(menu) + ';var menuGuardarRpPrueba=' + json.dumps(menu_guardar_rp) + ';</script>'
        + arranque + scripts + '<script>' + oferta + script_jsp("requerimiento_compra_rectificacion_scripts.jspf") + '</script>'
        + '<script>var pruebaProductoScript=' + json.dumps(script_jsp("requerimiento_compra_rectificar_renglon.jspf")) + ';</script>'
        + '<script src="/prueba.js"></script></head><body><h2>Prueba aislada: transporte de rectificaciones</h2>'
        '<p>jQuery 1.2.6 y Liferay.Popup reales. Servidor de negocio simulado. Sin cambios en QA.</p>'
        '<input type="button" value="Ejecutar pruebas" onclick="ejecutarPruebasRectificacion()"><pre id="resultado"></pre><div id="escenario"></div></body></html>').encode("utf-8")


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        ruta = self.path.split("?", 1)[0]
        if ruta == "/":
            cuerpo = pagina(); tipo = "text/html; charset=utf-8"
        elif ruta == "/prueba.js":
            cuerpo = (ROOT / "test/compras/rectificacion_popup_ui_test.js").read_bytes(); tipo = "text/javascript; charset=iso-8859-1"
        elif ruta.startswith("/legacy/") and ruta[8:] in ACTIVOS:
            cuerpo = (RUNTIME_JS / ruta[8:]).read_bytes(); tipo = "text/javascript; charset=iso-8859-1"
        else:
            self.send_error(404); return
        self.send_response(200); self.send_header("Content-Type", tipo); self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(cuerpo)));self.end_headers();self.wfile.write(cuerpo)


if __name__ == "__main__":
    print("PRUEBA_UI_RECTIFICACION http://127.0.0.1:8776/", flush=True)
    ThreadingHTTPServer(("127.0.0.1", 8776), Handler).serve_forever()
