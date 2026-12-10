package ar.com.ospim.compras.requerimientos.service;

import ar.com.empresas.beans.Contacto;
import ar.com.ospim.afiliados.WebKeysAfiliados;
import ar.com.ospim.afiliados.beans.Afiliado;
import ar.com.ospim.afiliados.services.TelefonoServiceUtil;
import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.global.WebKeysGlobal;
import ar.com.ospim.global.beans.ContactoElectronico;
import ar.com.ospim.global.beans.Domicilio;
import ar.com.ospim.global.beans.Empresa;
import ar.com.ospim.global.beans.Plan;
import ar.com.ospim.global.beans.Telefono;
import ar.com.ospim.global.services.EmpresaServiceUtil;
import ar.com.ospim.liquidaciones.beans.Prestador;
import ar.com.ospim.liquidaciones.beans.PrestadorLugarAtencion;
import ar.com.ospim.liquidaciones.beans.TelefonoPrestador;
import ar.com.ospim.liquidaciones.beans.ContactoElectronicoPrestador;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.helper.ConciliacionOrdenExterna;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrden;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrdenSuministro;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativa;
import ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraOrdenHelper;
import java.util.Date;
import java.util.Map;
import java.util.HashMap;
import ar.com.ospim.util.ConnectionHelper;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class RequerimientoCompraOrdenServiceImpl {

    /** Enriquece la consulta con los padrones existentes, sin copiar sus datos a la OC. */
    public void completarDatosConsulta(RequerimientoCompraOrden orden,
            RequerimientoCompra requerimiento) throws Exception {
        if (orden == null || requerimiento == null
                || orden.getIdRequerimientoCompra() != requerimiento.getIdRequerimientoCompra()) {
            throw new IllegalArgumentException("No se pudo identificar el requerimiento de la Orden de Compra.");
        }
        if (!requerimiento.esSectorSinCotizacionPrestador()
                && requerimiento.tieneAfiliadoInformado()) {
            completarAfiliado(orden, requerimiento);
        }
        RequerimientoCompraPresupuesto origen = obtenerOrigenProveedor(orden);
        if (requerimiento.esSectorSinCotizacionPrestador()) {
            if (normalizar(origen.getEmpresaCuit()) != null
                    && normalizar(origen.getEmpresaSucursal()) != null) {
                Empresa empresa = buscarEmpresa(origen.getEmpresaCuit(), origen.getEmpresaSucursal());
                if (empresa != null && (!origen.getEmpresaCuit().trim().equals(normalizar(empresa.getCuit()))
                        || !origen.getEmpresaSucursal().trim().equals(normalizar(empresa.getSucursal())))) {
                    throw new IllegalArgumentException("La empresa consultada no coincide con la cotizacion de origen.");
                }
                completarEmpresa(orden, empresa);
            }
        } else if (origen.getIdPrestador() != null
                && origen.getIdPrestador().intValue() > 0) {
            Prestador prestador = buscarPrestador(origen.getIdPrestador().intValue());
            if (prestador != null && prestador.getId_prestador() != origen.getIdPrestador().intValue()) {
                throw new IllegalArgumentException("El prestador consultado no coincide con la cotizacion de origen.");
            }
            completarPrestador(orden, prestador);
        }
    }

    private void completarAfiliado(RequerimientoCompraOrden orden,
            RequerimientoCompra r) throws Exception {
        Afiliado afiliado = buscarAfiliado(r.getAfiliadoCuilTitular(), r.getAfiliadoInt().intValue());
        validarIdentidadAfiliado(afiliado, r.getAfiliadoCuilTitular(), r.getAfiliadoInt().intValue());
        if (afiliado == null) {
            return;
        }
        if (normalizar(afiliado.getNombrePlan()) != null) {
            orden.setPlan(afiliado.getNombrePlan().trim());
        }
        if (afiliado.getId_ospim() > 0) {
            r.setAfiliadoIdOspim(afiliado.getId_ospim());
        }
        if (normalizar(afiliado.getNombre()) != null) {
            r.setAfiliadoNombre(afiliado.getNombre());
        }
        if (normalizar(afiliado.getApellido()) != null) {
            r.setAfiliadoApellido(afiliado.getApellido());
        }
        if (normalizar(afiliado.getNombre()) != null || normalizar(afiliado.getApellido()) != null) {
            r.setAfiliadoNombreApellido(null);
        }
        if (normalizar(afiliado.getDocumento_tipo()) != null) {
            r.setAfiliadoDocumentoTipo(afiliado.getDocumento_tipo());
        }
        if (normalizar(afiliado.getDocu_numero()) != null) {
            r.setAfiliadoDocumentoNro(afiliado.getDocu_numero());
        }
        if (normalizar(afiliado.getDocumento_tipo()) != null || normalizar(afiliado.getDocu_numero()) != null) {
            r.setAfiliadoDocumento(null);
        }
        String email = normalizar(afiliado.getEmail());
        if (email == null && r.getAfiliadoInt().intValue() != 0) {
            Afiliado titular = buscarAfiliadoOpcional(r.getAfiliadoCuilTitular(), 0);
            validarIdentidadAfiliado(titular, r.getAfiliadoCuilTitular(), 0);
            email = titular != null ? normalizar(titular.getEmail()) : null;
        }
        if (email != null) {
            r.setAfiliadoEmail(email);
        }
        Domicilio domicilio = primerDomicilioVigente(buscarDomicilios(
                r.getAfiliadoCuilTitular(), r.getAfiliadoInt().intValue()));
        if (domicilio == null && r.getAfiliadoInt().intValue() != 0) {
            domicilio = primerDomicilioVigente(buscarDomicilios(r.getAfiliadoCuilTitular(), 0));
        }
        if (domicilio != null) {
            if (normalizar(direccion(domicilio)) != null) {
                r.setAfiliadoDireccion(direccion(domicilio));
            }
            if (normalizar(domicilio.getLocalidadAsString()) != null) {
                r.setAfiliadoLocalidad(domicilio.getLocalidadAsString());
            }
            if (normalizar(domicilio.getProvinciaAsString()) != null) {
                r.setAfiliadoProvincia(domicilio.getProvinciaAsString());
            }
            if (normalizar(domicilio.getTelefono()) != null) {
                r.setAfiliadoTelefono(unir(domicilio.getCod_area_telefono(), domicilio.getTelefono()));
            }
            if (normalizar(domicilio.getCelular()) != null) {
                r.setAfiliadoCelular(unir(domicilio.getCod_area_celular(), domicilio.getCelular()));
            }
        }
        int parentesco = afiliado.getId_parentesco();
        int inteTelefono = parentesco == WebKeysAfiliados.PARENTESCO_DEFAULT
                || parentesco == WebKeysAfiliados.CONYUGE_DEFAULT
                || parentesco == WebKeysAfiliados.CONCUBINO_DEFAULT
                ? r.getAfiliadoInt().intValue() : 0;
        Set<String> numeros = new LinkedHashSet<String>();
        agregarTelefonos(numeros, buscarTelefonos(r.getAfiliadoCuilTitular(), inteTelefono));
        if (numeros.isEmpty() && inteTelefono != 0) {
            agregarTelefonos(numeros, buscarTelefonos(r.getAfiliadoCuilTitular(), 0));
        }
        if (!numeros.isEmpty()) {
            r.setAfiliadoTelefono(listar(numeros));
        }
    }

    private void validarIdentidadAfiliado(Afiliado afiliado, String cuilTitular, int inte) {
        if (afiliado != null && (!cuilTitular.trim().equals(normalizar(afiliado.getCuil_titular()))
                || afiliado.getInte() != inte)) {
            throw new IllegalArgumentException("El afiliado consultado no coincide con el requerimiento.");
        }
    }

    private Domicilio primerDomicilioVigente(List<Domicilio> domicilios) {
        if (domicilios != null) {
            for (Domicilio domicilio : domicilios) {
                if (domicilio != null && domicilio.getBaja_fecha() == null) {
                    return domicilio;
                }
            }
        }
        return null;
    }

    protected Afiliado buscarAfiliado(String cuilTitular, int inte) throws Exception {
        return buscarAfiliadoOpcional(cuilTitular, inte);
    }

    protected Afiliado buscarAfiliadoOpcional(String cuilTitular, int inte) throws Exception {
        Connection con = null;
        CallableStatement stmt = null;
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareCall("{call buscar_afiliados_componente(?,?,?,?,?,?,?,?,?,?,?)}");
            stmt.setString(1, cuilTitular);
            stmt.setInt(2, inte);
            stmt.setNull(3, Types.VARCHAR);
            stmt.setNull(4, Types.VARCHAR);
            stmt.setNull(5, Types.INTEGER);
            stmt.setNull(6, Types.VARCHAR);
            stmt.setNull(7, Types.VARCHAR);
            // BusquedaAfiliadoServiceUtil convierte O.S.P.I.M. al indice SQL 0.
            stmt.setInt(8, WebKeysGlobal.ENTIDADES_UOMA_INDICES[0]);
            stmt.setNull(9, Types.INTEGER);
            stmt.setNull(10, Types.INTEGER);
            stmt.setNull(11, Types.INTEGER);
            ResultSet rs = stmt.executeQuery();
            try {
                if (!rs.next()) {
                    return null;
                }
                Afiliado afiliado = new Afiliado();
                afiliado.setCuil_titular(rs.getString("cuil"));
                afiliado.setInte(rs.getInt("inte"));
                afiliado.setId_parentesco(rs.getInt("id_parentesco_sss"));
                afiliado.setId_ospim(rs.getInt("id_ospim"));
                afiliado.setNombre(rs.getString("nombre"));
                afiliado.setApellido(rs.getString("apellido"));
                afiliado.setDocumento_tipo(rs.getString("tdoc"));
                afiliado.setDocu_numero(rs.getString("documento"));
                afiliado.setUltimo_plan(new Plan(rs.getInt("id_plan"), rs.getString("nombre_plan")));
                afiliado.setEmail(rs.getString("email"));
                validarIdentidadAfiliado(afiliado, cuilTitular, inte);
                if (rs.next()) {
                    throw new IllegalArgumentException("La consulta del afiliado de la Orden de Compra no es unica.");
                }
                return afiliado;
            } finally {
                rs.close();
            }
        } finally {
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    protected List<Domicilio> buscarDomicilios(String cuilTitular, int inte) throws Exception {
        Connection con = null;
        CallableStatement stmt = null;
        List<Domicilio> domicilios = new ArrayList<Domicilio>();
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareCall("{call busca_afiliado_domicilio(?,?)}");
            stmt.setString(1, cuilTitular);
            stmt.setInt(2, inte);
            ResultSet rs = stmt.executeQuery();
            try {
                while (rs.next()) {
                    domicilios.add(Domicilio.getMapping(rs, "afidom_"));
                }
            } finally {
                rs.close();
            }
            return domicilios;
        } finally {
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    protected List<Telefono> buscarTelefonos(String cuilTitular, int inte) throws Exception {
        return TelefonoServiceUtil.getTelefonos(cuilTitular, inte);
    }

    protected Prestador buscarPrestador(int idPrestador) throws Exception {
        Connection con = null;
        CallableStatement stmt = null;
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareCall("{call buscar_prestador_by_id(?)}");
            stmt.setInt(1, idPrestador);
            ResultSet rs = stmt.executeQuery();
            Prestador prestador = null;
            try {
                if (rs.next()) {
                    prestador = new Prestador(rs.getInt("prs__id_prestador"));
                    prestador.setContacto(rs.getString("prs__contacto"));
                    if (prestador.getId_prestador() != idPrestador || rs.next()) {
                        throw new IllegalArgumentException("La consulta del prestador de origen no es unica o no coincide.");
                    }
                }
            } finally {
                rs.close();
            }
            if (prestador != null) {
                List<PrestadorLugarAtencion> lugares = buscarLugaresPrestador(con, idPrestador);
                for (PrestadorLugarAtencion lugar : lugares) {
                    if (lugar.getId_prestador() != idPrestador) {
                        throw new IllegalArgumentException("El lugar de atencion no pertenece al prestador de origen.");
                    }
                    if (lugar.getBajaFecha() == null) {
                        lugar.setTelefonos(buscarTelefonosPrestador(con, idPrestador, lugar.getId_domicilio()));
                        lugar.setContactosElectronicos(buscarContactosPrestador(con, idPrestador, lugar.getId_domicilio()));
                    }
                }
                prestador.setLugaresAtencion(lugares);
            }
            return prestador;
        } finally {
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    private List<PrestadorLugarAtencion> buscarLugaresPrestador(Connection con, int idPrestador)
            throws SQLException {
        CallableStatement stmt = con.prepareCall("{call buscar_lugares_atencion_del_prestador_by_id(?)}");
        try {
            stmt.setInt(1, idPrestador);
            ResultSet rs = stmt.executeQuery();
            try {
                List<PrestadorLugarAtencion> lugares = new ArrayList<PrestadorLugarAtencion>();
                while (rs.next()) {
                    lugares.add(PrestadorLugarAtencion.getMappingConDomicilio("pla_", rs));
                }
                return lugares;
            } finally {
                rs.close();
            }
        } finally {
            stmt.close();
        }
    }

    private List<TelefonoPrestador> buscarTelefonosPrestador(Connection con, int idPrestador,
            int idDomicilio) throws SQLException {
        CallableStatement stmt = con.prepareCall("{call buscar_telefonos_prestador(?,?)}");
        try {
            stmt.setInt(1, idPrestador);
            stmt.setInt(2, idDomicilio);
            ResultSet rs = stmt.executeQuery();
            try {
                List<TelefonoPrestador> telefonos = new ArrayList<TelefonoPrestador>();
                while (rs.next()) {
                    telefonos.add(TelefonoPrestador.getMapping(rs));
                }
                return telefonos;
            } finally {
                rs.close();
            }
        } finally {
            stmt.close();
        }
    }

    private List<ContactoElectronicoPrestador> buscarContactosPrestador(Connection con,
            int idPrestador, int idDomicilio) throws SQLException {
        CallableStatement stmt = con.prepareCall("{call buscar_contactos_prestador(?,?)}");
        try {
            stmt.setInt(1, idPrestador);
            stmt.setInt(2, idDomicilio);
            ResultSet rs = stmt.executeQuery();
            try {
                List<ContactoElectronicoPrestador> contactos = new ArrayList<ContactoElectronicoPrestador>();
                while (rs.next()) {
                    contactos.add(ContactoElectronicoPrestador.getMapping(rs));
                }
                return contactos;
            } finally {
                rs.close();
            }
        } finally {
            stmt.close();
        }
    }

    protected Empresa buscarEmpresa(String cuit, String sucursal) throws Exception {
        Connection con = null;
        CallableStatement stmt = null;
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareCall("{call informacion_afip.buscar_datos_empresa(?,?)}");
            stmt.setString(1, cuit);
            stmt.setString(2, sucursal);
            ResultSet rs = stmt.executeQuery();
            Empresa empresa = null;
            try {
                if (rs.next()) {
                    empresa = new Empresa();
                    empresa.setCuit(rs.getString("cuit"));
                    empresa.setSucursal(rs.getString("sucursal"));
                    empresa.setContacto(rs.getString("contacto"));
                    if (!cuit.trim().equals(normalizar(empresa.getCuit()))
                            || !sucursal.trim().equals(normalizar(empresa.getSucursal())) || rs.next()) {
                        throw new IllegalArgumentException("La consulta de la empresa de origen no es unica o no coincide.");
                    }
                }
            } finally {
                rs.close();
            }
            if (empresa != null) {
                empresa.setDomicilios(EmpresaServiceUtil.getInstance().buscaDomicilios(cuit, sucursal, con, stmt));
                List<Contacto> contactos = new ArrayList<Contacto>();
                EmpresaServiceUtil.getInstance().agregarTelefonos(cuit, sucursal, contactos, con, stmt);
                EmpresaServiceUtil.getInstance().agregarContactosE(cuit, sucursal, contactos, con, stmt);
                empresa.setContactos(contactos);
            }
            return empresa;
        } finally {
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    protected RequerimientoCompraPresupuesto obtenerOrigenProveedor(RequerimientoCompraOrden orden)
            throws Exception {
        Connection con = null;
        PreparedStatement stmt = null;
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareCall(orden.getIdOrdenCompra() > 0
                    ? "{call compras.orden_proveedor_emitida(?,?)}"
                    : "{call compras.orden_proveedor_presupuesto(?,?)}");
            stmt.setInt(1, orden.getIdOrdenCompra() > 0 ? orden.getIdOrdenCompra()
                    : new RequerimientoCompraOrdenHelper().obtenerPresupuestoOrigenConsulta(orden.getIdRequerimientoCompra()));
            stmt.setInt(2, orden.getIdRequerimientoCompra());
            ResultSet rs = stmt.executeQuery();
            try {
                if (!rs.next()) {
                    throw new IllegalArgumentException("No se pudo obtener la cotizacion de origen de la Orden de Compra.");
                }
                RequerimientoCompraPresupuesto origen = new RequerimientoCompraPresupuesto();
                int idPrestador = rs.getInt("id_prestador");
                origen.setIdPrestador(rs.wasNull() ? null : Integer.valueOf(idPrestador));
                origen.setEmpresaCuit(rs.getString("empresa_cuit"));
                origen.setEmpresaSucursal(rs.getString("empresa_sucursal"));
                if (rs.next()) {
                    throw new IllegalArgumentException("La cotizacion de origen de la Orden de Compra no es unica.");
                }
                return origen;
            } finally {
                rs.close();
            }
        } finally {
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    private void completarPrestador(RequerimientoCompraOrden orden, Prestador prestador) {
        if (prestador == null) {
            return;
        }
        Set<String> domicilios = new LinkedHashSet<String>();
        Set<String> telefonos = new LinkedHashSet<String>();
        Set<String> correos = new LinkedHashSet<String>();
        agregar(domicilios, direccionCompleta(prestador.getDomicilio()));
        agregarTelefonos(telefonos, prestador.getTelefonos());
        agregarCorreos(correos, prestador.getContactosElectronicos());
        List<PrestadorLugarAtencion> lugares = prestador.getLugaresAtencion();
        if (lugares != null) {
            for (PrestadorLugarAtencion lugar : lugares) {
                if (lugar != null && lugar.getBajaFecha() == null) {
                    String etiqueta = normalizar(lugar.getNombre());
                    agregar(domicilios, etiquetar(etiqueta, direccionCompleta(lugar.getDomicilio())));
                    if (lugar.getTelefonos() != null) {
                        for (Telefono telefono : lugar.getTelefonos()) {
                            agregar(telefonos, telefono(telefono));
                        }
                    }
                    if (lugar.getContactosElectronicos() != null) {
                        for (ContactoElectronico contacto : lugar.getContactosElectronicos()) {
                            if (contacto != null && contacto.getBajaFecha() == null
                                    && ContactoElectronico.Tipo.EMAIL.equals(contacto.getTipo())) {
                                agregar(correos, contacto.getContacto());
                            }
                        }
                    }
                }
            }
        }
        if (normalizar(prestador.getContacto()) != null) {
            orden.setProveedorContacto(prestador.getContacto().trim());
        }
        aplicarContactosProveedor(orden, domicilios, telefonos, correos);
    }

    private void completarEmpresa(RequerimientoCompraOrden orden, Empresa empresa) {
        if (empresa == null) {
            return;
        }
        Set<String> domicilios = new LinkedHashSet<String>();
        Set<String> telefonos = new LinkedHashSet<String>();
        Set<String> correos = new LinkedHashSet<String>();
        Set<String> personas = new LinkedHashSet<String>();
        agregar(personas, empresa.getContacto());
        if (empresa.getDomicilios() != null) {
            for (Domicilio domicilio : empresa.getDomicilios()) {
                if (domicilio != null && domicilio.getBaja_fecha() == null) {
                    agregar(domicilios, etiquetar(domicilio.getDomi_tipo(), direccionCompleta(domicilio)));
                }
            }
        }
        if (empresa.getContactos() != null) {
            for (Contacto contacto : empresa.getContactos()) {
                if (contacto != null && contacto.getBajaFecha() == null
                        && (contacto.getTelefono() == null || contacto.getTelefono().getBajaFecha() == null)
                        && (contacto.getContacto() == null || contacto.getContacto().getBajaFecha() == null)) {
                    String persona = unir(contacto.getNombreApe(), contacto.getCargo());
                    agregar(personas, persona);
                    agregar(telefonos, telefono(contacto.getTelefono()));
                    ContactoElectronico correo = contacto.getContacto();
                    if (correo != null && correo.getBajaFecha() == null
                            && ContactoElectronico.Tipo.EMAIL.equals(correo.getTipo())) {
                        agregar(correos, correo.getContacto());
                    }
                }
            }
        }
        if (!personas.isEmpty()) {
            orden.setProveedorContacto(listar(personas));
        }
        aplicarContactosProveedor(orden, domicilios, telefonos, correos);
    }

    private void aplicarContactosProveedor(RequerimientoCompraOrden orden, Set<String> domicilios,
            Set<String> telefonos, Set<String> correos) {
        if (!domicilios.isEmpty()) {
            orden.setProveedorDomicilio(listar(domicilios));
        }
        if (!telefonos.isEmpty()) {
            orden.setProveedorTelefono(listar(telefonos));
        }
        if (!correos.isEmpty()) {
            orden.setProveedorEmail(listar(correos));
        }
    }

    private void agregarTelefonos(Set<String> destino, List<Telefono> telefonos) {
        if (telefonos != null) {
            for (Telefono telefono : telefonos) {
                agregar(destino, telefono(telefono));
            }
        }
    }

    private void agregarCorreos(Set<String> destino, List<ContactoElectronico> contactos) {
        if (contactos != null) {
            for (ContactoElectronico contacto : contactos) {
                if (contacto != null && contacto.getBajaFecha() == null
                        && ContactoElectronico.Tipo.EMAIL.equals(contacto.getTipo())) {
                    agregar(destino, contacto.getContacto());
                }
            }
        }
    }

    private String direccion(Domicilio domicilio) {
        if (domicilio == null) {
            return null;
        }
        String texto = unir(domicilio.getCalle(), domicilio.getNumero());
        texto = unir(texto, prefijar("Piso", domicilio.getPiso()));
        texto = unir(texto, prefijar("Dto.", domicilio.getDepto()));
        texto = unir(texto, prefijar("Of.", domicilio.getOficina()));
        return unir(texto, domicilio.getPostal_codi());
    }

    private String direccionCompleta(Domicilio domicilio) {
        return domicilio == null || domicilio.getBaja_fecha() != null ? null : unir(unir(direccion(domicilio),
                domicilio.getLocalidadAsString()), domicilio.getProvinciaAsString());
    }

    private String telefono(Telefono telefono) {
        return telefono == null || telefono.getBajaFecha() != null
                || normalizar(telefono.getNumero()) == null ? null
                : unir(unir(unir(telefono.getCodigoPais(), telefono.getCodigoArea()),
                        telefono.getNumero()), prefijar("Int.", telefono.getExtension()));
    }

    private String normalizar(String texto) {
        String valor = WebKeysCompras.trimToNull(texto);
        return valor != null && !"null".equalsIgnoreCase(valor) ? valor : null;
    }

    private String unir(String izquierda, String derecha) {
        String a = normalizar(izquierda);
        String b = normalizar(derecha);
        return a == null ? b : b == null ? a : a + " " + b;
    }

    private String prefijar(String prefijo, String valor) {
        return normalizar(valor) == null ? null : prefijo + " " + valor.trim();
    }

    private String etiquetar(String etiqueta, String valor) {
        return normalizar(valor) == null ? null : normalizar(etiqueta) == null
                ? valor.trim() : etiqueta.trim() + ": " + valor.trim();
    }

    private void agregar(Set<String> destino, String valor) {
        if (normalizar(valor) != null) {
            destino.add(valor.trim());
        }
    }

    private String listar(Set<String> valores) {
        StringBuilder texto = new StringBuilder();
        for (String valor : valores) {
            if (texto.length() > 0) {
                texto.append(" / ");
            }
            texto.append(valor);
        }
        return normalizar(texto.toString());
    }

    /** Referencia: Liquidaciones BuscarOrdenesPagoOspimAction y OrdenPagoServiceImpl. */
    public List<RequerimientoCompraOrden> buscarEmitidas(Integer idOrdenCompra,
            Date fechaAltaDesde, Date fechaAltaHasta, Integer idSector,
            int estadoOrdenCompra, int inicio, int cantidad) throws Exception {
        return buscarEmitidas(idOrdenCompra, fechaAltaDesde, fechaAltaHasta, idSector,
                estadoOrdenCompra, inicio, cantidad, null);
    }

    public List<RequerimientoCompraOrden> buscarEmitidas(Integer idOrdenCompra,
            Date fechaAltaDesde, Date fechaAltaHasta, Integer idSector,
            int estadoOrdenCompra, int inicio, int cantidad, Integer idReclamoPrestacional) throws Exception {
        List<RequerimientoCompraOrden> ordenes = new ArrayList<RequerimientoCompraOrden>();
        Connection con = null;
        PreparedStatement stmt = null;
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareCall(idReclamoPrestacional == null
                    ? "{call compras.buscar_ordenes_emitidas(?,?,?,?,?,?,?)}"
                    : "{call compras.buscar_ordenes_emitidas(?,?,?,?,?,?,?,?)}");
            stmt.setInt(1, estadoOrdenCompra);
            stmt.setObject(2, idOrdenCompra, Types.INTEGER);
            stmt.setDate(3, fechaAltaDesde == null ? null : new java.sql.Date(fechaAltaDesde.getTime()));
            stmt.setDate(4, fechaAltaHasta == null ? null : new java.sql.Date(fechaAltaHasta.getTime()));
            stmt.setObject(5, idSector, Types.INTEGER);
            stmt.setInt(6, cantidad);
            stmt.setInt(7, inicio);
            if (idReclamoPrestacional != null) {
                stmt.setInt(8, idReclamoPrestacional.intValue());
            }
            ResultSet rs = stmt.executeQuery();
            try {
                while (rs.next()) {
                    RequerimientoCompraOrden orden = new RequerimientoCompraOrden();
                    orden.setIdOrdenCompra(rs.getInt("id_orden_compra"));
                    orden.setIdRequerimientoCompra(rs.getInt("id_requerimiento"));
                    orden.setAltaFecha(rs.getTimestamp("alta_fecha"));
                    orden.setIdReclamoPrestacional(rs.getInt("id_reclamo_prestacional"));
                    if (rs.getInt("tipo_documento") == RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_COTIZACION_EMPRESA) {
                        boolean identificada = normalizar(rs.getString("empresa_cuit")) != null
                                && normalizar(rs.getString("empresa_sucursal")) != null;
                        orden.setProveedor(identificada
                                ? (rs.getString("empresa_cuit_actual") != null
                                    ? rs.getString("empresa_razon_actual") : "[EMPRESA NO RESUELTA]")
                                : rs.getString("descripcion_empresa"));
                        orden.setProveedorCuit(identificada ? rs.getString("empresa_cuit_actual") : rs.getString("empresa_cuit"));
                    } else {
                        orden.setProveedor(rs.getObject("prestador_id_actual") != null
                                ? rs.getString("prestador_descripcion_actual") : "[PROVEEDOR NO RESUELTO]");
                        orden.setProveedorCuit(rs.getString("prestador_cuit_actual"));
                    }
                    if (orden.getProveedorCuit() == null) {
                        orden.setProveedorCuit("");
                    }
                    RequerimientoCompra requerimiento = RequerimientoCompra.paraMapeo();
                    requerimiento.setIdRequerimientoCompra(orden.getIdRequerimientoCompra());
                    requerimiento.setEstado(estadoOrdenCompra);
                    requerimiento.setSectorId(Integer.valueOf(rs.getInt("id_sector")));
                    requerimiento.setSectorDescripcion(rs.getString("sector_descripcion"));
                    requerimiento.setAfiliadoCuilTitular(rs.getString("afiliado_cuil_titular"));
                    int integrante = rs.getInt("afiliado_int");
                    requerimiento.setAfiliadoInt(rs.wasNull() ? null : Integer.valueOf(integrante));
                    requerimiento.setAfiliadoNombre(rs.getString("afiliado_nombre"));
                    requerimiento.setAfiliadoApellido(rs.getString("afiliado_apellido"));
                    requerimiento.setAfiliadoNombreApellido(rs.getString("afiliado_no_resuelto"));
                    orden.setRequerimiento(requerimiento);
                    ordenes.add(orden);
                }
            } finally {
                rs.close();
            }
        } finally {
            ConnectionHelper.cerrar(stmt, con);
        }
        return ordenes;
    }

    public RequerimientoCompraOrdenSuministro obtenerSuministro(int idOrdenCompra)
            throws Exception {
        Connection con = null;
        try {
            con = ConnectionHelper.getConnection();
            return obtenerSuministro(con, idOrdenCompra);
        } finally {
            ConnectionHelper.cerrar(con);
        }
    }

    private RequerimientoCompraOrdenSuministro obtenerSuministro(Connection con,
            int idOrdenCompra) throws Exception {
        PreparedStatement stmt = con.prepareCall("{call compras.orden_suministro(?)}");
        try {
            stmt.setInt(1, idOrdenCompra);
            ResultSet rs = stmt.executeQuery();
            try {
                if (!rs.next()) return null;
                RequerimientoCompraOrdenSuministro datos = new RequerimientoCompraOrdenSuministro();
                datos.setIdOrdenCompra(rs.getInt("id_orden_compra"));
                datos.setFechaContacto(rs.getDate("fecha_contacto"));
                datos.setPersonaContactada(rs.getString("persona_contactada"));
                datos.setMedioContacto(rs.getString("medio_contacto"));
                datos.setDetalle(rs.getString("detalle"));
                datos.setRespuesta1(rs.getString("respuesta_1"));
                datos.setRespuesta2(rs.getString("respuesta_2"));
                datos.setRespuesta3(rs.getString("respuesta_3"));
                datos.setRespuesta4(rs.getString("respuesta_4"));
                datos.setRespuesta5(rs.getString("respuesta_5"));
                datos.setRecepcionSuministro(rs.getString("recepcion_suministro"));
                datos.setSatisfaccionEntrega(rs.getString("satisfaccion_entrega"));
                datos.setAltaFecha(rs.getTimestamp("alta_fecha"));
                datos.setAltaUsr(rs.getString("alta_usr"));
                datos.setModiFecha(rs.getTimestamp("modi_fecha"));
                datos.setModiUsr(rs.getString("modi_usr"));
                datos.setVersionEdicion(rs.getInt("version_edicion"));
                return datos;
            } finally { rs.close(); }
        } finally { stmt.close(); }
    }

    public Map<Integer, String> obtenerDescripcionesOrden(int idRequerimiento) throws Exception {
        Connection con = ConnectionHelper.getConnection();
        try {
            return obtenerDescripcionesOrden(con, idRequerimiento, null);
        } finally {
            ConnectionHelper.cerrar(con);
        }
    }

    static Map<Integer, String> obtenerDescripcionesOrden(Connection con, int idRequerimiento,
            Integer idOrden) throws SQLException {
        PreparedStatement stmt = con.prepareCall("{call compras.orden_descripciones_prestaciones(?,?)}");
        try {
            stmt.setInt(1, idRequerimiento);
            if (idOrden == null) stmt.setNull(2, Types.INTEGER);
            else stmt.setInt(2, idOrden.intValue());
            ResultSet rs = stmt.executeQuery();
            try {
                Map<Integer, String> descripciones = new HashMap<Integer, String>();
                while (rs.next()) {
                    String descripcion = WebKeysCompras.trimToNull(rs.getString("descripcion"));
                    if (descripcion != null) {
                        descripciones.put(Integer.valueOf(rs.getInt("id_detalle")), descripcion);
                    }
                }
                return descripciones;
            } finally { rs.close(); }
        } finally { stmt.close(); }
    }

    static int actualizarDescripcionOrden(Connection con, int idOrden, int idDetalle,
            String descripcion, String usuario) throws SQLException {
        PreparedStatement stmt = con.prepareCall("{call compras.actualizar_descripcion_prestacion_orden(?,?,?,?)}");
        try {
            stmt.setInt(1, idOrden);
            stmt.setInt(2, idDetalle);
            stmt.setString(3, descripcion);
            stmt.setString(4, usuario);
            return FuncionesComprasJdbc.leerFilasAfectadas(stmt);
        } catch (SQLException e) {
            if ("22001".equals(e.getSQLState())) {
                throw new IllegalArgumentException("La descripcion de la prestacion " + idDetalle
                        + " supera la longitud admitida. Acorte el texto.", e);
            }
            throw e;
        } finally { stmt.close(); }
    }

    public RequerimientoCompraOrden obtenerPorRequerimiento(int idRequerimiento)
            throws Exception {
        Connection con = null;
        try {
            con = ConnectionHelper.getConnection();
            return obtenerPorRequerimiento(con, idRequerimiento);
        } finally {
            ConnectionHelper.cerrar(con);
        }
    }

    private RequerimientoCompraOrden obtenerPorRequerimiento(Connection con,
            int idRequerimiento) throws Exception {
        PreparedStatement stmt = con.prepareCall("{call compras.orden_por_requerimiento(?,?)}");
        RequerimientoCompraOrden orden = null;
        try {
            stmt.setInt(1, idRequerimiento);
            stmt.setInt(2, RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_PRESUPUESTO);
            ResultSet rs = stmt.executeQuery();
            try {
                if (rs.next()) {
                    orden = new RequerimientoCompraOrden();
                    orden.setIdOrdenCompra(rs.getInt("id_orden_compra"));
                    orden.setIdRequerimientoCompra(rs.getInt("id_requerimiento"));
                    orden.setAltaFecha(rs.getTimestamp("alta_fecha"));
                    orden.setAltaUsr(rs.getString("alta_usr"));
                    orden.setModiFecha(rs.getTimestamp("modi_fecha"));
                    orden.setModiUsr(rs.getString("modi_usr"));
                    orden.setVersionEdicion(rs.getInt("version_edicion"));
                    orden.setFechaEmision(rs.getDate("fecha_emision"));
                    orden.setFechaEstimadaEntrega(rs.getDate("fecha_estimada_entrega"));
                    if (rs.getInt("tipo_documento") == RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_COTIZACION_EMPRESA) {
                        boolean identificada = normalizar(rs.getString("empresa_cuit")) != null
                                && normalizar(rs.getString("empresa_sucursal")) != null;
                        orden.setProveedor(identificada
                                ? (rs.getString("empresa_cuit_actual") != null
                                    ? rs.getString("empresa_razon_actual") : "[EMPRESA NO RESUELTA]")
                                : rs.getString("descripcion_empresa"));
                        orden.setProveedorCuit(identificada ? rs.getString("empresa_cuit_actual") : rs.getString("empresa_cuit"));
                    } else {
                        orden.setProveedor(rs.getObject("prestador_id_actual") != null
                                ? rs.getString("prestador_descripcion_actual") : "[PROVEEDOR NO RESUELTO]");
                        orden.setProveedorCuit(rs.getString("prestador_cuit_actual"));
                    }
                    if (orden.getProveedorCuit() == null) {
                        orden.setProveedorCuit("");
                    }
                    orden.setCondicion(rs.getString("condicion"));
                    orden.setFormaPago(rs.getString("forma_pago"));
                    orden.setPlazoPago(rs.getString("plazo_pago"));
                    orden.setEntrega(rs.getString("entrega"));
                    orden.setPlazoEntregaComparativa(rs.getString("plazo_entrega"));
                    orden.setObservaciones(rs.getString("observaciones"));
                    orden.setConfeccionadoPor(rs.getString("alta_usr"));
                    orden.setSolicitante(rs.getString("solicitante"));
                    orden.setIdReclamoPrestacional(rs.getInt("id_reclamo_prestacional"));
                    orden.setIva(rs.getBigDecimal("iva"));
                    orden.setIibb(rs.getBigDecimal("iibb"));
                }
            } finally {
                rs.close();
            }
        } finally {
            stmt.close();
        }
        if (orden == null) {
            return null;
        }
        stmt = con.prepareCall("{call compras.orden_fechas_documento(?,?)}");
        try {
            stmt.setInt(1, idRequerimiento);
            stmt.setInt(2, RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_ORDEN_MEDICA);
            ResultSet rs = stmt.executeQuery();
            try {
                java.sql.Date fecha = null;
                boolean distintas = false;
                while (rs.next()) {
                    java.sql.Date actual = rs.getDate("fecha_documento");
                    if (actual != null) {
                        if (fecha != null && !fecha.equals(actual)) {
                            distintas = true;
                        }
                        fecha = actual;
                    }
                }
                orden.setFechaOrdenMedica(distintas ? null : fecha);
            } finally {
                rs.close();
            }
        } finally {
            stmt.close();
        }
        Map<Integer, String> editables = obtenerDescripcionesOrden(con, idRequerimiento,
                Integer.valueOf(orden.getIdOrdenCompra()));
        stmt = con.prepareCall("{call compras.orden_detalles(?)}");
        try {
            stmt.setInt(1, orden.getIdOrdenCompra());
            ResultSet rs = stmt.executeQuery();
            try {
                while (rs.next()) {
                    RequerimientoCompraDetalle detalle = new RequerimientoCompraDetalle();
                    detalle.setId(Integer.valueOf(rs.getInt("id_requerimiento_detalle")));
                    detalle.setIdRequerimiento(Integer.valueOf(idRequerimiento));
                    String tipo = rs.getString("tipo_item");
                    detalle.setTipoItem(tipo);
                    String codigo = null;
                    String descripcion = null;
                    if (RequerimientoCompraDetalle.TIPO_ITEM_NOMENCLADOR.equals(tipo)) {
                        boolean resuelto = rs.getObject("nomenclador_id_actual") != null;
                        if (resuelto && editables.containsKey(detalle.getId())) {
                            detalle.setDescripcionNomenclador(editables.get(detalle.getId()));
                            detalle.setIdPrestacion(Integer.valueOf(rs.getInt("nomenclador_id_actual")));
                        }
                        codigo = resuelto ? normalizar(rs.getString("nomenclador_codigo_actual")) : null;
                        descripcion = resuelto ? normalizar(rs.getString("nomenclador_descripcion_actual"))
                                : "[NOMENCLADOR NO RESUELTO]";
                    } else if (RequerimientoCompraDetalle.TIPO_ITEM_MEDICAMENTO.equals(tipo)) {
                        Object idMedicamento = rs.getObject("medicamento_id_actual");
                        if (idMedicamento != null) {
                            java.math.BigDecimal troquel = rs.getBigDecimal("medicamento_troquel_actual");
                            codigo = troquel != null ? troquel.toPlainString() : idMedicamento.toString();
                            descripcion = unir(normalizar(rs.getString("medicamento_nombre_actual")),
                                    normalizar(rs.getString("medicamento_presentacion_actual")));
                        } else {
                            descripcion = "[MEDICAMENTO NO RESUELTO]";
                        }
                    }
                    String observaciones = normalizar(rs.getString("observaciones"));
                    detalle.setCodigoItem(codigo);
                    String editable = editables.get(detalle.getId());
                    if (editable != null) {
                        detalle.setDescripcionOrdenEditable(true);
                        detalle.setDescripcionItem(editable);
                        if (!detalle.esObservacion()) detalle.setObservaciones(observaciones);
                    } else {
                        detalle.setDescripcionItem(descripcion == null ? observaciones
                                : (observaciones == null ? descripcion : descripcion + "\n" + observaciones));
                    }
                    int cantidad = rs.getInt("cantidad");
                    java.math.BigDecimal precio = rs.getBigDecimal("precio_unitario");
                    detalle.setCantidad(Integer.valueOf(cantidad));
                    detalle.setPrecioUnitarioEstimado(precio);
                    detalle.setPrecioTotalEstimado(precio != null
                            ? precio.multiply(new java.math.BigDecimal(cantidad)).setScale(2, java.math.BigDecimal.ROUND_HALF_UP)
                            : null);
                    orden.getDetalles().add(detalle);
                }
            } finally {
                rs.close();
            }
        } finally {
            stmt.close();
        }
        return orden;
    }

    /** @deprecated Las reglas se coordinan en Java bajo una unica transaccion. */
    @Deprecated
    public RequerimientoCompraOrden crear(RequerimientoCompraOrden orden,
            String usuario) throws Exception {
        return new RequerimientoCompraOrdenHelper().crear(orden, usuario);
    }

    /** @deprecated Las reglas se coordinan en Java bajo una unica transaccion. */
    @Deprecated
    public RequerimientoCompraOrden actualizar(RequerimientoCompraOrden orden,
            String usuario) throws Exception {
        return new RequerimientoCompraOrdenHelper().actualizar(orden, usuario);
    }

    public Transaccion abrirTransaccion() throws Exception {
        Connection con = ConnectionHelper.getConnectionForTransaction();
        if (con == null) throw new SQLException("No se pudo obtener la conexion de Compras.");
        return new Transaccion(this, con);
    }

    Transaccion usarTransaccion(Connection con) {
        return new Transaccion(this, con);
    }

    public byte[] pdfOrdenSustituida(int req, int orden) throws Exception {
        Connection con = null;
        PreparedStatement stmt = null;
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT pdf_original FROM compras.orden_compra_sustitucion "
                    + "WHERE id_requerimiento = ? AND id_orden_anterior = ? AND id_orden_nueva IS NOT NULL");
            stmt.setInt(1, req);
            stmt.setInt(2, orden);
            ResultSet rs = stmt.executeQuery();
            try {
                return rs.next() ? rs.getBytes(1) : null;
            } finally {
                rs.close();
            }
        } finally {
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public static class Transaccion {
        public void archivarParaSustitucion(int req, int orden, int version, String usuario, String proveedor, byte[] pdf)
                throws Exception {
            PreparedStatement stmt = con.prepareStatement("SELECT compras.preparar_sustitucion_orden(?,?,?,?,?,?)");
            try {
                stmt.setInt(1, req);
                stmt.setInt(2, orden);
                stmt.setInt(3, version);
                stmt.setString(4, usuario);
                stmt.setString(5, proveedor);
                stmt.setBytes(6, pdf);
                stmt.execute();
            } catch (SQLException e) {
                if ("55P03".equals(e.getSQLState())) {
                    throw new IllegalArgumentException("Liquidaciones o Reintegros está actualizando datos. "
                            + "Vuelva a consultar el impacto antes de reintentar la sustitución.", e);
                }
                throw e;
            } finally {
                stmt.close();
            }
        }

        public void completarSustitucion(int req, int anterior, int nueva, int presupuesto, String usuario) throws Exception {
            PreparedStatement stmt = con.prepareStatement("SELECT compras.completar_sustitucion_orden(?,?,?,?,?)");
            try {
                stmt.setInt(1, req);
                stmt.setInt(2, anterior);
                stmt.setInt(3, nueva);
                stmt.setInt(4, presupuesto);
                stmt.setString(5, usuario);
                ResultSet rs = stmt.executeQuery();
                try {
                    if (!rs.next() || rs.getInt(1) != nueva) throw new SQLException("No se pudo vincular la OC sustituta.");
                } finally {
                    rs.close();
                }
            } finally {
                stmt.close();
            }
        }

        private final RequerimientoCompraOrdenServiceImpl service;
        private final Connection con;
        private Transaccion(RequerimientoCompraOrdenServiceImpl service, Connection con) {
            this.service = service; this.con = con;
        }
        public Map<String, String> preparacionOrdenExterna(int requerimiento, int numero) throws Exception {
            PreparedStatement stmt = con.prepareStatement("SELECT * FROM compras.consultar_preparacion_orden_externa(?,?)");
            try {
                stmt.setInt(1, requerimiento);
                stmt.setInt(2, numero);
                ResultSet rs = stmt.executeQuery();
                try {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String,String> datos = new HashMap<String,String>();
                    String[] columnas = { "id_preparacion", "id_requerimiento", "numero_externo", "id_rp", "fecha_original",
                            "documento_origen", "huella", "condiciones", "seguimiento", "renglones", "total", "carpeta_original",
                            "nombre_interno", "version_original", "usuario", "fecha_preparacion", "motivo_revision",
                            "estado_preparacion", "confirmado_usr", "confirmado_fecha" };
                    for (String columna : columnas) {
                        datos.put(columna, rs.getString(columna));
                    }
                    return datos;
                } finally {
                    rs.close();
                }
            } finally {
                stmt.close();
            }
        }

        public long prepararOrdenExterna(int req, int numero, int rp, java.util.Date fecha, String documento, String huella,
                String condiciones, String seguimiento, String renglones, java.math.BigDecimal total, long carpeta,
                String nombre, String version, String usuario, String motivo) throws Exception {
            PreparedStatement stmt = con.prepareStatement("SELECT compras.preparar_orden_externa(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)");
            try {
                stmt.setInt(1, req);
                stmt.setInt(2, numero);
                stmt.setInt(3, rp);
                stmt.setDate(4, new java.sql.Date(fecha.getTime()));
                stmt.setString(5, documento);
                stmt.setString(6, huella);
                stmt.setString(7, condiciones);
                stmt.setString(8, seguimiento);
                stmt.setString(9, renglones);
                stmt.setBigDecimal(10, total);
                stmt.setLong(11, carpeta);
                stmt.setString(12, nombre);
                stmt.setString(13, version);
                stmt.setString(14, usuario);
                stmt.setString(15, motivo);
                return idPreparacion(stmt);
            } finally {
                stmt.close();
            }
        }

        public long cambiarPreparacionOrdenExterna(long id, int req, String operacion, String huella,
                String condiciones, String usuario, String motivo) throws Exception {
            PreparedStatement stmt = con.prepareStatement("SELECT compras.cambiar_preparacion_orden_externa(?,?,?,?,?,?,?)");
            try {
                stmt.setLong(1, id);
                stmt.setInt(2, req);
                stmt.setString(3, operacion);
                stmt.setString(4, huella);
                stmt.setString(5, condiciones);
                stmt.setString(6, usuario);
                stmt.setString(7, motivo);
                return idPreparacion(stmt);
            } finally {
                stmt.close();
            }
        }

        private long idPreparacion(PreparedStatement stmt) throws SQLException {
            ResultSet rs = stmt.executeQuery();
            try {
                return rs.next() ? rs.getLong(1) : 0;
            } finally {
                rs.close();
            }
        }

        public void autorizarPreparacion(int req, int autorizado, String usuario) throws Exception {
            new EditarRequerimientoCompraServiceImpl().cambiarEstado(con, req, autorizado, usuario);
        }

        public List<Map<String, String>> historialPreparacionesOrdenExterna(int numero) throws Exception {
            PreparedStatement stmt = con.prepareStatement("SELECT id_preparacion, id_requerimiento, id_rp,"
                    + " documento_origen, version_original, total, usuario, fecha_preparacion, estado_preparacion,"
                    + " confirmado_usr, confirmado_fecha, retirado_usr, retirado_fecha, motivo_retiro,"
                    + " registrado_usr, registrado_fecha FROM compras.historial_preparaciones_orden_externa(?)");
            try {
                stmt.setInt(1, numero);
                ResultSet rs = stmt.executeQuery();
                try {
                    List<Map<String, String>> historial = new ArrayList<Map<String, String>>();
                    String[] columnas = { "id_preparacion", "id_requerimiento", "id_rp", "documento_origen",
                            "version_original", "total", "usuario", "fecha_preparacion", "estado_preparacion",
                            "confirmado_usr", "confirmado_fecha", "retirado_usr", "retirado_fecha",
                            "motivo_retiro", "registrado_usr", "registrado_fecha" };
                    while (rs.next()) {
                        Map<String, String> fila = new HashMap<String, String>();
                        for (String columna : columnas) {
                            fila.put(columna, rs.getString(columna));
                        }
                        historial.add(fila);
                    }
                    return historial;
                } finally {
                    rs.close();
                }
            } finally {
                stmt.close();
            }
        }

        public Map<String, String> referenciaOrdenExterna(int numero) throws Exception {
            PreparedStatement stmt = con.prepareCall("{call compras.referencia_orden_externa(?)}");
            try {
                stmt.setInt(1, numero);
                ResultSet rs = stmt.executeQuery();
                try {
                    if (!rs.next()) return null;
                    Map<String,String> datos = new HashMap<String,String>();
                    String[] columnas = { "numero_externo", "id_orden_compra", "id_requerimiento", "rp",
                            "fecha_emision", "alta_fecha", "alta_usr", "documento_origen", "motivo_revision", "situacion" };
                    for (String columna : columnas) datos.put(columna, rs.getString(columna));
                    return datos;
                } finally { rs.close(); }
            } finally { stmt.close(); }
        }

        public int consultarOrdenExterna(int numero, String huella) throws Exception {
            PreparedStatement stmt = con.prepareCall("{call compras.consultar_orden_externa(?,?)}");
            try {
                stmt.setInt(1, numero);
                stmt.setString(2, huella);
                ResultSet rs = stmt.executeQuery();
                try {
                    if (!rs.next()) throw new SQLException("Falta el resultado de la consulta de OC externa.");
                    return rs.getInt(1);
                } finally { rs.close(); }
            } finally { stmt.close(); }
        }

        public List<String> renglonesRpExterna(int req, int rp, int prestador) throws Exception {
            PreparedStatement stmt = con.prepareCall("{call compras.renglones_rp_orden_externa(?,?,?)}");
            try {
                stmt.setInt(1, req);
                stmt.setInt(2, rp);
                stmt.setInt(3, prestador);
                ResultSet rs = stmt.executeQuery();
                List<String> filas = new ArrayList<String>();
                try {
                    while (rs.next()) {
                        filas.add(rs.getBoolean("misma_ficha") ? ConciliacionOrdenExterna.clavePrestacion(
                                rs.getInt("nomenclador"), rs.getInt("medicamento"), rs.getBigDecimal("cantidad"),
                                rs.getBigDecimal("unitario")) : "");
                    }
                } finally { rs.close(); }
                return filas;
            } finally { stmt.close(); }
        }

        public int registrarOrdenExterna(int numero, int orden, int rp, String documento, String huella, String usuario, String revision) throws Exception {
            PreparedStatement stmt = con.prepareCall("{call compras.registrar_orden_externa(?,?,?,?,?,?,?)}");
            try {
                stmt.setInt(1, numero);
                stmt.setInt(2, orden);
                stmt.setInt(3, rp);
                stmt.setString(4, documento);
                stmt.setString(5, huella);
                stmt.setString(6, usuario);
                stmt.setString(7, revision);
                ResultSet rs = stmt.executeQuery();
                try { return rs.next() ? rs.getInt(1) : 0; } finally { rs.close(); }
            } finally { stmt.close(); }
        }

        public RequerimientoCompra bloquearYObtenerRequerimiento(int id) throws Exception {
            CallableStatement stmt = con.prepareCall("{call compras.bloquear_requerimiento_reclamo_prestacional(?)}");
            try { stmt.setInt(1, id); stmt.execute(); } finally { stmt.close(); }
            CallableStatement filas = con.prepareCall("{call compras.bloquear_filas_orden(?)}");
            try { filas.setInt(1, id); filas.execute(); } finally { filas.close(); }
            return BusquedaRequerimientoCompraServiceUtil.getRequerimientoCompra(con, id);
        }
        public String getConfiguracionCompra(String clave) throws Exception {
            return BusquedaRequerimientoCompraServiceUtil.getConfiguracionCompra(clave, con);
        }
        public Map<String, Object> obtenerSector(int id) throws Exception {
            PreparedStatement stmt = con.prepareCall("{call compras.orden_bloquear_sector(?)}");
            try { stmt.setInt(1,id); ResultSet rs=stmt.executeQuery(); try {
                if (!rs.next()) return null;
                Map<String,Object> f=new HashMap<String,Object>();f.put("activo",Boolean.valueOf(rs.getBoolean("activo")));f.put("baja",rs.getTimestamp("baja_fecha"));return f;
            } finally {rs.close();} } finally {stmt.close();}
        }
        public Map<String, Object> obtenerRelacionRp(int id) throws Exception {
            PreparedStatement stmt=con.prepareCall("{call compras.orden_relacion_rp(?)}");
            try {stmt.setInt(1,id);ResultSet rs=stmt.executeQuery();try {if(!rs.next())return null;
                Map<String,Object> f=new HashMap<String,Object>();f.put("estado",rs.getString("estado"));f.put("rp_id",Integer.valueOf(rs.getInt("rp_id")));f.put("id",Integer.valueOf(rs.getInt("id_reclamo_prestacional")));f.put("baja",rs.getTimestamp("baja_fecha"));return f;
            }finally{rs.close();}}finally{stmt.close();}
        }
        public RequerimientoCompraOrden obtenerOrden(int id) throws Exception {return service.obtenerPorRequerimiento(con,id);}
        public RequerimientoCompraOrdenSuministro obtenerSuministro(int id) throws Exception {return service.obtenerSuministro(con,id);}
        public List<RequerimientoCompraPresupuesto> listarDocumentos(int id,int tipo) throws Exception {
            return BusquedaRequerimientoCompraServiceUtil.listarDocumentos(con,id,tipo);
        }
        public List<RequerimientoCompraPresupuesto> listarOrdenesMedicas(int id) throws Exception {
            return BusquedaRequerimientoCompraServiceUtil.listarOrdenesMedicas(con,id);
        }
        public String getOfertaAplicada(int id, int prestador) throws Exception {
            PreparedStatement st = null;
            ResultSet rs = null;
            try {
                st = con.prepareStatement("SELECT compras.oferta_aplicada(?, ?)");
                st.setInt(1, id);
                st.setInt(2, prestador);
                rs = st.executeQuery();
                return rs.next() ? rs.getString(1) : null;
            } finally {
                if (rs != null) rs.close();
                ConnectionHelper.cerrar(st);
            }
        }

        public List<RequerimientoCompraComparativa> listarComparativas(int id,int prestador) throws Exception {
            return RequerimientoCompraComparativaServiceUtil.listar(con,id,prestador);
        }
        public List<Empresa> buscarEmpresa(String cuit,String sucursal) throws Exception {
            return BusquedaRequerimientoCompraServiceUtil.buscarEmpresasCotizacion(con,cuit,null,sucursal,2);
        }
        public int obtenerRequerimientoOrigenOrden(int id) throws Exception {
            PreparedStatement stmt=con.prepareCall("{call compras.orden_requerimiento_origen(?)}");
            try{stmt.setInt(1,id);ResultSet rs=stmt.executeQuery();try{return rs.next()?rs.getInt(1):0;}finally{rs.close();}}finally{stmt.close();}
        }
        public int obtenerPresupuestoOrigenOrden(int id) throws Exception {
            PreparedStatement stmt=con.prepareCall("{call compras.orden_presupuesto_origen(?)}");
            try{stmt.setInt(1,id);ResultSet rs=stmt.executeQuery();try{return rs.next()?rs.getInt(1):0;}finally{rs.close();}}finally{stmt.close();}
        }
        public Date getFechaActual() throws Exception {
            PreparedStatement stmt=con.prepareCall("{call compras.orden_fecha_actual()}");try{ResultSet rs=stmt.executeQuery();try{return rs.next()?rs.getDate(1):null;}finally{rs.close();}}finally{stmt.close();}
        }
        public void insertar(RequerimientoCompraOrden orden,int presupuesto,String usuario) throws Exception {
            service.guardarCabecera(con,orden,presupuesto,usuario);int posicion=0;
            for(RequerimientoCompraDetalle detalle:orden.getDetalles())service.guardarDetalle(con,orden.getIdOrdenCompra(),++posicion,detalle);
        }
        public int darDeBaja(int idRequerimiento, int idOrden, int version, String usuario) throws SQLException {
            CallableStatement stmt = con.prepareCall("{call compras.dar_baja_orden_compra(?,?,?,?)}");
            try {
                stmt.setInt(1, idRequerimiento);
                stmt.setInt(2, idOrden);
                stmt.setInt(3, version);
                stmt.setString(4, usuario);
                ResultSet rs = stmt.executeQuery();
                try {
                    if (!rs.next()) throw new SQLException("La funcion de baja de OC no devolvio resultado.");
                    int resultado = rs.getInt(1);
                    if (rs.wasNull() || rs.next()) throw new SQLException("Resultado de baja de OC invalido.");
                    return resultado;
                } finally {
                    rs.close();
                }
            } finally {
                stmt.close();
            }
        }
        public int actualizar(RequerimientoCompraOrden orden,String usuario) throws Exception {
            PreparedStatement stmt=con.prepareCall("{call compras.actualizar_orden_comercial(?,?,?,?,?,?,?,?,?)}");
            int filas;try{stmt.setString(1,orden.getCondicion());stmt.setString(2,orden.getFormaPago());stmt.setString(3,orden.getPlazoPago());stmt.setString(4,orden.getEntrega());stmt.setString(5,orden.getObservaciones());stmt.setString(6,usuario);stmt.setInt(7,orden.getIdOrdenCompra());stmt.setInt(8,orden.getIdRequerimientoCompra());stmt.setInt(9,orden.getVersionEdicion());filas=FuncionesComprasJdbc.leerFilasAfectadas(stmt);}finally{stmt.close();}
            return filas;
        }
        public int guardarCalificacionProveedor(int idOrden, int version, String calificacion,
                String usuario) throws SQLException {
            PreparedStatement stmt = con.prepareCall(version == 0
                    ? "{call compras.insertar_orden_calificacion(?,?,?)}"
                    : "{call compras.actualizar_orden_calificacion(?,?,?,?)}");
            try {
                stmt.setString(1, calificacion);
                stmt.setString(2, usuario);
                stmt.setInt(3, idOrden);
                if (version > 0) stmt.setInt(4, version);
                return FuncionesComprasJdbc.leerFilasAfectadas(stmt);
            } finally {
                stmt.close();
            }
        }

        public int insertarSuministro(RequerimientoCompraOrdenSuministro datos,
                String usuario) throws Exception {
            PreparedStatement stmt = con.prepareCall("{call compras.insertar_orden_suministro(?,?,?,?,?,?,?,?,?,?,?,?,?)}");
            try {
                stmt.setInt(1, datos.getIdOrdenCompra());
                stmt.setDate(2, datos.getFechaContacto() == null ? null
                        : new java.sql.Date(datos.getFechaContacto().getTime()));
                stmt.setString(3, datos.getPersonaContactada());
                stmt.setString(4, datos.getMedioContacto());
                stmt.setString(5, datos.getDetalle());
                stmt.setString(6, datos.getRespuesta1());
                stmt.setString(7, datos.getRespuesta2());
                stmt.setString(8, datos.getRespuesta3());
                stmt.setString(9, datos.getRespuesta4());
                stmt.setString(10, datos.getRespuesta5());
                stmt.setString(11, datos.getRecepcionSuministro());
                stmt.setString(12, datos.getSatisfaccionEntrega());
                stmt.setString(13, usuario);
                return FuncionesComprasJdbc.leerFilasAfectadas(stmt);
            } finally { stmt.close(); }
        }
        public int actualizarSuministro(RequerimientoCompraOrdenSuministro datos,
                String usuario) throws Exception {
            PreparedStatement stmt = con.prepareCall("{call compras.actualizar_orden_suministro(?,?,?,?,?,?,?,?,?,?,?,?,?,?)}");
            try {
                stmt.setDate(1, datos.getFechaContacto() == null ? null
                        : new java.sql.Date(datos.getFechaContacto().getTime()));
                stmt.setString(2, datos.getPersonaContactada());
                stmt.setString(3, datos.getMedioContacto());
                stmt.setString(4, datos.getDetalle());
                stmt.setString(5, datos.getRespuesta1());
                stmt.setString(6, datos.getRespuesta2());
                stmt.setString(7, datos.getRespuesta3());
                stmt.setString(8, datos.getRespuesta4());
                stmt.setString(9, datos.getRespuesta5());
                stmt.setString(10, datos.getRecepcionSuministro());
                stmt.setString(11, datos.getSatisfaccionEntrega());
                stmt.setString(12, usuario);
                stmt.setInt(13, datos.getIdOrdenCompra());
                stmt.setInt(14, datos.getVersionEdicion());
                return FuncionesComprasJdbc.leerFilasAfectadas(stmt);
            } finally { stmt.close(); }
        }
        public Map<Integer, String> obtenerDescripcionesOrden(int idRequerimiento) throws SQLException {
            return RequerimientoCompraOrdenServiceImpl.obtenerDescripcionesOrden(con, idRequerimiento, null);
        }

        public int actualizarDescripcionOrden(int idOrden, int idDetalle, String descripcion,
                String usuario) throws SQLException {
            return RequerimientoCompraOrdenServiceImpl.actualizarDescripcionOrden(con, idOrden, idDetalle, descripcion, usuario);
        }

        public int completarPrecio(int orden,int detalle,java.math.BigDecimal precio) throws Exception {
            PreparedStatement stmt=con.prepareCall("{call compras.completar_orden_precio(?,?,?)}");
            try{stmt.setBigDecimal(1,precio);stmt.setInt(2,orden);stmt.setInt(3,detalle);return FuncionesComprasJdbc.leerFilasAfectadas(stmt);}finally{stmt.close();}
        }
        public int confirmarEstado(int id,int esperado,int nuevo,String usuario) throws Exception {
            PreparedStatement stmt=con.prepareCall("{call compras.confirmar_estado_desde_orden(?,?,?,?)}");
            try{stmt.setInt(1,nuevo);stmt.setString(2,usuario);stmt.setInt(3,id);stmt.setInt(4,esperado);return FuncionesComprasJdbc.leerFilasAfectadas(stmt);}finally{stmt.close();}
        }
        public void commit() throws Exception {con.commit();}
        public void rollback() throws Exception {con.rollback();}
        public void cerrar() {ConnectionHelper.cerrar(con);}
    }

    private void guardarCabecera(Connection con, RequerimientoCompraOrden orden,
            int idPresupuesto, String usuario) throws Exception {
        PreparedStatement stmt = con.prepareCall("{call compras.insertar_orden_cabecera(?,?,?,?,?,?,?,?,?,?,?,?)}");
        try {
            stmt.setInt(1, orden.getIdRequerimientoCompra());
            stmt.setInt(2, idPresupuesto);
            stmt.setString(3, usuario);
            stmt.setDate(4, orden.getFechaEmision() == null ? null
                    : new java.sql.Date(orden.getFechaEmision().getTime()));
            stmt.setString(5, orden.getCondicion());
            stmt.setString(6, orden.getFormaPago());
            stmt.setString(7, orden.getPlazoPago());
            stmt.setString(8, orden.getEntrega());
            stmt.setString(9, orden.getObservaciones());
            stmt.setBigDecimal(10, orden.getIva());
            stmt.setBigDecimal(11, orden.getIibb());
            stmt.setDate(12, orden.getFechaEstimadaEntrega() == null ? null
                    : new java.sql.Date(orden.getFechaEstimadaEntrega().getTime()));
            ResultSet rs = stmt.executeQuery();
            try {
                if (!rs.next()) {
                    throw new SQLException("No se obtuvo el numero de Orden de Compra.");
                }
                orden.setIdOrdenCompra(rs.getInt(1));
            } finally {
                rs.close();
            }
        } finally {
            stmt.close();
        }
    }

    private void guardarDetalle(Connection con, int idOrdenCompra,
            int posicion, RequerimientoCompraDetalle detalle) throws Exception {
        PreparedStatement stmt = con.prepareCall("{call compras.insertar_orden_detalle(?,?,?,?,?)}");
        try {
            stmt.setInt(1, idOrdenCompra);
            stmt.setInt(2, posicion);
            stmt.setInt(3, detalle.getIdInt());
            stmt.setInt(4, detalle.getCantidadInt());
            stmt.setBigDecimal(5, detalle.getPrecioUnitarioEstimado());
            if (FuncionesComprasJdbc.leerFilasAfectadas(stmt) != 1) {
                throw new SQLException("No se pudo guardar el detalle de la Orden de Compra.");
            }
        } finally {
            stmt.close();
        }
    }
}
