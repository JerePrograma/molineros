package ar.com.ospim.compras.requerimientos.helper;

import ar.com.ospim.autorizaciones.beans.ReclamoPrestacional;
import ar.com.ospim.autorizaciones.beans.PrestacionesReclamo;
import ar.com.ospim.autorizaciones.beans.Nomenclador;
import ar.com.ospim.compras.requerimientos.beans.ReclamoPrestacionalCompraContexto;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.beans.SectorNomencladorCompra;
import ar.com.ospim.autorizaciones.beans.RevisionesReclamo;
import ar.com.ospim.autorizaciones.services.ReclamosPrestacionesServiceUtil;
import ar.com.ospim.autorizaciones.services.WebKeysAutorizaciones;
import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.documentos.DocumentoComprasCreado;
import ar.com.ospim.compras.requerimientos.documentos.DocumentoLibraryComprasHelper;
import ar.com.ospim.compras.requerimientos.service.RequerimientoCompraComparativaServiceUtil;
import ar.com.ospim.servlets.PdfServlet;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraReclamoPrestacional;
import ar.com.ospim.compras.requerimientos.service.RequerimientoCompraReclamoPrestacionalServiceUtil;
import ar.com.ospim.compras.requerimientos.service.RequerimientoCompraReclamoPrestacionalTransaccion;

import com.liferay.portal.model.User;
import com.liferay.portal.theme.ThemeDisplay;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion;
import com.liferay.portal.service.ServiceContext;
import com.liferay.portal.security.permission.PermissionChecker;
import com.liferay.portal.security.auth.PrincipalException;
import com.liferay.portal.security.permission.ActionKeys;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.service.BusquedaRequerimientoCompraServiceUtil;
import com.liferay.portlet.documentlibrary.service.DLFileEntryLocalServiceUtil;
import com.liferay.portlet.documentlibrary.model.DLFileEntry;
import com.liferay.portlet.documentlibrary.service.permission.DLFileEntryPermission;
import ar.com.ospim.util.PermissionUtil;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Orquestación y reglas del vinculo Compras / Reclamo Prestacional.
 *
 * No administra JDBC. Las operaciones que deben compartir una misma conexión
 * se ejecutan mediante la infraestructura transaccional del servicio.
 */
public final class RequerimientoCompraReclamoPrestacionalHelper {
    private void validarActorCorreccion(ThemeDisplay tema) {
        if (tema == null || !tema.isSignedIn() || tema.getUser() == null || tema.getScopeGroupId()<=0
                || tema.getUserId()!=tema.getUser().getUserId() || tema.getCompanyId()!=tema.getUser().getCompanyId()
                || !EditarRequerimientoCompraHelper.puedeRepararExpediente(tema.getUser())) {
            throw new IllegalArgumentException("Se requiere ABM de Compras para corregir el vinculo de RP.");
        }
    }

    public List<Map<String,String>> historialCorreccionVinculo(int id, ThemeDisplay tema) throws Exception {
        validarActorCorreccion(tema);
        Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        try {
            return tx.historialCorreccionVinculoRp(id);
        } finally {
            tx.cerrar();
        }
    }

    public Map<String,String> revisarCorreccionVinculo(int id, int nuevo, ThemeDisplay tema) throws Exception {
        validarActorCorreccion(tema);
        if (id<=0 || nuevo<0) throw new IllegalArgumentException("Indique el requerimiento y el RP que desea asociar.");
        Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        try {
            return tx.revisarCorreccionVinculoRp(id, nuevo);
        } finally {
            tx.cerrar();
        }
    }

    public static void validarRevisionCorreccionVinculo(int id, int nuevo, String revision) {
        if (id<=0 || nuevo<0) throw new IllegalArgumentException("Indique el requerimiento y el RP que desea asociar.");
        if (revision==null || !revision.matches("[0-9a-f]{32}")) {
            throw new IllegalArgumentException("Vuelva a revisar el v\u00ednculo de RP antes de confirmar la correcci\u00f3n.");
        }
    }

    private static boolean esEspacioDelMotivo(char caracter) {
        return (caracter >= '\t' && caracter <= '\r') || Character.isSpaceChar(caracter) || caracter == '\uFEFF';
    }

    private static String normalizarMotivoCorreccion(String motivo) {
        if (motivo == null) return "";
        String texto = motivo.replace("\r\n", "\n").replace('\r', '\n');
        int inicio = 0;
        int fin = texto.length();
        while (inicio < fin && esEspacioDelMotivo(texto.charAt(inicio))) inicio++;
        while (inicio < fin && esEspacioDelMotivo(texto.charAt(fin - 1))) fin--;
        return texto.substring(inicio, fin);
    }

    public static String errorMotivoCorreccion(String motivo) {
        return errorMotivoNormalizado(normalizarMotivoCorreccion(motivo));
    }

    private static String errorMotivoNormalizado(String texto) {
        if (texto.length()==0) return "Indique el motivo de la correcci\u00f3n.";
        if (texto.length()>500) return "El motivo de la correcci\u00f3n admite hasta 500 caracteres.";
        return null;
    }

    public long corregirVinculo(int id, int nuevo, String revision, String motivo, ThemeDisplay tema) throws Exception {
        validarActorCorreccion(tema);
        validarRevisionCorreccionVinculo(id, nuevo, revision);
        String texto = normalizarMotivoCorreccion(motivo);
        String errorMotivo = errorMotivoNormalizado(texto);
        if (errorMotivo != null) throw new IllegalArgumentException(errorMotivo);
        Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        boolean confirmando = false;
        try {
            tx.bloquearYObtenerRequerimiento(id);
            Map<String,String> actual = tx.revisarCorreccionVinculoRp(id, nuevo);
            if (!revision.equals(actual.get("revision"))) throw new IllegalArgumentException("Los datos cambiaron. Vuelva a revisar el vinculo.");
            if (actual.get("impedimento")!=null) throw new IllegalArgumentException(actual.get("impedimento"));
            long resultado = tx.corregirVinculoRp(id, nuevo, revision, texto, tema.getUser().getScreenName());
            confirmando = true;
            tx.commit();
            return resultado;
        } catch (Exception error) {
            try { tx.rollback(); } catch (Exception falloRollback) {
                error.addSuppressed(falloRollback);
                throw new Exception("No se pudo confirmar la correccion. Consulte el vinculo actual antes de repetirla.", error);
            }
            if (confirmando) throw new Exception("No se pudo confirmar la correccion. Consulte el vinculo actual antes de repetirla.", error);
            if (error instanceof java.sql.SQLException) {
                com.liferay.portal.kernel.log.LogFactoryUtil.getLog(getClass()).warn("No se pudo corregir el vinculo de RP. Requerimiento="+id,error);
                throw new IllegalArgumentException("El vinculo o sus movimientos cambiaron. Vuelva a revisar la correccion.");
            }
            throw error;
        } finally {
            tx.cerrar();
        }
    }


    public RequerimientoCompraReclamoPrestacional obtenerPorRequerimiento(
            int idRequerimientoCompra) throws Exception {

        validarIdRequerimiento(idRequerimientoCompra);

        return RequerimientoCompraReclamoPrestacionalServiceUtil.consultarPorRequerimiento(
                idRequerimientoCompra
        );
    }

    public RequerimientoCompraReclamoPrestacional
    getRelacionPorReclamoPrestacional(
            int idReclamoPrestacional) throws Exception {

        if (idReclamoPrestacional <= 0) {
            throw new Exception(
                    "Debe informar el Reclamo Prestacional."
            );
        }

        List<RequerimientoCompraReclamoPrestacional> relaciones =
                RequerimientoCompraReclamoPrestacionalServiceUtil.listarPorReclamoPrestacional(
                        idReclamoPrestacional,
                        WebKeysCompras.VINCULO_RECLAMO_VINCULADO
                );

        if (relaciones.isEmpty()) {
            return null;
        }

        if (relaciones.size() > 1) {
            throw new Exception(
                    "Existe más de un requerimiento vinculado al "
                            + "Reclamo Prestacional."
            );
        }

        RequerimientoCompraReclamoPrestacional relacion =
                relaciones.get(0);

        return relacion != null && relacion.isVinculado()
                ? relacion
                : null;
    }

    public Map<Integer, RequerimientoCompraReclamoPrestacional>
    obtenerVinculadasPorRequerimientos(
            List<Integer> idsRequerimientos) throws Exception {

        Map<Integer, RequerimientoCompraReclamoPrestacional> resultado =
                new HashMap<Integer, RequerimientoCompraReclamoPrestacional>();

        List<Integer> idsValidos =
                normalizarIdsRequerimientos(
                        idsRequerimientos
                );

        if (idsValidos.isEmpty()) {
            return resultado;
        }

        List<RequerimientoCompraReclamoPrestacional> relaciones =
                RequerimientoCompraReclamoPrestacionalServiceUtil.listarVinculadasPorRequerimientos(
                        WebKeysCompras.VINCULO_RECLAMO_VINCULADO,
                        idsValidos
                );

        for (int i = 0; i < relaciones.size(); i++) {
            RequerimientoCompraReclamoPrestacional relacion =
                    relaciones.get(i);

            if (relacion != null && relacion.isVinculado()) {
                resultado.put(
                        Integer.valueOf(
                                relacion.getIdRequerimientoCompra()
                        ),
                        relacion
                );
            }
        }

        return resultado;
    }

    public Map<Integer, RequerimientoCompraReclamoPrestacional>
    obtenerRelacionesPorRequerimientos(
            List<Integer> idsRequerimientos) throws Exception {

        Map<Integer, RequerimientoCompraReclamoPrestacional> resultado =
                new HashMap<Integer, RequerimientoCompraReclamoPrestacional>();

        List<Integer> idsValidos =
                normalizarIdsRequerimientos(idsRequerimientos);

        if (idsValidos.isEmpty()) {
            return resultado;
        }

        List<RequerimientoCompraReclamoPrestacional> relaciones =
                RequerimientoCompraReclamoPrestacionalServiceUtil
                        .listarVinculadasPorRequerimientos(null, idsValidos);

        for (int i = 0; i < relaciones.size(); i++) {
            RequerimientoCompraReclamoPrestacional relacion = relaciones.get(i);

            if (relacion != null
                    && (relacion.isVinculado() || relacion.isBaja())) {
                resultado.put(
                        Integer.valueOf(relacion.getIdRequerimientoCompra()),
                        relacion
                );
            }
        }

        return resultado;
    }

    public String nuevoTokenCreacion(int idRequerimiento) throws Exception {
        validarIdRequerimiento(idRequerimiento);
        long ciclo = RequerimientoCompraReclamoPrestacionalServiceUtil.cicloRecreacion(idRequerimiento);
        String nonce = java.util.UUID.randomUUID().toString();
        return ciclo == 0 ? nonce : nonce + "." + ciclo;
    }

    public void validarCicloBorrador(int idRequerimiento, String token) throws Exception {
        validarCicloBorrador(RequerimientoCompraReclamoPrestacionalServiceUtil.cicloRecreacion(idRequerimiento), token);
    }

    private void validarCicloBorrador(RequerimientoCompraReclamoPrestacionalTransaccion tx,
            int idRequerimiento, String token) throws Exception {
        validarCicloBorrador(tx.cicloRecreacion(idRequerimiento), token);
    }

    private void validarCicloBorrador(long ciclo, String token) {
        if (ciclo > 0 && !token.endsWith("." + ciclo)) {
            throw new IllegalStateException("El borrador corresponde a una adjudicacion anterior. "
                    + "Vuelva a iniciar el Reclamo Prestacional desde Compras.");
        }
    }

    public void cancelarBorrador(int id, String token, String usuario) throws Exception {
        validarIdRequerimiento(id);
        validarToken(token);
        RequerimientoCompraReclamoPrestacionalTransaccion tx =
                RequerimientoCompraReclamoPrestacionalServiceUtil.abrirTransaccion();
        try {
            bloquearRequerimiento(tx, id);
            RequerimientoCompraReclamoPrestacional reserva = tx.obtenerPorRequerimiento(id);
            if (reserva != null && reserva.isReservado() && token.equals(reserva.getTokenReserva())) {
                validarReservaCompatible(reserva, token, usuario, tx);
                if (tx.eliminarReserva(id, reserva.getEstado(), token) != 1) {
                    throw new Exception("No se pudo confirmar la cancelacion de la reserva.");
                }
            }
            tx.commit();
        } catch (Exception e) {
            try {
                tx.rollback();
            } catch (Exception rollbackError) {
                e.addSuppressed(rollbackError);
            }
            throw e;
        } finally {
            tx.cerrar();
        }
    }

    public boolean liberarReserva(int id,String token,String usuario)throws Exception {
        RequerimientoCompraReclamoPrestacionalTransaccion tx=null;
        try{tx=RequerimientoCompraReclamoPrestacionalServiceUtil.abrirTransaccion();
            boolean resultado=liberarReservaEnTransaccion(tx,id,token);if(!resultado)throw new Exception("No se pudo liberar la reserva del Reclamo Prestacional.");
            tx.commit();return true;
        }catch(Exception e){if(tx!=null)try{tx.rollback();}catch(Exception r){e.addSuppressed(r);}throw e;}
        finally{if(tx!=null)tx.cerrar();}
    }

    public boolean marcarErrorPosteriorAlInsert(int id,String token,int reclamo,String error,String usuario)throws Exception {
        RequerimientoCompraReclamoPrestacionalTransaccion tx=null;
        try{tx=RequerimientoCompraReclamoPrestacionalServiceUtil.abrirTransaccion();
            boolean resultado=marcarErrorEnTransaccion(tx,id,token,reclamo,error,usuario);
            if(!resultado)throw new Exception("No se pudo registrar el error de vinculacion del Reclamo Prestacional.");
            tx.commit();return true;
        }catch(Exception e){if(tx!=null)try{tx.rollback();}catch(Exception r){e.addSuppressed(r);}throw e;}
        finally{if(tx!=null)tx.cerrar();}
    }

    public boolean reservarCreacionEnTransaccion(RequerimientoCompraReclamoPrestacionalTransaccion tx,
            int id,String token,String usuario)throws Exception {
        validarIdRequerimiento(id);validarToken(token);token=EditarRequerimientoCompraHelper.normalizarUsuarioAuditoria(token);
        bloquearRequerimiento(tx,id);
        validarCicloBorrador(tx, id, token);
        Map<String,Object> r=tx.obtenerCabeceraReserva(id);
        int cotizado=ConfiguracionComprasHelper.resolverEstado("COTIZADO",tx.getConfiguracionCompra(ConfiguracionComprasHelper.CONFIG_ESTADOS_IDS));
        if(r==null||r.get("baja")!=null)throw new Exception("No existe un requerimiento de compra activo con el identificador informado.");
        if(!Integer.valueOf(cotizado).equals(r.get("estado")))throw new Exception("El requerimiento no se encuentra COTIZADO.");
        if(EditarRequerimientoCompraHelper.normalizarUsuarioAuditoria((String)r.get("cuil"))==null||r.get("integrante")==null)
            throw new Exception("El requerimiento no posee un afiliado valido.");
        RequerimientoCompraReclamoPrestacional relacion=tx.obtenerPorRequerimiento(id);
        if(relacion!=null){
            if(relacion.isVinculado())throw new Exception("El requerimiento ya posee un Reclamo Prestacional.");
            if(relacion.isError())throw new Exception("El requerimiento posee un Reclamo Prestacional pendiente de reconciliacion.");
            throw new Exception("Ya existe una creacion de Reclamo Prestacional en proceso para el requerimiento.");
        }
        if(tx.insertarReserva(id,WebKeysCompras.VINCULO_RECLAMO_RESERVADO,token,usuario)!=1)
            throw new Exception("La reserva cambio mientras se guardaba. Actualice la pantalla.");
        return true;
    }

    public boolean finalizarCreacionEnTransaccion(RequerimientoCompraReclamoPrestacionalTransaccion tx,
            int id,String token,int reclamo,String usuario)throws Exception {
        validarIdRequerimiento(id);validarToken(token);if(reclamo<=0)throw new Exception("Debe informar el Reclamo Prestacional creado.");
        token=EditarRequerimientoCompraHelper.normalizarUsuarioAuditoria(token);bloquearRequerimiento(tx,id);
        validarCicloBorrador(tx, id, token);
        RequerimientoCompraReclamoPrestacional r=tx.obtenerPorRequerimiento(id);
        if(r==null)throw new Exception("No existe una reserva para el requerimiento.");
        if(r.isVinculado()&&r.getIdReclamoPrestacionalInt()==reclamo)return true;
        if(!reservaIntegra(r)||!token.equals(r.getTokenReserva()))throw new Exception("La reserva del requerimiento no es valida.");
        if(tx.actualizarVinculo(id,r.getEstado(),r.getTokenReserva(),reclamo,WebKeysCompras.VINCULO_RECLAMO_VINCULADO,null,true,usuario)!=1)
            throw new Exception("La reserva cambio mientras se vinculaba el Reclamo Prestacional.");
        return true;
    }

    public boolean liberarReservaEnTransaccion(RequerimientoCompraReclamoPrestacionalTransaccion tx,int id,String token)throws Exception {
        validarIdRequerimiento(id);validarToken(token);token=EditarRequerimientoCompraHelper.normalizarUsuarioAuditoria(token);
        bloquearRequerimiento(tx,id);RequerimientoCompraReclamoPrestacional r=tx.obtenerPorRequerimiento(id);
        if(!reservaIntegra(r)||!token.equals(r.getTokenReserva()))return false;
        return tx.eliminarReserva(id,r.getEstado(),r.getTokenReserva())==1;
    }

    public boolean marcarErrorEnTransaccion(RequerimientoCompraReclamoPrestacionalTransaccion tx,
            int id,String token,int reclamo,String error,String usuario)throws Exception {
        validarIdRequerimiento(id);validarToken(token);if(reclamo<=0)throw new Exception("Debe informar el Reclamo Prestacional creado.");
        token=EditarRequerimientoCompraHelper.normalizarUsuarioAuditoria(token);bloquearRequerimiento(tx,id);
        RequerimientoCompraReclamoPrestacional r=tx.obtenerPorRequerimiento(id);
        if(reservaIntegra(r)&&token.equals(r.getTokenReserva()))
            return tx.actualizarVinculo(id,r.getEstado(),r.getTokenReserva(),reclamo,WebKeysCompras.VINCULO_RECLAMO_ERROR,
                    limitarError(error,tx),false,usuario)==1;
        return r!=null&&r.isError()&&r.getIdReclamoPrestacionalInt()==reclamo;
    }

    /** Sirve la comparativa vigente con VIEW; solo ABM puede versionar el adjunto. */
    public byte[] consultarComparativaVinculada(int idCompra, int idReclamo,
            long grupo, long compania, PermissionChecker checker) throws Exception {
        byte[] contenido = resolverComparativaVinculada(idCompra, idReclamo, grupo, compania, checker, null);
        validarVinculoDocumentoVigente(idCompra, idReclamo);
        return contenido;
    }

    /** Reabrir por si solo conserva el requisito de VIEW individual del visor anterior. */
    public static boolean requierePermisoIndividualReclamo(User user, long grupo, long compania,
            PermissionChecker checker) throws Exception {
        validarIdentidadConsulta(user, grupo, compania, checker);
        if (PermissionUtil.userContainsRole(user, WebKeysAutorizaciones.ROL_ABM_RECLAM_PREST)
                || PermissionUtil.userContainsRole(user, WebKeysAutorizaciones.ROL_CONSULTA_RECLAMOS_PRESTACIONALES)) {
            return false;
        }
        if (PermissionUtil.userContainsRole(user, WebKeysAutorizaciones.ROL_REABRIR_RECLAMO_PRESTACIONAL)) {
            return true;
        }
        throw new PrincipalException();
    }

    private static void validarIdentidadConsulta(User user, long grupo, long compania,
            PermissionChecker checker) throws PrincipalException {
        if (user == null || user.isDefaultUser() || user.getUserId() <= 0L || grupo <= 0L || compania <= 0L
                || user.getCompanyId() != compania || checker == null || checker.getUserId() != user.getUserId()) {
            throw new PrincipalException();
        }
    }

    public byte[] consultarComparativaDesdeReclamo(int idCompra, int idReclamo,
            long grupo, long compania, PermissionChecker checker, User user) throws Exception {
        boolean requierePermisoIndividual = requierePermisoIndividualReclamo(user, grupo, compania, checker);
        return leerComparativaDeConsulta(idCompra, idReclamo, grupo, compania,
                requierePermisoIndividual ? checker : null, checker);
    }

    private byte[] leerComparativaDeConsulta(int idCompra, int idReclamo, long grupo, long compania,
            PermissionChecker permisoIndividual, PermissionChecker checkerFuentes) throws Exception {
        validarVinculoDocumentoVigente(idCompra, idReclamo);
        DLFileEntry documento = obtenerComparativaDelSitio(idCompra, idReclamo, grupo, compania);
        if (permisoIndividual != null) {
            DLFileEntryPermission.check(permisoIndividual, documento.getFolderId(), documento.getName(), ActionKeys.VIEW);
        }
        byte[] contenido = leerComparativaVinculada(idCompra, idReclamo, documento, checkerFuentes, null);
        DLFileEntry vigente = obtenerComparativaDelSitio(idCompra, idReclamo, grupo, compania);
        if (documento.getFileEntryId() != vigente.getFileEntryId() || !documento.getUuid().equals(vigente.getUuid())
                || documento.getVersion() != vigente.getVersion()) {
            throw new IllegalStateException("La comparativa del RP cambio durante la lectura.");
        }
        validarVinculoDocumentoVigente(idCompra, idReclamo);
        return contenido;
    }

    public void validarVinculoDocumentoVigente(int idCompra, int idReclamo) throws Exception {
        RequerimientoCompraReclamoPrestacional relacion = obtenerPorRequerimiento(idCompra);
        if (relacion == null || !relacion.isVinculado() || relacion.getBajaFecha() != null
                || relacion.getIdRequerimientoCompra() != idCompra
                || relacion.getIdReclamoPrestacionalInt() != idReclamo) {
            throw new IllegalStateException("El vinculo entre Compras y el RP cambio durante la lectura.");
        }
        ReclamoPrestacional reclamo = ReclamosPrestacionesServiceUtil.getReclamoPrestacional(idReclamo);
        if (reclamo == null || reclamo.getId_reclamo() != idReclamo || reclamo.getBaja_fecha() != null) {
            throw new IllegalStateException("El RP del documento ya no esta activo.");
        }
    }

    private byte[] resolverComparativaVinculada(int idCompra, int idReclamo,
            long grupo, long compania, PermissionChecker checker, ServiceContext actualizacion)
            throws Exception {
        DLFileEntry documento = obtenerComparativaDelSitio(idCompra, idReclamo, grupo, compania);
        if (checker == null) {
            throw new PrincipalException();
        }
        DLFileEntryPermission.check(checker, documento.getFolderId(), documento.getName(), ActionKeys.VIEW);
        return leerComparativaVinculada(idCompra, idReclamo, documento, checker, actualizacion);
    }

    private DLFileEntry obtenerComparativaDelSitio(int idCompra, int idReclamo, long grupo, long compania)
            throws Exception {
        DLFileEntry documento = DocumentoLibraryComprasHelper.obtenerComparativaReclamoPrestacional(
                idCompra, idReclamo, grupo);
        if (documento == null) {
            throw new RequerimientoCompraComparativaHelper.SinComparativaGuardadaException(
                    "No hay una comparativa disponible para imprimir.");
        }
        if (documento.getCompanyId() != compania) {
            throw new PrincipalException();
        }
        return documento;
    }

    private byte[] leerComparativaVinculada(int idCompra, int idReclamo, DLFileEntry documento,
            PermissionChecker checker, ServiceContext actualizacion) throws Exception {
        byte[] contenido;
        if (RectificacionComparativaRpHelper.esRectificacion(documento)) {
            contenido = DocumentoLibraryComprasHelper.leerContenidoDocumentLibrary(documento);
            RectificacionComparativaRpHelper.validarSello(documento, idCompra, idReclamo, contenido);
            DocumentoLibraryComprasHelper.validarPdfParaCorreoAutorizacion(contenido, documento.getTitle());
            RecuperacionDocumentoComparativaHelper.validarNumeroComparativaImpresa(contenido, idCompra);
            return contenido;
        }
        if (DocumentoLibraryComprasHelper.esComparativaRecuperada(documento)) {
            contenido = DocumentoLibraryComprasHelper.leerContenidoDocumentLibrary(documento);
            RecuperacionDocumentoComparativaHelper.validarVigenciaArchivada(documento, idCompra, idReclamo, contenido, false, checker);
            DocumentoLibraryComprasHelper.validarPdfParaCorreoAutorizacion(contenido, documento.getTitle());
            return contenido;
        }
        try {
            RequerimientoCompraComparativaHelper comparativas = new RequerimientoCompraComparativaHelper();
            RequerimientoCompra compra = comparativas.obtenerRequerimiento(idCompra);
            // Un archivo antiguo solo se reconstruye con todas las ofertas disponibles.
            contenido = new PdfServlet().crearPdfComparativa(compra, comparativas.cargar(compra), false);
        } catch (RequerimientoCompraComparativaHelper.SinComparativaGuardadaException historica) {
            contenido = DocumentoLibraryComprasHelper.leerContenidoDocumentLibrary(documento);
            if (contenido == null || contenido.length < 5
                    || contenido[0] != '%' || contenido[1] != 'P' || contenido[2] != 'D'
                    || contenido[3] != 'F' || contenido[4] != '-') {
                throw new Exception("La comparativa no contiene un PDF valido.", historica);
            }
            RecuperacionDocumentoComparativaHelper.validarNumeroComparativaImpresa(contenido, idCompra);
            return contenido;
        }

        if (actualizacion != null) {
            DocumentoLibraryComprasHelper.actualizarComparativaReclamoPrestacional(
                    idCompra, idReclamo, contenido, actualizacion, checker);
        }
        return contenido;
    }

    public byte[] imprimirComparativa(
            int idRequerimientoCompra,
            User user,
            ServiceContext serviceContext,
            PermissionChecker permissionChecker) throws Exception {

        return obtenerPdfComparativa(idRequerimientoCompra, user, serviceContext, permissionChecker, true);
    }

    public byte[] obtenerPdfComparativa(int idRequerimientoCompra, User user,
            ServiceContext serviceContext, PermissionChecker permissionChecker,
            boolean actualizarAdjunto) throws Exception {
        return obtenerPdfComparativa(idRequerimientoCompra, user, serviceContext, permissionChecker, actualizarAdjunto, false);
    }

    public byte[] obtenerPdfComparativa(int idRequerimientoCompra, User user,
            ServiceContext serviceContext, PermissionChecker permissionChecker,
            boolean actualizarAdjunto, boolean archivada) throws Exception {
        validarIdRequerimiento(idRequerimientoCompra);
        RequerimientoCompraReclamoPrestacional relacion =
                obtenerPorRequerimiento(idRequerimientoCompra);
        if (user == null || !PermissionUtil.userContainsRole(
                user, ConfiguracionComprasHelper.getRolAbmCompras())) {
            if (user == null || serviceContext == null || user.getUserId() != serviceContext.getUserId()
                    || (!PermissionUtil.userContainsRole(user, ConfiguracionComprasHelper.getRolViewCompras())
                        && !PermissionUtil.userContainsRole(user, ConfiguracionComprasHelper.getRolCotizarCompras())
                        && !PermissionUtil.userContainsRole(user, ConfiguracionComprasHelper.getRolAutorizarCompras()))) {
                throw new PrincipalException();
            }
            validarIdentidadConsulta(user, serviceContext.getScopeGroupId(), serviceContext.getCompanyId(), permissionChecker);
            if (relacion == null || !relacion.isVinculado()
                    || relacion.getIdRequerimientoCompra() != idRequerimientoCompra
                    || relacion.getBajaFecha() != null) {
                throw new IllegalArgumentException("No hay una comparativa disponible para imprimir.");
            }
            if (archivada || RequerimientoCompraReclamoPrestacionalServiceUtil.tieneRectificacionAdjudicado(idRequerimientoCompra)) {
                return consultarPdfRectificacion(idRequerimientoCompra, relacion.getIdReclamoPrestacionalInt(),
                        serviceContext, permissionChecker, archivada);
            }
            return leerComparativaDeConsulta(idRequerimientoCompra, relacion.getIdReclamoPrestacionalInt(),
                    serviceContext.getScopeGroupId(), serviceContext.getCompanyId(), null, permissionChecker);
        }
        if (relacion == null || !relacion.isVinculado()) {
            if (archivada) throw new IllegalArgumentException("No hay una comparativa archivada en un RP vinculado.");
            return new PdfServlet().crearComparativaCotizaciones(idRequerimientoCompra);
        }
        if (serviceContext == null || user.getUserId() != serviceContext.getUserId()) {
            throw new PrincipalException();
        }
        long grupo = serviceContext.getScopeGroupId();
        long compania = serviceContext.getCompanyId();
        validarIdentidadConsulta(user, grupo, compania, permissionChecker);
        int idReclamo = relacion.getIdReclamoPrestacionalInt();
        if (archivada || RequerimientoCompraReclamoPrestacionalServiceUtil.tieneRectificacionAdjudicado(idRequerimientoCompra)) {
            return consultarPdfRectificacion(idRequerimientoCompra, idReclamo, serviceContext, permissionChecker, archivada);
        }
        if (!actualizarAdjunto) {
            return leerComparativaDeConsulta(idRequerimientoCompra, idReclamo, grupo, compania, null, permissionChecker);
        }
        validarVinculoDocumentoVigente(idRequerimientoCompra, idReclamo);
        DLFileEntry adjunto = obtenerComparativaDelSitio(idRequerimientoCompra, idReclamo, grupo, compania);
        if (!DLFileEntryPermission.contains(permissionChecker, adjunto, ActionKeys.VIEW)
                || !DLFileEntryPermission.contains(permissionChecker, adjunto, ActionKeys.UPDATE)) {
            return leerComparativaDeConsulta(idRequerimientoCompra, idReclamo, grupo, compania, null, permissionChecker);
        }

        RequerimientoCompraReclamoPrestacionalTransaccion transaccion = null;
        try {
            transaccion = RequerimientoCompraReclamoPrestacionalServiceUtil
                    .abrirTransaccion();
            bloquearRequerimiento(transaccion, idRequerimientoCompra);
            relacion = transaccion.obtenerPorRequerimiento(idRequerimientoCompra);
            boolean vinculado = relacion != null && relacion.isVinculado();
            if (vinculado) {
                if (relacion.getIdRequerimientoCompra() != idRequerimientoCompra
                        || relacion.getBajaFecha() != null) {
                    throw new Exception("El vinculo de la comparativa con el RP no es valido.");
                }
                ReclamoPrestacional reclamo = ReclamosPrestacionesServiceUtil
                        .getReclamoPrestacional(relacion.getIdReclamoPrestacionalInt());
                if (reclamo == null
                        || reclamo.getId_reclamo() != relacion.getIdReclamoPrestacionalInt()
                        || reclamo.getBaja_fecha() != null) {
                    throw new Exception("El RP de la comparativa no existe o no esta activo.");
                }
            }

            // Generar despues del bloqueo evita sobrescribir con otra impresion atrasada.
            if (vinculado && transaccion.tieneRectificacionAdjudicado(idRequerimientoCompra)) {
                byte[] vigente = consultarPdfRectificacion(idRequerimientoCompra, relacion.getIdReclamoPrestacionalInt(),
                        serviceContext, permissionChecker, false);
                transaccion.commit();
                return vigente;
            }
            byte[] contenido = vinculado
                    ? resolverComparativaVinculada(idRequerimientoCompra, relacion.getIdReclamoPrestacionalInt(),
                            serviceContext.getScopeGroupId(), serviceContext.getCompanyId(),
                            permissionChecker, serviceContext)
                    : new PdfServlet().crearComparativaCotizaciones(idRequerimientoCompra);
            transaccion.commit();
            return contenido;
        } catch (Exception e) {
            if (transaccion != null) {
                try {
                    transaccion.rollback();
                } catch (Exception rollbackError) {
                    e.addSuppressed(rollbackError);
                }
            }
            throw e;
        } finally {
            if (transaccion != null) {
                transaccion.cerrar();
            }
        }
    }

    private byte[] consultarPdfRectificacion(int id, int rp, ServiceContext contexto,
            PermissionChecker checker, boolean archivada) throws Exception {
        validarVinculoDocumentoVigente(id, rp);
        byte[] contenido;
        if (archivada) {
            if (!RequerimientoCompraReclamoPrestacionalServiceUtil.tieneRectificacionAdjudicado(id)) {
                throw new IllegalArgumentException("La compra no tiene una rectificaci\u00f3n de adjudicatario.");
            }
            DLFileEntry archivo = obtenerComparativaDelSitio(id, rp, contexto.getScopeGroupId(), contexto.getCompanyId());
            DLFileEntryPermission.check(checker, archivo.getFolderId(), archivo.getName(), ActionKeys.VIEW);
            long idArchivo = archivo.getFileEntryId();
            String uuid = archivo.getUuid();
            double version = archivo.getVersion();
            contenido = RecuperacionDocumentoComparativaHelper.leerArchivoHistorico(archivo, id, rp, checker);
            if (RectificacionComparativaRpHelper.esRectificacion(archivo)) {
                RectificacionComparativaRpHelper.validarSello(archivo, id, rp, contenido);
            }
            DLFileEntry actual = obtenerComparativaDelSitio(id, rp, contexto.getScopeGroupId(), contexto.getCompanyId());
            if (actual.getFileEntryId() != idArchivo || uuid == null || !uuid.equals(actual.getUuid())
                    || actual.getVersion() != version) throw new IllegalStateException("El archivo del RP cambi\u00f3 durante la lectura.");
        } else {
            DLFileEntry archivo = DocumentoLibraryComprasHelper.obtenerComparativaReclamoPrestacional(id, rp, contexto.getScopeGroupId());
            if (archivo != null) {
                if (archivo.getCompanyId() != contexto.getCompanyId() || archivo.getGroupId() != contexto.getScopeGroupId()) {
                    throw new PrincipalException();
                }
            } else {
                validarPresupuestosDelSitio(id, contexto);
            }
            contenido = new PdfServlet().crearComparativaCotizaciones(id);
            if (RectificacionComparativaRpHelper.esRectificacion(archivo)) {
                byte[] rectificado = leerComparativaDeConsulta(id, rp, contexto.getScopeGroupId(), contexto.getCompanyId(), checker, checker);
                // Una adjudicacion posterior puede cambiar la grilla sin modificar el archivo del RP.
                if (DocumentoLibraryComprasHelper.mismoContenidoComparativa(rectificado, contenido)) contenido = rectificado;
            }
        }
        validarVinculoDocumentoVigente(id, rp);
        return contenido;
    }

    private void validarPresupuestosDelSitio(int id, ServiceContext contexto) throws Exception {
        List<RequerimientoCompraPresupuesto> presupuestos = BusquedaRequerimientoCompraServiceUtil.listarPresupuestos(id);
        if (presupuestos == null || presupuestos.isEmpty()) throw new PrincipalException();
        for (RequerimientoCompraPresupuesto p : presupuestos) {
            DocumentoLibraryComprasHelper.validarIdentidadAsociacionDocumento(p);
            if (!Integer.valueOf(id).equals(p.getIdRequerimiento()) || !p.isActivo() || !p.isPresupuestoPrestador()
                    || p.getDlGroupId().longValue() != contexto.getScopeGroupId()) throw new PrincipalException();
            DLFileEntry fuente = DLFileEntryLocalServiceUtil.getDLFileEntry(p.getDlFileEntryId().longValue());
            if (!DocumentoLibraryComprasHelper.coincideIdentidadAsociacionDocumento(p, fuente)
                    || fuente.getCompanyId() != contexto.getCompanyId()) throw new PrincipalException();
        }
    }

    public static RevisionesReclamo crearRevisionInicialCompra() {
        RevisionesReclamo revisionCompra = new RevisionesReclamo();
        revisionCompra.setId(-1 - new Random().nextInt(Integer.MAX_VALUE));
        revisionCompra.setEstado(RevisionesReclamo.ESTADOS.NUEVO);
        revisionCompra.setRevisionInicialCompra(true);
        revisionCompra.setFecha_revision(new Date());
        revisionCompra.setUsr_responsable_resolucion(
                "AUDITORIA DE PRESTACIONES MEDICAS");
        revisionCompra.setUsr_presente("AUDITORIA MEDICA");
        revisionCompra.setUsr_resolucion("AUTORIZADO");
        return revisionCompra;
    }

    public int crearYVincular(
            int idRequerimientoCompra,
            String tokenReserva,
            ReclamoPrestacional reclamo,
            User user) throws Exception {

        ServiceContext serviceContext = new ServiceContext();
        if (user != null) {
            serviceContext.setUserId(user.getUserId());
            serviceContext.setCompanyId(user.getCompanyId());
        }
        serviceContext.setScopeGroupId(
                ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper.getGrupoDocumentLibraryLegacy());
        return crearYVincular(
                idRequerimientoCompra, tokenReserva, reclamo, user,
                serviceContext);
    }

    public int crearYVincular(
            int idRequerimientoCompra,
            String tokenReserva,
            ReclamoPrestacional reclamo,
            User user,
            ServiceContext serviceContext) throws Exception {

        return crearYVincularInterno(
                idRequerimientoCompra, tokenReserva, reclamo, user,
                serviceContext, null);
    }

    public int crearYVincular(int idRequerimientoCompra, String tokenReserva,
            ReclamoPrestacional reclamo, User user, ServiceContext serviceContext,
            ReclamoPrestacionalCompraContexto contexto) throws Exception {
        return crearYVincularInterno(idRequerimientoCompra, tokenReserva, reclamo,
                user, serviceContext, contexto);
    }

    private int crearYVincularInterno(
            int idRequerimientoCompra,
            String tokenReserva,
            ReclamoPrestacional reclamo,
            User user,
            ServiceContext serviceContext,
            ReclamoPrestacionalCompraContexto contexto) throws Exception {

        validarIdRequerimiento(idRequerimientoCompra);
        validarToken(tokenReserva);

        if (reclamo == null) {
            throw new Exception(
                    "Debe informar el Reclamo Prestacional que se desea crear."
            );
        }

        String usuario =
                user != null
                        ? normalizarUsuario(user.getScreenName())
                        : "sistema";

        RequerimientoCompraReclamoPrestacionalTransaccion
                transaccion = null;
        DocumentoComprasCreado comparativaCreada = null;
        boolean commitInvocado = false;

        try {
            transaccion =
                    RequerimientoCompraReclamoPrestacionalServiceUtil.abrirTransaccion();

            bloquearRequerimiento(
                    transaccion,
                    idRequerimientoCompra
            );

            validarCicloBorrador(transaccion, idRequerimientoCompra, tokenReserva);
            RequerimientoCompraReclamoPrestacional relacion =
                    transaccion.obtenerPorRequerimiento(
                            idRequerimientoCompra
                    );

            if (relacion != null && relacion.isVinculado()) {
                int idReclamoExistente =
                        relacion.getIdReclamoPrestacionalInt();

                if (idReclamoExistente <= 0) {
                    throw new Exception(
                            "La relación figura vinculada, pero no contiene "
                                    + "un identificador válido de Reclamo Prestacional."
                    );
                }

                asegurarEstadoReclamoPrestacional(
                        transaccion,
                        idRequerimientoCompra,
                        usuario
                );

                transaccion.commit();
                return idReclamoExistente;
            }

            if (relacion == null) {
                reservarCreacion(
                        transaccion,
                        idRequerimientoCompra,
                        tokenReserva,
                        usuario
                );

                relacion =
                        transaccion.obtenerPorRequerimiento(
                                idRequerimientoCompra
                        );
            }

            validarReservaCompatible(
                    relacion,
                    tokenReserva,
                    usuario, transaccion
            );

            if (contexto != null) {
                validarReferenciasOrigen(transaccion, idRequerimientoCompra,
                        tokenReserva, reclamo, user, contexto);
            }

            boolean tieneComparativa =
                    !RequerimientoCompraComparativaServiceUtil
                            .listar(idRequerimientoCompra).isEmpty();
            if (tieneComparativa
                    && (user == null || serviceContext == null
                        || serviceContext.getUserId() != user.getUserId())) {
                throw new Exception(
                        "No se pudo identificar al usuario del adjunto de la comparativa.");
            }

            List<RevisionesReclamo> revisionesOriginales =
                    reclamo.getRevisiones();
            ReclamoPrestacional.ESTADOSEVALUACIONRECLAMO evaluacionOriginal =
                    reclamo.getEstadoResolucionAutorizada();
            List<RevisionesReclamo> revisionesParaGuardar =
                    new ArrayList<RevisionesReclamo>();
            if (revisionesOriginales != null) {
                revisionesParaGuardar.addAll(revisionesOriginales);
            }

            RevisionesReclamo revisionCompra = crearRevisionInicialCompra();
            for (int i = revisionesParaGuardar.size() - 1; i >= 0; i--) {
                RevisionesReclamo revision = revisionesParaGuardar.get(i);
                if (revision != null && revision.isRevisionInicialCompra()) {
                    revisionCompra.setId(revision.getId());
                    revisionesParaGuardar.remove(i);
                }
            }
            revisionesParaGuardar.add(revisionCompra);

            int idReclamo;
            try {
                reclamo.setRevisiones(revisionesParaGuardar);
                idReclamo = transaccion.insertarReclamoPrestacional(
                        reclamo,
                        user
                );
            } finally {
                // Preservar el borrador para los reintentos del alta.
                reclamo.setRevisiones(revisionesOriginales);
                reclamo.setEstadoResolucionAutorizada(evaluacionOriginal);
            }

            if (idReclamo <= 0) {
                throw new Exception(
                        "La inserción no devolvió un identificador válido "
                                + "de Reclamo Prestacional."
                );
            }

            if (tieneComparativa) {
                byte[] contenido = new PdfServlet()
                        .crearComparativaCompraComoAdjunto(idRequerimientoCompra);
                comparativaCreada = DocumentoLibraryComprasHelper
                        .crearComparativaReclamoPrestacional(
                                idRequerimientoCompra, idReclamo, contenido,
                                serviceContext);
            }

            transaccion.guardarObservacionEstadoReclamo(
                    idReclamo,
                    reclamo.getEstado(),
                    "Requerimiento ID #" + idRequerimientoCompra
            );

            finalizarCreacion(
                    transaccion,
                    idRequerimientoCompra,
                    tokenReserva,
                    idReclamo,
                    usuario
            );

            RequerimientoCompraReclamoPrestacional relacionFinal =
                    transaccion.obtenerPorRequerimiento(
                            idRequerimientoCompra
                    );

            if (relacionFinal == null
                    || !relacionFinal.isVinculado()
                    || relacionFinal.getIdReclamoPrestacionalInt()
                    != idReclamo) {

                throw new Exception(
                        "El Reclamo Prestacional fue insertado, pero la "
                                + "relación con el requerimiento no quedó confirmada."
                );
            }

            asegurarEstadoReclamoPrestacional(
                    transaccion,
                    idRequerimientoCompra,
                    usuario
            );

            commitInvocado = true;
            transaccion.commit();
            return idReclamo;

        } catch (Exception e) {
            boolean rollbackConfirmado = transaccion == null;
            if (transaccion != null) {
                try {
                    transaccion.rollback();
                    rollbackConfirmado = !commitInvocado;
                } catch (Exception rollbackError) {
                    e.addSuppressed(rollbackError);
                }
            }

            if (comparativaCreada != null) {
                if (!rollbackConfirmado) {
                    throw new Exception(
                            "No se pudo confirmar el guardado del RP. "
                                    + "Consulte el requerimiento antes de reintentar; "
                                    + "la comparativa se conservó.", e);
                }
                try {
                    DocumentoLibraryComprasHelper
                            .eliminarDocumentoCreado(comparativaCreada);
                } catch (Exception cleanupError) {
                    e.addSuppressed(cleanupError);
                    throw new Exception(
                            "El alta del RP fue revertida, pero no se pudo retirar "
                                    + "la comparativa. Informe a Sistemas antes de reintentar.", e);
                }
            }

            throw e;

        } finally {
            if (transaccion != null) {
                transaccion.cerrar();
            }
        }
    }


    private void validarReferenciasOrigen(
            RequerimientoCompraReclamoPrestacionalTransaccion transaccion,
            int idRequerimiento, String token, ReclamoPrestacional reclamo, User user,
            ReclamoPrestacionalCompraContexto contexto) throws Exception {
        if (user == null || contexto.getIdRequerimientoCompra() != idRequerimiento
                || !contexto.coincideNonce(token)
                || !contexto.perteneceAUsuario(user.getScreenName())
                || !contexto.estaVigente(System.currentTimeMillis())
                || !contexto.esBorradorEnEdicion(reclamo)
                || contexto.getCantidadDetallesOrigen() <= 0) {
            throw new Exception("No se pudo verificar la identidad del borrador y sus detalles de Compras.");
        }
        RequerimientoCompra requerimiento = transaccion.getRequerimientoCompra(idRequerimiento);
        ReclamoPrestacionalCompraPrecargaHelper.validarRequerimientoOrigen(
                requerimiento, contexto, reclamo);
        contexto.validarDetallesOrigen(requerimiento.getDetalles());
        ReclamoPrestacionalCompraPrecargaHelper.validarRecuperablesParaGuardar(
                requerimiento, reclamo.getPrestaciones());
        java.util.Set<Integer> detalles = new java.util.HashSet<Integer>();
        if (reclamo.getPrestaciones() == null || reclamo.getPrestaciones().isEmpty()) {
            throw new Exception("El borrador no conserva prestaciones para confirmar.");
        }
        for (int i = 0; i < reclamo.getPrestaciones().size(); i++) {
            PrestacionesReclamo prestacion = reclamo.getPrestaciones().get(i);
            if (prestacion == null) {
                throw new Exception("El borrador contiene una prestacion sin identidad.");
            }
            Integer idDetalle = contexto.getIdDetalleOrigen(prestacion.getIdRegistro());
            if (idDetalle == null || !detalles.add(idDetalle)) {
                throw new Exception("El borrador contiene un detalle de origen desconocido o duplicado.");
            }
            RequerimientoCompraDetalle origen = ReclamoPrestacionalCompraPrecargaHelper
                    .encontrarDetalleOrigen(requerimiento, idDetalle.intValue());
            if (PrestacionesReclamo.ESTADOS.BAJA.equals(prestacion.getEstado())) {
                continue;
            }
            if (prestacion.getId_medicamento() > 0) {
                if (!origen.tieneMedicamento()
                        || prestacion.getId_medicamento() != origen.getIdMedicamentoInt()
                        || prestacion.getId_prestacion() > 0) {
                    throw new Exception("La prestacion no conserva la referencia de medicamento del detalle.");
                }
                continue;
            }
            Nomenclador canonico = transaccion.obtenerNomencladorCanonico(prestacion.getId_prestacion());
            if (origen.tieneNomenclador()
                    && prestacion.getId_prestacion() == origen.getIdPrestacionInt()) {
                ReclamoPrestacionalCompraPrecargaHelper.validarReferenciaPersistida(origen, canonico);
            } else {
                List<SectorNomencladorCompra> configuracion = NomencladorCompraBusquedaHelper
                        .resolverConfiguracion(requerimiento.getIdSector().intValue(),
                                origen.getIdTipoPrestacion(), transaccion);
                if (!NomencladorCompraBusquedaHelper.esNomencladorConfigurado(configuracion, canonico)) {
                    throw new Exception("La nueva referencia no pertenece al nomenclador configurado del detalle.");
                }
            }
            if (canonico == null || canonico.getId_prestacion() != prestacion.getId_prestacion()
                    || canonico.getCodigo() == null || !canonico.getCodigo().trim().equals(
                        prestacion.getCodigoPrestacion() != null ? prestacion.getCodigoPrestacion().trim() : "")) {
                throw new Exception("La referencia tecnica del borrador ya no coincide con el nomenclador canonico.");
            }
        }
    }

    public void recuperarBajaAnterior(int idRequerimiento, int idReclamo, int estadoRevisado,
            String usuario) throws Exception {
        if (idRequerimiento <= 0 || idReclamo <= 0 || estadoRevisado <= 0
                || usuario == null || usuario.trim().length() == 0) {
            throw new IllegalArgumentException("Faltan los datos del requerimiento o del RP dado de baja.");
        }
        RequerimientoCompraReclamoPrestacionalTransaccion tx =
                RequerimientoCompraReclamoPrestacionalServiceUtil.abrirTransaccion();
        try {
            // Bloquea el RP, el vínculo y la cabecera que corresponden a esta compra.
            bloquearRequerimiento(tx, idRequerimiento);
            RequerimientoCompraReclamoPrestacional vinculo = tx.obtenerPorRequerimiento(idRequerimiento);
            Map<String,Object> cabecera = tx.obtenerCabeceraReserva(idRequerimiento);
            if (vinculo == null || !vinculo.isBaja() || vinculo.getIdReclamoPrestacionalInt() != idReclamo
                    || cabecera == null || !Integer.valueOf(estadoRevisado).equals(cabecera.get("estado"))) {
                throw new IllegalStateException("El estado o el vínculo con el RP cambió. Vuelva a consultar la compra.");
            }
            tx.recuperarBajaAnterior(idRequerimiento, idReclamo, usuario);
            tx.commit();
        } catch (Exception e) {
            try {
                tx.rollback();
            } catch (Exception fallo) {
                e.addSuppressed(fallo);
            }
            throw e;
        } finally {
            tx.cerrar();
        }
    }

    public void borrarReclamoPrestacional(int idReclamo, User user) throws Exception {
        if (idReclamo <= 0 || user == null || WebKeysCompras.isEmpty(user.getScreenName())) {
            throw new Exception("No se pudo identificar el reclamo y el usuario de la baja.");
        }
        RequerimientoCompraReclamoPrestacionalTransaccion transaccion =
                RequerimientoCompraReclamoPrestacionalServiceUtil.abrirTransaccion();
        try {
            // Mismo orden que la reserva y la OC: requerimiento (advisory), RP, vinculo, cabecera.
            Integer idRequerimiento = transaccion.buscarRequerimientoPorRP(idReclamo);
            if (idRequerimiento != null) {
                bloquearRequerimiento(transaccion, idRequerimiento.intValue());
            }
            if (transaccion.bloquearReclamoPrestacional(idReclamo) != null) {
                throw new IllegalStateException("El Reclamo Prestacional ya fue dado de baja.");
            }
            List<RequerimientoCompraReclamoPrestacional> anteriores =
                    transaccion.obtenerVinculosPorRPForUpdate(idReclamo);
            if (anteriores.size() != (idRequerimiento == null ? 0 : 1)) {
                throw new IllegalStateException("El vinculo con Compras cambio. Vuelva a consultar el reclamo.");
            }
            if (!anteriores.isEmpty()) {
                RequerimientoCompraReclamoPrestacional vinculo = anteriores.get(0);
                if (!vinculo.isVinculado() || vinculo.getIdRequerimientoCompra() != idRequerimiento.intValue()
                        || vinculo.getBajaFecha() != null || vinculo.getBajaUsr() != null
                        || vinculo.getTokenReserva() != null || vinculo.getUltimoError() != null) {
                    throw new IllegalStateException("El vinculo con Compras requiere reconciliacion antes de la baja.");
                }
            }
            if (transaccion.borrarReclamoPrestacional(idReclamo, user.getScreenName()) != 1) {
                throw new Exception("La baja del Reclamo Prestacional no fue confirmada.");
            }
            java.sql.Timestamp fechaBaja = transaccion.bloquearReclamoPrestacional(idReclamo);
            if (fechaBaja == null) {
                throw new Exception("El Reclamo Prestacional no confirmo su fecha de baja.");
            }
            List<RequerimientoCompraReclamoPrestacional> actuales =
                    transaccion.obtenerVinculosPorRPForUpdate(idReclamo);
            for (int i = 0; i < anteriores.size(); i++) {
                RequerimientoCompraReclamoPrestacional anterior = anteriores.get(i);
                RequerimientoCompraReclamoPrestacional actual = buscarVinculo(
                        actuales, anterior.getIdRequerimientoCompra());
                if (actual != null && WebKeysCompras.VINCULO_RECLAMO_BAJA.equals(actual.getEstado())
                        && actual.getBajaFecha() != null
                        && fechaBaja.equals(actual.getBajaFecha())
                        && actual.getTokenReserva() == null) {
                    continue;
                }
                if (actual == null || !anterior.getEstado().equals(actual.getEstado())) {
                    throw new Exception("El vinculo con Compras cambio durante la baja del reclamo.");
                }
                actual.setEstado(WebKeysCompras.VINCULO_RECLAMO_BAJA);
                actual.setTokenReserva(null);
                if (transaccion.guardarBajaVinculo(actual, fechaBaja, user.getScreenName(),
                        anterior.getEstado()) != 1) {
                    throw new Exception("No se pudo sincronizar la baja con Compras.");
                }
            }
            List<RequerimientoCompraReclamoPrestacional> finales =
                    transaccion.obtenerVinculosPorRPForUpdate(idReclamo);
            for (int i = 0; i < anteriores.size(); i++) {
                RequerimientoCompraReclamoPrestacional anterior = anteriores.get(i);
                RequerimientoCompraReclamoPrestacional finalizado = buscarVinculo(
                        finales, anterior.getIdRequerimientoCompra());
                if (!WebKeysCompras.VINCULO_RECLAMO_BAJA.equals(finalizado.getEstado())
                        || !fechaBaja.equals(finalizado.getBajaFecha())
                        || finalizado.getTokenReserva() != null
                        || !user.getScreenName().equals(finalizado.getBajaUsr())) {
                    throw new Exception("La baja del vinculo no confirmo fecha, auditoria y estado.");
                }
                String estados = transaccion.getConfiguracionCompra(ConfiguracionComprasHelper.CONFIG_ESTADOS_IDS);
                transaccion.reabrirPorBajaRp(anterior.getIdRequerimientoCompra(), idReclamo,
                        user.getScreenName(), ConfiguracionComprasHelper.resolverEstado("RECLAMO_RP", estados),
                        ConfiguracionComprasHelper.resolverEstado("A_COTIZAR", estados));
            }
            transaccion.commit();
        } catch (Exception e) {
            try {
                transaccion.rollback();
            } catch (Exception rollbackError) {
                e.addSuppressed(rollbackError);
            }
            throw e;
        } finally {
            transaccion.cerrar();
        }
    }

    private RequerimientoCompraReclamoPrestacional buscarVinculo(
            List<RequerimientoCompraReclamoPrestacional> vinculos, int idRequerimiento)
            throws Exception {
        for (int i = 0; i < vinculos.size(); i++) {
            RequerimientoCompraReclamoPrestacional vinculo = vinculos.get(i);
            if (vinculo.getIdRequerimientoCompra() == idRequerimiento) {
                return vinculo;
            }
        }
        throw new Exception("No se pudo releer el vinculo del reclamo con Compras.");
    }

    public void finalizarCreacion(int id,String token,int reclamo,String usuario)throws Exception {
        RequerimientoCompraReclamoPrestacionalTransaccion tx=null;
        try{tx=RequerimientoCompraReclamoPrestacionalServiceUtil.abrirTransaccion();
            finalizarCreacionEnTransaccion(tx,id,token,reclamo,usuario);tx.commit();
        }catch(Exception e){if(tx!=null)try{tx.rollback();}catch(Exception r){e.addSuppressed(r);}throw e;}
        finally{if(tx!=null)tx.cerrar();}
    }

    public void reservarCreacion(
            int idRequerimientoCompra,
            String tokenReserva,
            String usuario) throws Exception {

        validarIdRequerimiento(idRequerimientoCompra);
        validarToken(tokenReserva);

        RequerimientoCompraReclamoPrestacionalTransaccion
                transaccion = null;

        try {
            transaccion =
                    RequerimientoCompraReclamoPrestacionalServiceUtil.abrirTransaccion();

            bloquearRequerimiento(
                    transaccion,
                    idRequerimientoCompra
            );

            validarCicloBorrador(transaccion, idRequerimientoCompra, tokenReserva);
            RequerimientoCompraReclamoPrestacional relacion =
                    transaccion.obtenerPorRequerimiento(
                            idRequerimientoCompra
                    );

            if (relacion != null && relacion.isVinculado()) {
                transaccion.commit();
                return;
            }

            if (relacion != null) {
                validarReservaCompatible(
                        relacion,
                        tokenReserva,
                        usuario, transaccion
                );

                transaccion.commit();
                return;
            }

            reservarCreacion(
                    transaccion,
                    idRequerimientoCompra,
                    tokenReserva,
                    usuario
            );

            relacion =
                    transaccion.obtenerPorRequerimiento(
                            idRequerimientoCompra
                    );

            validarReservaCompatible(
                    relacion,
                    tokenReserva,
                    usuario, transaccion
            );

            transaccion.commit();

        } catch (Exception e) {
            if (transaccion != null) {
                try {
                    transaccion.rollback();
                } catch (Exception rollbackError) {
                    e.addSuppressed(rollbackError);
                }
            }

            throw e;

        } finally {
            if (transaccion != null) {
                transaccion.cerrar();
            }
        }
    }

    private void reservarCreacion(
            RequerimientoCompraReclamoPrestacionalTransaccion transaccion,
            int idRequerimientoCompra,
            String tokenReserva,
            String usuario) throws Exception {

        if (!transaccion.reservarCreacion(
                idRequerimientoCompra,
                tokenReserva,
                normalizarUsuario(usuario)
        )) {
            throw new Exception(
                    "No se pudo reservar la creación del Reclamo Prestacional."
            );
        }
    }

    private void finalizarCreacion(
            RequerimientoCompraReclamoPrestacionalTransaccion transaccion,
            int idRequerimientoCompra,
            String tokenReserva,
            int idReclamoPrestacional,
            String usuario) throws Exception {

        if (!transaccion.finalizarCreacion(
                idRequerimientoCompra,
                tokenReserva,
                idReclamoPrestacional,
                normalizarUsuario(usuario)
        )) {
            throw new Exception(
                    "No se pudo finalizar la relación con el Reclamo Prestacional."
            );
        }
    }

    private void bloquearRequerimiento(
            RequerimientoCompraReclamoPrestacionalTransaccion transaccion,
            int idRequerimientoCompra) throws Exception {

        if (!transaccion.bloquearRequerimiento(
                idRequerimientoCompra
        )) {
            throw new Exception(
                    "No se pudo bloquear transaccionalmente la creación "
                            + "del Reclamo Prestacional."
            );
        }
    }

    private void asegurarEstadoReclamoPrestacional(
            RequerimientoCompraReclamoPrestacionalTransaccion transaccion,
            int idRequerimientoCompra,
            String usuario) throws Exception {

        String estados = transaccion.getConfiguracionCompra(ConfiguracionComprasHelper.CONFIG_ESTADOS_IDS);
        int estadoActual = transaccion.getEstadoRequerimientoForUpdate(idRequerimientoCompra);
        int destino = ConfiguracionComprasHelper.resolverEstado("RECLAMO_RP", estados);
        if (estadoActual == destino
                || estadoActual == ConfiguracionComprasHelper.resolverEstado("PARA_AUTORIZAR", estados)
                || estadoActual == ConfiguracionComprasHelper.resolverEstado("AUTORIZADO", estados)) return;
        if (!ConfiguracionComprasHelper.resolverTransicionEstado(estadoActual, destino,
                transaccion.getConfiguracionCompra("COMPRAS_TRANSICIONES_ESTADO"), estados)) {
            throw new Exception("El requerimiento vinculado no puede pasar a RECLAMO (RP) desde su estado actual.");
        }
        transaccion.cambiarEstado(idRequerimientoCompra, destino, normalizarUsuario(usuario));
        if (transaccion.getEstadoRequerimientoForUpdate(idRequerimientoCompra) != destino) {
            throw new Exception("El requerimiento no confirmo el estado RECLAMO (RP).");
        }
    }

    private boolean reservaIntegra(RequerimientoCompraReclamoPrestacional relacion) {
        return relacion != null && relacion.isReservado() && relacion.getIdReclamoPrestacional() == null
                && relacion.getBajaFecha() == null && relacion.getBajaUsr() == null
                && relacion.getUltimoError() == null && relacion.getReservaFecha() != null;
    }

    private void validarReservaCompatible(
            RequerimientoCompraReclamoPrestacional relacion,
            String tokenReserva,String usuario,RequerimientoCompraReclamoPrestacionalTransaccion tx) throws Exception {

        if (relacion == null) {
            throw new Exception(
                    "La reserva del Reclamo Prestacional no pudo ser recuperada."
            );
        }

        if (relacion.isVinculado()) {
            return;
        }

        if (relacion.isError()) {
            throw new Exception(
                    "El Reclamo Prestacional fue creado, pero su vinculación "
                            + "requiere reconciliación."
            );
        }

        if (!reservaIntegra(relacion)) {
            throw new Exception(
                    "La relación del requerimiento posee un estado incompatible "
                            + "con la creación del Reclamo Prestacional."
            );
        }

        if (WebKeysCompras.isEmpty(relacion.getTokenReserva())
                || !relacion.getTokenReserva().equals(tokenReserva)) {
            throw new Exception(
                    "Ya existe otra creación de Reclamo Prestacional "
                            + "en proceso para este requerimiento."
            );
        }

        String usuarioReserva =
                WebKeysCompras.trimToNull(relacion.getAltaUsr());

        if (usuarioReserva == null) {
            usuarioReserva =
                    WebKeysCompras.trimToNull(relacion.getModiUsr());
        }

        String usuarioActual = tx.resolverUsuarioAuditoria(usuario);

        if (usuarioReserva != null
                && !usuarioReserva.equals(usuarioActual)) {
            throw new Exception(
                    "La reserva del Reclamo Prestacional pertenece a otro usuario."
            );
        }
    }

    private List<Integer> normalizarIdsRequerimientos(
            List<Integer> idsRequerimientos) {

        List<Integer> resultado = new ArrayList<Integer>();

        for (int i = 0;
             idsRequerimientos != null && i < idsRequerimientos.size();
             i++) {

            Integer id = idsRequerimientos.get(i);

            if (id != null && id.intValue() > 0) {
                resultado.add(id);
            }
        }

        return resultado;
    }

private void validarIdRequerimiento(
            int idRequerimientoCompra) throws Exception {

        if (idRequerimientoCompra <= 0) {
            throw new Exception(
                    "Debe informar el requerimiento de compra."
            );
        }
    }

    private void validarToken(String token)throws Exception {
        String normalizado=EditarRequerimientoCompraHelper.normalizarUsuarioAuditoria(token);
        if(normalizado==null||normalizado.length()>64)
            throw new Exception("No se pudo validar el contexto de creacion del Reclamo Prestacional.");
    }

    private String normalizarUsuario(String usuario) {
        return EditarRequerimientoCompraHelper.normalizarUsuarioAuditoria(usuario);
    }

    private String limitarError(String error,RequerimientoCompraReclamoPrestacionalTransaccion tx)throws Exception {
        String clave="COMPRAS_RP_MAX_ERROR";
        int max=ConfiguracionComprasHelper.parsearEntero(clave,tx.getConfiguracionCompra(clave),false);
        String valor=EditarRequerimientoCompraHelper.normalizarUsuarioAuditoria(error);
        if(valor==null)valor=ConfiguracionComprasHelper.exigirValor("COMPRAS_RP_ERROR_DEFECTO",tx.getConfiguracionCompra("COMPRAS_RP_ERROR_DEFECTO"));
        int fin=0,caracteres=0;
        while(fin<valor.length()&&caracteres<max){
            char c=valor.charAt(fin++);
            if(c>=0xD800&&c<=0xDBFF&&fin<valor.length()&&valor.charAt(fin)>=0xDC00&&valor.charAt(fin)<=0xDFFF)fin++;
            caracteres++;
        }
        return valor.substring(0,fin);
    }
}
