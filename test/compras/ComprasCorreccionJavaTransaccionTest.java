import ar.com.ospim.autorizaciones.beans.Nomenclador;
import ar.com.ospim.compras.requerimientos.beans.*;
import ar.com.ospim.compras.requerimientos.helper.EditarRequerimientoCompraHelper;
import ar.com.ospim.compras.requerimientos.service.*;
import java.lang.reflect.*;
import java.math.BigDecimal;
import java.sql.*;
import java.util.*;

/** Ejecuta el Helper real y su JDBC real con conexion simulada; no usa DB ni UI. */
public class ComprasCorreccionJavaTransaccionTest {
    private static int pruebas;
    private static void probarAltaRenglonCotizacion(Field buscar, Field editar) throws Exception {
        EditarRequerimientoCompraHelper helper = new EditarRequerimientoCompraHelper();
        Estado e = nuevo(445, 11503, 3);
        e.requerimiento.setEstado(2);
        e.requerimiento.setSectorDescripcion("PRESTACIONES MEDICAS");
        e.requerimiento.setAltaFecha(Timestamp.valueOf("2026-12-01 10:00:00"));
        e.origen.setIdTipoPrestacion(null);
        e.bajaArchivada = e.origen;
        e.requerimiento.getDetalles().clear();
        e.configuracionAutomatico.put("COMPRAS_CONCEPTOS_AUTOMATICOS","1=10609;2=11503;3=0;4=0;5=10609;6=10609");
        e.configuracionAutomatico.put("COMPRAS_RUBROS_CONCEPTO_AUTOMATICO","1=0;2=0;3=0;4=0;5=0;6=0");
        e.configuracionAutomatico.put("COMPRAS_CANTIDAD_CONCEPTO_AUTOMATICO","1");
        instalar(e,buscar,editar);
        String revision = ar.com.ospim.compras.requerimientos.helper.NotificarCotizacionPrestadorHelper.revisionPrestadores(e.requerimiento);
        boolean rechazo = false;
        try { helper.guardarAltaRenglonCotizacion(1388,null,445,"Flete","anterior","prueba"); }
        catch (Exception esperado) { rechazo = true; }
        comprobar(rechazo && e.commits==0 && e.detallesEscritos==0,
                "La reposicion desactualizada no toca el detalle ni su respaldo");
        int nuevo = helper.guardarAltaRenglonCotizacion(1388,null,445,"Restaurar flete",revision,"prueba");
        comprobar(nuevo==900 && e.commits==1 && Integer.valueOf(445).equals(e.registroCambioRenglon.get(Integer.valueOf(2)))
                && "REPOSICION".equals(e.registroCambioRenglon.get(Integer.valueOf(6)))
                && e.parametrosDetalle.get(Integer.valueOf(3))==null
                && Integer.valueOf(11503).equals(e.parametrosDetalle.get(Integer.valueOf(4))),
                "Flete automatico con rubro nulo vuelve con nueva identidad y conserva la baja como origen");
        rechazo = false;
        try { helper.guardarAltaRenglonCotizacion(1388,null,446,"Otra baja",revision,"prueba"); }
        catch (Exception esperado) { rechazo = true; }
        comprobar(rechazo && e.commits==1 && e.detallesEscritos==1,
                "Una baja que no pertenece a la seleccion manual queda sin restaurar");
        RequerimientoCompraDetalle entrada = seleccionNueva(e);
        entrada.setId(null);
        entrada.setIdTipoPrestacion(Integer.valueOf(8));
        nuevo = helper.guardarAltaRenglonCotizacion(1388,entrada,0,"Agregar renglon",revision,"prueba");
        comprobar(nuevo==900 && e.commits==2 && Integer.valueOf(0).equals(e.registroCambioRenglon.get(Integer.valueOf(2)))
                && "ALTA".equals(e.registroCambioRenglon.get(Integer.valueOf(6)))
                && entrada.getIdPrestador()==null && entrada.getPrecioUnitarioEstimado()==null,
                "Un renglon comercial nuevo queda registrado sin precio ni prestador heredados");
    }

    public static void main(String[] args) throws Exception {
        Field buscar = BusquedaRequerimientoCompraServiceUtil.class.getDeclaredField("instance");
        Field editar = EditarRequerimientoCompraServiceUtil.class.getDeclaredField("instance");
        buscar.setAccessible(true); editar.setAccessible(true);
        Object anteriorBusqueda = buscar.get(null); Object anteriorEdicion = editar.get(null);
        try {
            probarAltaRenglonCotizacion(buscar, editar);
            Estado e = nuevo(445,10415,3); instalar(e,buscar,editar);
            int id = new EditarRequerimientoCompraHelper().corregirItem(copiar(e.origen),"prueba");
            comprobar(id==445 && e.detallesEscritos==0 && e.comparativasEscritas==0,
                    "445 historico tipo3 es no-op sin UPDATE aun con politica nueva15");
            comprobar(e.matricesLeidas==0 && "HISTORICO".equals(e.origen.getDescripcionNomenclador()),
                    "No-op conserva snapshots y no revalida matriz nueva");
            comprobar(e.origen.getPrecioTotalEstimadoInformado().compareTo(new BigDecimal("77.00"))==0,
                    "No-op conserva total informado explicitamente");
            comprobar(e.commits==1 && e.rollbacks==0 && e.cerrada && e.llamadasReglaSQL==0,
                    "No-op cierra su TX sin CALL de correccion legacy");

            e=nuevo(445,11503,3); instalar(e,buscar,editar);
            id=new EditarRequerimientoCompraHelper().corregirItem(copiar(e.origen),"prueba");
            comprobar(id==445&&e.origen.getIdPrestacionInt()==11503&&e.detallesEscritos==0
                    &&e.comparativasEscritas==0&&e.matricesLeidas==0&&e.commits==1
                    &&"HISTORICO".equals(e.origen.getDescripcionNomenclador())
                    &&new BigDecimal("77.00").equals(e.origen.getPrecioTotalEstimadoInformado()),
                    "Actual QA445 canonico11503 tipo3 es no-op y conserva snapshots e importes sin reclasificar historicos10415");

            e=nuevo(445,11503,3);e.origen.setIdTipoPrestacion(null);
            e.origen.setPrecioUnitarioEstimado(null);e.origen.setPrecioTotalEstimado(null);
            e.configuracionAutomatico.put("COMPRAS_CONCEPTOS_AUTOMATICOS","1=10609;2=11503;3=0;4=0;5=10609;6=10609");
            e.configuracionAutomatico.put("COMPRAS_RUBROS_CONCEPTO_AUTOMATICO","1=0;2=0;3=0;4=0;5=0;6=0");
            e.configuracionAutomatico.put("COMPRAS_CANTIDAD_CONCEPTO_AUTOMATICO","1");instalar(e,buscar,editar);
            EditarRequerimientoCompraServiceUtil.Transaccion automatica=EditarRequerimientoCompraServiceUtil.abrirTransaccion();
            try{
                Method asegurar=EditarRequerimientoCompraHelper.class.getDeclaredMethod("asegurarConceptoAutomatico",
                        RequerimientoCompra.class,Integer.TYPE,EditarRequerimientoCompraServiceUtil.Transaccion.class,String.class);
                asegurar.setAccessible(true);asegurar.invoke(new EditarRequerimientoCompraHelper(),e.requerimiento,Integer.valueOf(1388),automatica,"prueba");
                comprobar(e.lecturasDetallesAutomaticos==1&&e.intentosInsertarAutomatico==0&&e.detallesEscritos==0
                        &&e.requerimiento.getDetalles().size()==1&&e.origen.getIdPrestacionInt()==11503
                        &&e.origen.getIdTipoNomencladorInt()==3&&e.origen.getIdTipoPrestacion()==null
                        &&e.commits==0&&!e.cerrada&&e.matricesLeidas==0,
                        "Automatico11503 configurado acepta fila compatible ya creada por trigger sin duplicar ni cambiar TX caller");
            }finally{automatica.cerrar();}

            e=nuevo(446,11452,10); instalar(e,buscar,editar);
            id=new EditarRequerimientoCompraHelper().corregirItem(copiar(e.origen),"prueba");
            comprobar(id==446 && e.detallesEscritos==0 && e.matricesLeidas==0,
                    "446 historico tipo10 conserva identidad sin politica retroactiva");

            e=nuevo(446,2573,3); instalar(e,buscar,editar);
            id=new EditarRequerimientoCompraHelper().corregirItem(copiar(e.origen),"prueba");
            comprobar(id==446 && e.origen.getIdPrestacionInt()==2573 && e.detallesEscritos==0,
                    "Correccion externa autorizada2573 permanece intacta");

            e=nuevo(445,10415,3); instalar(e,buscar,editar);
            RequerimientoCompraDetalle entrada=copiar(e.origen);entrada.setCantidad(Integer.valueOf(2));
            id=new EditarRequerimientoCompraHelper().corregirItem(entrada,"prueba");
            comprobar(id==445 && e.detallesEscritos==1 && e.commits==1,
                    "Cambio de cantidad usa UPDATE crudo confirmado");
            comprobar(new BigDecimal("20.00").compareTo((BigDecimal)e.parametrosDetalle.get(Integer.valueOf(5)))==0,
                    "Total se calcula en Java con cantidad nueva y precio persistido");
            comprobar("HISTORICO".equals(e.parametrosDetalle.get(Integer.valueOf(8)))
                    && !e.sqlDetalle.contains("precio_unitario_estimado =")
                    && !e.sqlDetalle.contains("id_prestador =") && !e.sqlDetalle.contains("observaciones ="),
                    "Correccion conserva snapshot, unitario, adjudicacion y observaciones");
            comprobar(e.eventos.indexOf("LOCK_REQUERIMIENTO_DETALLES") >= 0
                    && e.eventos.indexOf("LOCK_REQUERIMIENTO_DETALLES") < e.eventos.indexOf("LOCK_COMPARATIVAS"),
                    "Conserva orden de locks RP cabecera detalle y comparativas");

            e=nuevo(445,10415,3); e.comparativa.add(Integer.valueOf(10415)); instalar(e,buscar,editar);
            e.configuracionAutomatico.put("COMPRAS_TIPO_NOMENCLADOR_FARMACIA", "9");
            e.origen.setCodigoNomenclador("NUEVO");
            e.origen.setDescripcionNomenclador("NUEVA");
            entrada=seleccionNueva(e); id=new EditarRequerimientoCompraHelper().corregirItem(entrada,"prueba");
            comprobar(id==445 && e.comparativasEscritas==1 && e.detallesEscritos==1
                    && e.llamadasReglaSQL==0 && e.commits==1,
                    "Seleccion nueva tipo15 autorizada coordina comparativa y detalle sin funcion de negocio");

            // Dos productos con el mismo nombre pueden tener presentaciones y troqueles diferentes.
            e=nuevo(445,10415,15);
            e.configuracionAutomatico.put("COMPRAS_TIPO_NOMENCLADOR_FARMACIA", "15");
            e.origen.setCodigoNomenclador("100001");
            e.origen.setDescripcionNomenclador("SEMAGLUTIDA");
            e.canonicos.put(Integer.valueOf(10415), nom(10415, 15, "100001", "SEMAGLUTIDA"));
            e.canonicos.put(Integer.valueOf(300), nom(300, 15, "100002", "SEMAGLUTIDA"));
            e.comparativa.add(Integer.valueOf(10415));
            instalar(e,buscar,editar);
            entrada=seleccionNueva(e);
            entrada.setCodigoNomenclador("100002");
            entrada.setDescripcionNomenclador("SEMAGLUTIDA");
            boolean rechazoPresentacion = false;
            try {
                new EditarRequerimientoCompraHelper().corregirItem(entrada, "prueba");
            } catch (Exception esperada) {
                rechazoPresentacion = esperada.getMessage().indexOf("sustitu") >= 0;
            }
            comprobar(rechazoPresentacion && e.rollbacks == 1 && e.detallesEscritos == 0
                    && e.comparativasEscritas == 0, "El mismo nombre con distinto troquel no puede heredar precio ni comparativa");

            e.requerimiento.setEstado(1);
            boolean rechazoEdicion = false;
            try {
                new EditarRequerimientoCompraHelper().guardarDetalle(entrada, "prueba");
            } catch (Exception esperada) {
                rechazoEdicion = esperada.getMessage().indexOf("sustitu") >= 0;
            }
            comprobar(rechazoEdicion && e.rollbacks == 2 && e.detallesEscritos == 0,
                    "La edicion corriente del pendiente tampoco cambia una presentacion valorizada");

            e.canonicos.put(Integer.valueOf(300), nom(300, 15, "0100001", "SEMAGLUTIDA"));
            entrada.setCodigoNomenclador("0100001");
            id = new EditarRequerimientoCompraHelper().corregirItem(entrada, "prueba");
            comprobar(id == 445 && e.commits == 1 && e.detallesEscritos == 1 && e.comparativasEscritas == 1,
                    "El mismo troquel con otra clave de catalogo admite la correccion tecnica");

            e=nuevo(445,10415,15);
            e.configuracionAutomatico.put("COMPRAS_TIPO_NOMENCLADOR_FARMACIA", "15");
            e.origen.setCodigoNomenclador(null);
            e.origen.setDescripcionNomenclador("NUEVA");
            e.origen.setPrecioUnitarioEstimado(null);
            e.origen.setPrecioTotalEstimado(null);
            e.comparativa.add(Integer.valueOf(10415));
            instalar(e,buscar,editar);
            rechazar(e,seleccionNueva(e));
            comprobar(e.comparativasEscritas == 0 && e.detallesEscritos == 0 && e.rollbacks == 1,
                    "Sin troquel comprobable la oferta previa tampoco se reasigna aunque el detalle no tenga unitario");

            e=nuevo(445,10415,3);
            e.configuracionAutomatico.put("COMPRAS_TIPO_NOMENCLADOR_FARMACIA", "9");
            e.origen.setDescripcionNomenclador("NUEVA");
            instalar(e,buscar,editar);
            rechazar(e,seleccionNueva(e));
            comprobar(e.comparativasEscritas == 0 && e.detallesEscritos == 0 && e.rollbacks == 1,
                    "Fuera de farmacia un nombre generico igual con otro codigo no acredita la misma prestacion");

            e=nuevo(445,10415,3); e.existeRP=true; instalar(e,buscar,editar);
            rechazar(e,copiar(e.origen));
            comprobar(e.detallesEscritos==0 && e.comparativasEscritas==0 && e.rollbacks==1,
                    "Reserva RP revalidada bajo locks impide correccion sin escrituras");

            e=nuevo(445,10415,3); e.comparativa.add(Integer.valueOf(300)); instalar(e,buscar,editar);
            rechazar(e,seleccionNueva(e));
            comprobar(e.detallesEscritos==0 && e.comparativasEscritas==0 && e.commits==0,
                    "Destino ya presente en comparativa rechaza sin mutacion");

            e=nuevo(445,10415,3);e.comparativa.add(Integer.valueOf(10415));
            RequerimientoCompraDetalle compartido=copiar(e.origen);compartido.setId(Integer.valueOf(999));
            e.requerimiento.getDetalles().add(compartido);instalar(e,buscar,editar);
            rechazar(e,seleccionNueva(e));
            comprobar(e.detallesEscritos==0 && e.comparativasEscritas==0,
                    "Origen compartido impide reasignar importes de comparativa");

            e=nuevo(445,10415,3);e.comparativa.add(Integer.valueOf(10415));e.falloDetalle=true;
            e.configuracionAutomatico.put("COMPRAS_TIPO_NOMENCLADOR_FARMACIA", "9");
            e.origen.setCodigoNomenclador("NUEVO");
            e.origen.setDescripcionNomenclador("NUEVA");
            instalar(e,buscar,editar);rechazar(e,seleccionNueva(e));
            comprobar(e.comparativasEscritas==1 && e.detallesEscritos==0 && e.rollbacks==1 && e.commits==0,
                    "Fallo tras escritura de comparativa solicita rollback total");

            e=nuevo(445,10415,3);e.origen.setIdPrestador(Integer.valueOf(8338));
            e.rubrosPrestador.add("OTRO");instalar(e,buscar,editar);
            entrada=copiar(e.origen);entrada.setCantidad(Integer.valueOf(2));rechazar(e,entrada);
            comprobar(e.detallesEscritos==1 && e.rollbacks==1 && e.commits==0,
                    "Prestador incompatible rechaza despues de escritura parcial y revierte TX");

            e=nuevo(445,10415,3);e.origen.setIdPrestador(Integer.valueOf(8338));
            e.rubrosPrestador.add("INSUMOS_DIABETES");instalar(e,buscar,editar);
            entrada=copiar(e.origen);entrada.setCantidad(Integer.valueOf(2));
            new EditarRequerimientoCompraHelper().corregirItem(entrada,"prueba");
            comprobar(e.detallesEscritos==1 && e.commits==1 && e.llamadasReglaSQL==0,
                    "Compatibilidad de rubro se evalua en Java con normalizacion legacy");
            e=nuevo(445,10415,3);
            RequerimientoCompraDetalle otro=copiar(e.origen);otro.setId(Integer.valueOf(999));
            otro.setIdPrestacion(Integer.valueOf(400));otro.setIdTipoNomenclador(Integer.valueOf(15));
            otro.setCodigoNomenclador("SNAPSHOT ANTERIOR");e.requerimiento.getDetalles().add(otro);
            e.canonicos.put(Integer.valueOf(400),nom(400,15,"NUEVO","OTRO"));instalar(e,buscar,editar);
            rechazar(e,seleccionNueva(e));
            comprobar(e.detallesEscritos==0 && e.comparativasEscritas==0,
                    "Duplicado por codigo canonico normalizado rechaza aun con ID y snapshot diferentes");

            e=nuevo(445,10415,3);e.origen.setIdPrestador(Integer.valueOf(8338));
            e.excepcion="1388=20111111112";e.proveedorSolicita=false;instalar(e,buscar,editar);
            entrada=copiar(e.origen);entrada.setCantidad(Integer.valueOf(2));
            new EditarRequerimientoCompraHelper().corregirItem(entrada,"prueba");
            comprobar(e.commits==1 && e.detallesEscritos==1,
                    "Excepcion funcional proviene de configuracion, sin ID ni CUIT fijo en Java");

            e=nuevo(445,10415,3);e.origen.setIdPrestador(Integer.valueOf(8338));
            e.excepcion="1388=20111111112";e.proveedorBaja=true;instalar(e,buscar,editar);
            entrada=copiar(e.origen);entrada.setCantidad(Integer.valueOf(2));rechazar(e,entrada);
            comprobar(e.commits==0 && e.rollbacks==1,
                    "Excepcion configurada no permite prestador inactivo");

            e=nuevo(445,10415,3);e.origen.setIdPrestador(Integer.valueOf(8338));
            e.excepcion="1388=malformado";instalar(e,buscar,editar);
            entrada=copiar(e.origen);entrada.setCantidad(Integer.valueOf(2));
            boolean errorConfiguracion=false;
            try { new EditarRequerimientoCompraHelper().corregirItem(entrada,"prueba"); }
            catch(Exception esperada) {
                errorConfiguracion=esperada.getMessage()!=null
                        && esperada.getMessage().toLowerCase(java.util.Locale.ROOT).contains("configuracion")
                        && !esperada.getMessage().contains("SQLException");
            }
            comprobar(errorConfiguracion,"Error de configuracion informa el problema con mensaje seguro al usuario");
            comprobar(e.commits==0 && e.rollbacks==1,
                    "Configuracion de excepcion malformada no permite todo y revierte operacion");
            e=nuevo(445,10415,3);e.requerimiento.setEstado(1);instalar(e,buscar,editar);
            RequerimientoCompra cabecera=RequerimientoCompra.paraMapeo();cabecera.setIdRequerimientoCompra(1388);
            cabecera.setCargoOspim(Integer.valueOf(100));cabecera.setCargoTercerizadora(Integer.valueOf(0));
            id=new EditarRequerimientoCompraHelper().guardarRequerimientoCompra(cabecera,"prueba");
            comprobar(id==1388&&e.cabecerasEscritas==1&&e.commits==1&&!e.sqlCabecera.contains("afiliado_")&&e.llamadasReglaSQL==0,
                    "Cabecera se valida y actualiza por JDBC bajo misma TX sin modificar snapshot");

            e=nuevo(445,10415,3);e.requerimiento.setEstado(1);instalar(e,buscar,editar);
            entrada=copiar(e.origen);entrada.setCantidad(Integer.valueOf(2));
            new EditarRequerimientoCompraHelper().guardarDetalle(entrada,"prueba");
            comprobar(e.detallesEscritos==1&&e.commits==1&&e.sqlDetalle.replace(" ", "").contains("precio_unitario_estimado=NULL")
                    &&"HISTORICO".equals(e.parametrosDetalle.get(Integer.valueOf(7)))&&e.matricesLeidas==0,
                    "Edicion estructural conserva historico y limpia cotizacion por JDBC sin matriz retroactiva");

            e=nuevo(445,10415,3);e.requerimiento.setEstado(3);instalar(e,buscar,editar);
            int estado=new EditarRequerimientoCompraHelper().guardarCotizacionPersistida(1388,null,null,null,null,null,"prueba");
            comprobar(estado==3&&e.importesEscritos==0&&e.estadosEscritos==0&&e.commits==1,
                    "POST cotizacion ya cerrada retorna estado sin mutar ni exigir arreglos");

            e=nuevo(445,10415,3);e.requerimiento.setEstado(2);instalar(e,buscar,editar);
            estado=new EditarRequerimientoCompraHelper().guardarCotizacionPersistida(1388,"{445}","{NULL}","{}",null,Boolean.TRUE,"prueba");
            comprobar(estado==2&&e.importesEscritos==1&&e.surgeEscritos==1&&e.estadosEscritos==0&&e.commits==1,
                    "Cotizacion parcial actualiza importes y surge misma TX y conserva A COTIZAR");

            e=nuevo(445,10415,3);e.requerimiento.setEstado(2);e.rubrosPrestador.add("INSUMOS_DIABETES");instalar(e,buscar,editar);
            estado=new EditarRequerimientoCompraHelper().guardarCotizacionPersistida(1388,"{445}","{25.55}","{}",Integer.valueOf(8338),Boolean.FALSE,"prueba");
            comprobar(estado==3&&e.importesEscritos==1&&e.estadosEscritos==1&&e.commits==1&&e.llamadasReglaSQL==0,
                    "Cotizacion completa valida presupuesto prestador rubros y cierra con CAS JDBC");
            comprobar(new BigDecimal("25.55").equals(e.parametrosDetalle.get(Integer.valueOf(2))),
                    "Cotizacion calcula total Java con cantidad autoritativa de DB");

            probarCierreConOferta(buscar, editar);
            probarRenglonesSinOferta(buscar, editar);
            probarPreciosPendientes(buscar, editar);
            probarReintentoCotizacion(buscar, editar);
            probarReadjudicacionConPresupuesto(buscar, editar);
            probarSustitucionComercial(buscar, editar);
            probarVistaCambioAdjudicadoConRp(buscar, editar);
            probarPrecioAdicionalAnterior(buscar, editar);
            probarCierreDeRenglonesNuevos(buscar, editar);
            probarMotivosAdjudicacion(buscar, editar);
            probarCorreccionTrasRollback(buscar, editar);

            e=nuevo(445,10415,3);e.requerimiento.setEstado(2);e.envio="ENVIADO";e.rubrosPrestador.add("INSUMOS_DIABETES");instalar(e,buscar,editar);
            boolean rechazo=false;try{new EditarRequerimientoCompraHelper().guardarCotizacionPersistida(1388,"{445}","{25}","{}",Integer.valueOf(8338),null,"prueba");}catch(Exception esperado){rechazo=true;}
            comprobar(rechazo&&e.importesEscritos==1&&e.rollbacks==1&&e.commits==0,"Cotizacion sin COTIZADO revierte importes y cabecera juntos");

            e=nuevo(445,10415,3);e.requerimiento.setEstado(4);e.existeRP=true;instalar(e,buscar,editar);
            new EditarRequerimientoCompraHelper().cambiarEstado(1388,6,"prueba");
            comprobar(e.estadosEscritos==1&&e.commits==1&&e.llamadasReglaSQL==0,"Autorizar exige RP vigente bajo locks y persiste CAS en misma TX");

            e=nuevo(445,10415,3);e.requerimiento.setEstado(4);e.existeRP=true;e.rpBaja=true;instalar(e,buscar,editar);
            rechazo=false;try{new EditarRequerimientoCompraHelper().cambiarEstado(1388,6,"prueba");}catch(Exception esperado){rechazo=true;}
            comprobar(rechazo&&e.estadosEscritos==0&&e.rollbacks==1,"RP dado de baja impide autorizacion sin cambiar estado");

            e=nuevo(445,10415,3);instalar(e,buscar,editar);
            rechazo=false;try{new EditarRequerimientoCompraHelper().cambiarEstado(1388,4,"prueba");}catch(Exception esperado){rechazo=true;}
            comprobar(rechazo&&e.estadosEscritos==0&&e.rollbacks==1,"Matriz configurable no permite saltar operacion especifica de vinculacion RP");

            e=nuevo(445,10415,3);instalar(e,buscar,editar);
            new EditarRequerimientoCompraHelper().anularRequerimiento(1388,"motivo","prueba");
            comprobar(e.estadosEscritos==1&&e.commits==1&&"motivo".equals(e.parametrosCabecera.get(Integer.valueOf(3))),
                    "Anulacion sin RP confirma baja motivo y auditoria en una TX Java");

            e=nuevo(445,10415,3);e.existeRP=true;instalar(e,buscar,editar);
            rechazo=false;try{new EditarRequerimientoCompraHelper().anularRequerimiento(1388,"motivo","prueba");}catch(Exception esperado){rechazo=true;}
            comprobar(rechazo&&e.estadosEscritos==0&&e.rollbacks==1,"Anulacion respeta vinculo RP activo incluso en estado previo");

            e=nuevo(445,10415,3);e.requerimiento.setEstado(1);instalar(e,buscar,editar);
            new EditarRequerimientoCompraHelper().borrarDetalle(1388,445,"prueba");
            comprobar(e.bajasEscritas==1&&e.commits==1,"Baja detalle PENDIENTE aplica auditoria raw tras revalidar pertenencia bajoTX");
            e=nuevo(445,10415,3);e.requerimiento.setEstado(2);instalar(e,buscar,editar);
            rechazo=false;try{new EditarRequerimientoCompraHelper().borrarDetalle(1388,445,"prueba");}catch(Exception esperado){rechazo=true;}
            comprobar(rechazo&&e.bajasEscritas==0&&e.rollbacks==1,"Baja ultimo detalle A COTIZAR se rechaza sin escritura");
            e=nuevo(445,10415,3);e.requerimiento.setEstado(99);e.requerimiento.setBajaFecha(new java.util.Date(1));instalar(e,buscar,editar);
            id=new EditarRequerimientoCompraHelper().guardarObservacionInterna(1388,"nota interna","prueba");
            comprobar(id==1388&&e.observacionesEscritas==1&&e.commits==1,"Observacion interna ANULADO conserva contrato y usa TX unica");
            e=nuevo(445,10415,3);e.falloEstado=true;instalar(e,buscar,editar);
            rechazo=false;try{new EditarRequerimientoCompraHelper().anularRequerimiento(1388,"motivo","prueba");}catch(Exception esperado){rechazo=true;}
            comprobar(rechazo&&e.rollbacks==1&&e.commits==0,"CAS fallido al anular nunca informa exito falso");

            e=nuevo(445,10415,3);e.requerimiento.setEstado(1);instalar(e,buscar,editar);
            cabecera=RequerimientoCompra.paraMapeo();cabecera.setIdRequerimientoCompra(1388);cabecera.setIdSector(Integer.valueOf(99));
            rechazo=false;try{new EditarRequerimientoCompraHelper().guardarRequerimientoCompra(cabecera,"prueba");}catch(Exception esperado){rechazo=true;}
            comprobar(rechazo&&e.cabecerasEscritas==0&&e.rollbacks==1,"Cabecera rechaza cambio de sector con identidad autoritativa bajo lock");

            e=nuevo(445,10415,3);e.requerimiento.setEstado(1);instalar(e,buscar,editar);
            cabecera=RequerimientoCompra.paraMapeo();cabecera.setIdRequerimientoCompra(1388);cabecera.setAfiliadoCuilTitular("20111111112");
            rechazo=false;try{new EditarRequerimientoCompraHelper().guardarRequerimientoCompra(cabecera,"prueba");}catch(Exception esperado){rechazo=true;}
            comprobar(rechazo&&e.cabecerasEscritas==0&&e.rollbacks==1,"Cabecera rechaza cambio de afiliado sin abrir otra conexion");

            e=nuevo(445,10415,3);e.requerimiento.setEstado(1);instalar(e,buscar,editar);
            rechazo=false;try{new EditarRequerimientoCompraHelper().cambiarEstado(1388,2,"prueba");}catch(Exception esperado){rechazo=true;}
            comprobar(rechazo&&e.estadosEscritos==0&&e.rollbacks==1,"Matriz configurable no permite omitir operacion especifica de notificacion");

            e=nuevo(445,10415,3);e.requerimiento.setEstado(2);e.origen.setCantidad(Integer.valueOf(3));instalar(e,buscar,editar);
            entrada=copiar(e.origen);entrada.setCantidad(Integer.valueOf(999));entrada.setPrecioUnitarioEstimado(new BigDecimal("5"));
            List<RequerimientoCompraDetalle> cotizar=new ArrayList<RequerimientoCompraDetalle>();cotizar.add(entrada);
            new EditarRequerimientoCompraHelper().guardarAvanceCotizacion(1388,cotizar,new ArrayList<Integer>(),true,"prueba");
            comprobar(new BigDecimal("15.00").equals(e.parametrosDetalle.get(Integer.valueOf(2)))&&e.origen.getCantidad().intValue()==3,
                    "Cotizacion ignora cantidad HTTP y calcula total solo con cantidad bloqueada de DB");

            e=nuevo(445,10415,3);e.requerimiento.setEstado(1);e.origen.setTipoItem("MEDICAMENTO");e.origen.setIdPrestacion(null);
            e.origen.setIdTipoNomenclador(null);e.origen.setCodigoNomenclador(null);e.origen.setDescripcionNomenclador(null);
            e.origen.setIdMedicamento(Integer.valueOf(123));e.origen.setTroquel(Integer.valueOf(222));e.origen.setNombreMedicamento("HISTORIA MED");instalar(e,buscar,editar);
            entrada=copiar(e.origen);entrada.setIdMedicamento(Integer.valueOf(999));entrada.setNombreMedicamento("HTTP");entrada.setCantidad(Integer.valueOf(2));
            new EditarRequerimientoCompraHelper().guardarDetalle(entrada,"prueba");
            comprobar(Integer.valueOf(123).equals(e.parametrosDetalle.get(Integer.valueOf(8)))&&Integer.valueOf(222).equals(e.parametrosDetalle.get(Integer.valueOf(9)))
                    &&"HISTORIA MED".equals(e.parametrosDetalle.get(Integer.valueOf(10)))&&e.commits==1,
                    "Medicamento historico conserva identidad troquel y nombre al editar cantidad por JDBC");

            e=nuevo(445,10415,3);RequerimientoCompraDetalle duplicadoHistorico=copiar(e.origen);duplicadoHistorico.setId(Integer.valueOf(777));
            e.requerimiento.getDetalles().add(duplicadoHistorico);instalar(e,buscar,editar);
            id=new EditarRequerimientoCompraHelper().corregirItem(copiar(e.origen),"prueba");
            comprobar(id==445&&e.detallesEscritos==0&&e.commits==1,
                    "No-op historico compartido conserva datos sin activar validacion retroactiva de nuevas selecciones");
            String[] usuarios={null,"","   ","  persona  ","\t"," \t "};
            String[] auditoria={"db_actual","db_actual","db_actual","persona","\t","\t"};
            for(int i=0;i<usuarios.length;i++){
                e=nuevo(445,10415,3);instalar(e,buscar,editar);
                new EditarRequerimientoCompraHelper().anularRequerimiento(1388,"motivo",usuarios[i]);
                comprobar(auditoria[i].equals(e.parametrosCabecera.get(Integer.valueOf(2)))&&e.commits==1
                        &&e.lecturasUsuario==(i<3?1:0),"Auditoria caso"+i+" usa btrim ASCII/current_user misma TX, preserva tabs y no sistema fijo");
            }
            e=nuevo(445,10415,3);instalar(e,buscar,editar);e.usuarioActual=null;
            rechazo=false;try{new EditarRequerimientoCompraHelper().anularRequerimiento(1388,"motivo",null);}catch(Exception esperado){rechazo=true;}
            comprobar(rechazo&&e.estadosEscritos==0&&e.rollbacks==1,"Sin identidad DB verificable no hay escritura ni exito falso");
            e=nuevo(445,10415,3);
            new EditarRequerimientoCompraServiceImpl().persistirEstado(e.con,1388,3,99,"   ","motivo",true);
            comprobar("db_actual".equals(e.parametrosCabecera.get(Integer.valueOf(2)))&&e.lecturasUsuario==1&&!e.cerrada,
                    "Puente JDBC raw publico resuelve usuario DB en la conexion caller sin cerrar ni confirmar");
            // Los defaults de Estado/Lecturas coinciden con la semilla real. No ampliar la matriz para estas excepciones.
            String[] sectoresEmpresa={"RRHH","SISTEMAS"};
            for(int i=0;i<sectoresEmpresa.length;i++){
                e=nuevo(445,10415,3);e.requerimiento.setEstado(1);e.sectorDescripcion=sectoresEmpresa[i];e.empresaAdjudicada=true;instalar(e,buscar,editar);
                rechazo=false;try{new EditarRequerimientoCompraHelper().cambiarEstado(1388,6,"prueba");}catch(Exception esperado){rechazo=true;}
                comprobar(!rechazo&&e.estadosEscritos==1&&e.commits==1&&e.rollbacks==0,
                        "Empresa "+sectoresEmpresa[i]+" PENDIENTE pasa a PARA AUTORIZAR con semilla exacta y adjudicacion validada");
            }
            e=nuevo(445,10415,3);e.requerimiento.setEstado(1);e.sectorDescripcion="RRHH";instalar(e,buscar,editar);
            rechazo=false;try{new EditarRequerimientoCompraHelper().cambiarEstado(1388,6,"prueba");}catch(Exception esperado){rechazo=true;}
            comprobar(rechazo&&e.estadosEscritos==0&&e.rollbacks==1,"Empresa sin cotizacion adjudicada no obtiene excepcion de matriz");
            e=nuevo(445,10415,3);e.requerimiento.setEstado(1);e.empresaAdjudicada=true;instalar(e,buscar,editar);
            rechazo=false;try{new EditarRequerimientoCompraHelper().cambiarEstado(1388,6,"prueba");}catch(Exception esperado){rechazo=true;}
            comprobar(rechazo&&e.estadosEscritos==0&&e.rollbacks==1,"Proveedor PENDIENTE no puede usar excepcion de empresa");
            e=nuevo(445,10415,3);e.requerimiento.setEstado(4);e.existeRP=true;e.estadoRp="BAJA";e.rpBaja=true;e.vinculoBaja=true;instalar(e,buscar,editar);
            rechazo=false;try{new EditarRequerimientoCompraHelper().anularRequerimiento(1388,"motivo","prueba");}catch(Exception esperado){rechazo=true;}
            comprobar(!rechazo&&e.estadosEscritos==1&&e.commits==1&&e.rollbacks==0,
                    "RECLAMO RP con RP y vinculo BAJA coherentes se anula con ANULAR y TRANSICIONES exactos");
            for(int caso=0;caso<3;caso++){
                e=nuevo(445,10415,3);e.requerimiento.setEstado(4);e.existeRP=caso!=0;e.estadoRp="BAJA";e.rpBaja=caso!=1;e.vinculoBaja=caso!=2;instalar(e,buscar,editar);
                rechazo=false;try{new EditarRequerimientoCompraHelper().anularRequerimiento(1388,"motivo","prueba");}catch(Exception esperado){rechazo=true;}
                comprobar(rechazo&&e.estadosEscritos==0&&e.rollbacks==1,"RP no coherente caso"+caso+" no obtiene excepcion de anulacion");
            }
            e=nuevo(445,10415,3);e.requerimiento.setEstado(6);e.existeRP=true;e.estadoRp="BAJA";e.rpBaja=true;e.vinculoBaja=true;instalar(e,buscar,editar);
            rechazo=false;try{new EditarRequerimientoCompraHelper().anularRequerimiento(1388,"motivo","prueba");}catch(Exception esperado){rechazo=true;}
            comprobar(rechazo&&e.estadosEscritos==0&&e.rollbacks==1,"PARA AUTORIZAR con RP BAJA conserva prohibicion de anulacion");
            probarEdicionAntesDelRp(buscar,editar);
            probarBajasConComparativa(buscar,editar);
            System.out.println("APROBADAS_CORRECCION="+pruebas+"; alcance=Helper/JDBC reales con conexion simulada, sin DB ni UI");
        } finally {buscar.set(null,anteriorBusqueda);editar.set(null,anteriorEdicion);}
    }
    private static void probarReintentoCotizacion(Field buscar, Field editar) throws Exception {
        EditarRequerimientoCompraHelper helper = new EditarRequerimientoCompraHelper();
        Estado e = nuevo(445,10415,3);
        e.origen.setIdPrestador(Integer.valueOf(11));
        instalar(e,buscar,editar);
        RequerimientoCompraDetalle recibido = copiar(e.origen);
        recibido.setIdPrestador(Integer.valueOf(22));
        recibido.setPrecioUnitarioEstimado(new BigDecimal("222.22"));
        List<RequerimientoCompraDetalle> enviados = Arrays.asList(recibido);
        List<Integer> bajas = new ArrayList<Integer>();
        String mensaje = "";
        try { helper.guardarAvanceCotizacion(1388,enviados,bajas,false,"prueba"); }
        catch (EditarRequerimientoCompraHelper.MensajeUsuarioException esperado) { mensaje = esperado.getMessage(); }
        comprobar(mensaje.contains("prestador") && e.commits == 0 && e.rollbacks == 1 && e.importesEscritos == 0,
                "Reintento COTIZADO con adjudicado distinto informa el conflicto sin escritura ni falso exito");

        recibido.setIdPrestador(Integer.valueOf(11));
        mensaje = "";
        try { helper.guardarAvanceCotizacion(1388,enviados,bajas,false,"prueba"); }
        catch (EditarRequerimientoCompraHelper.MensajeUsuarioException esperado) { mensaje = esperado.getMessage(); }
        comprobar(mensaje.contains("precio unitario") && mensaje.contains("445") && e.commits == 0 && e.importesEscritos == 0,
                "Reintento COTIZADO con otro precio identifica el campo y detalle");

        recibido.setPrecioUnitarioEstimado(new BigDecimal("10.000"));
        mensaje = "";
        try { helper.guardarAvanceCotizacion(1388,enviados,bajas,true,"prueba"); }
        catch (EditarRequerimientoCompraHelper.MensajeUsuarioException esperado) { mensaje = esperado.getMessage(); }
        comprobar(mensaje.contains("SURGE") && e.commits == 0 && e.estadosEscritos == 0,
                "Una marca SURGE distinta tampoco se confirma como guardada");
        int estado = helper.guardarAvanceCotizacion(1388,enviados,bajas,false,"prueba").getEstadoFinal();
        comprobar(estado == 3 && e.commits == 1 && e.importesEscritos == 0 && e.estadosEscritos == 0,
                "Mismos detalles, prestador, precios y SURGE confirman el reintento sin escrituras");
    }

    private static void probarSustitucionComercial(Field buscar, Field editar) throws Exception {
        Estado e = nuevo(445, 10415, 3);
        e.requerimiento.setEstado(2);
        e.comparativa.add(e.origen.getIdPrestacion());
        instalar(e, buscar, editar);
        RequerimientoCompraDetalle entrada = seleccionNueva(e);
        entrada.setPrecioUnitarioEstimado(new BigDecimal("998"));
        entrada.setIdPrestador(Integer.valueOf(8338));
        int id = new EditarRequerimientoCompraHelper().guardarDetalle(entrada, "prueba", 445,
                e.origen.getIdPrestacionInt(), e.origen.getCantidadInt(), "Cambio de presentacion");
        comprobar(id == 900 && e.commits == 1 && e.bajasEscritas == 1 && e.comparativasEscritas == 0,
                "1542: baja del producto viejo y alta del nuevo se confirman juntas sin trasladar comparativas");
        comprobar(entrada.getIdPrestador() == null && entrada.getPrecioUnitarioEstimado() == null
                && Integer.valueOf(445).equals(e.registroCambioRenglon.get(Integer.valueOf(2)))
                && Integer.valueOf(900).equals(e.registroCambioRenglon.get(Integer.valueOf(3)))
                && "SUSTITUCION".equals(e.registroCambioRenglon.get(Integer.valueOf(6))),
                "La sustitucion descarta precio y ganador recibidos y enlaza los registros de auditoria");
        e = nuevo(445, 10415, 3);
        e.requerimiento.setEstado(2);
        instalar(e, buscar, editar);
        boolean rechazado = false;
        try {
            new EditarRequerimientoCompraHelper().guardarDetalle(seleccionNueva(e), "prueba", 445,
                    e.origen.getIdPrestacionInt(), e.origen.getCantidadInt() + 1, "Cambio de presentacion");
        } catch (EditarRequerimientoCompraHelper.MensajeUsuarioException error) {
            rechazado = error.getMessage().indexOf("cambio") >= 0;
        }
        comprobar(rechazado && e.commits == 0 && e.bajasEscritas == 0 && e.rollbacks == 1,
                "Sustitucion con cantidad anterior obsoleta revierte sin modificar el producto");
    }

    private static void probarVistaCambioAdjudicadoConRp(Field buscar, Field editar) throws Exception {
        Estado e = ofertaParaCierre(buscar, editar);
        e.requerimiento.setEstado(7);
        e.existeRP = true;
        e.conDocumentoCambio = true;
        RequerimientoCompraDetalle flete = copiar(e.origen);
        flete.setId(Integer.valueOf(446));
        flete.setIdPrestacion(Integer.valueOf(300));
        flete.setCodigoNomenclador("9999009");
        e.omitidosAdjudicacion.put(flete.getId(), flete);
        e.ofertaGanadora.add(renglonOferta(10415, Integer.valueOf(5), new BigDecimal("12.25")));
        Map<String,Object> costoEnvio = renglonOferta(300, Integer.valueOf(1), new BigDecimal("9"));
        e.ofertaGanadora.add(costoEnvio);
        EditarRequerimientoCompraHelper helper = new EditarRequerimientoCompraHelper();
        EditarRequerimientoCompraServiceUtil.Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        try {
            List<RequerimientoCompraDetalle> previa = helper.obtenerRenglonesCambioAdjudicado(tx, e.requerimiento, 99);
            List<RequerimientoCompraDetalle> nueva = helper.validarOfertaCambioAdjudicado(tx, e.requerimiento, 99, 8338, 12L);
            comprobar(previa.size() == 2 && previa.get(0).getCantidadInt() == 1 && previa.get(1).getCantidadInt() == 0
                    && nueva.get(0).getCantidadInt() == 5 && new BigDecimal("61.25").compareTo(nueva.get(0).getPrecioTotalEstimado()) == 0,
                    "AUTORIZADO con RP: misma identidad y cantidades propias de cada ganador (1 previo frente a 5 por 12,25)");
            comprobar(nueva.get(1).getIdInt() == 446 && nueva.get(1).getCantidadInt() == 1
                    && nueva.get(1).getPrecioUnitarioEstimado().intValue() == 9, "Reincorpora flete omitido por el anterior si el nuevo lo cotiza");
            costoEnvio.put("importe_unitario", BigDecimal.ZERO);
            nueva = helper.validarOfertaCambioAdjudicado(tx, e.requerimiento, 99, 8338, 12L);
            comprobar(nueva.get(1).getCantidadInt() == 0, "Flete sin cargo del propuesto queda omitido aunque el anterior tenga importe");
            boolean rechazo = false;
            try { helper.validarOfertaCambioAdjudicado(tx, e.requerimiento, 99, 8338, 13L); }
            catch (Exception esperado) { rechazo = esperado.getMessage().indexOf("sitio") >= 0; }
            comprobar(rechazo, "El presupuesto de otro sitio se rechaza antes de usar cantidades y precios");
            e.ofertaGanadora.clear();
            rechazo = false;
            try { helper.validarOfertaCambioAdjudicado(tx, e.requerimiento, 99, 8338, 12L); }
            catch (Exception esperado) { rechazo = esperado.getMessage().indexOf("desglose") >= 0; }
            comprobar(rechazo && e.importesEscritos == 0 && e.estadosEscritos == 0 && e.commits == 0,
                    "Un PDF sin desglose no aporta montos adjudicables ni modifica el expediente");
        } finally {
            tx.cerrar();
        }
    }

    private static void probarPrecioAdicionalAnterior(Field buscar, Field editar) throws Exception {
        Estado e = ofertaParaCierre(buscar, editar);
        Map<String, Object> filaVieja = renglonOferta(e.origen.getIdPrestacionInt(), Integer.valueOf(4), new BigDecimal("53"));
        filaVieja.put("precio_anterior", Boolean.TRUE);
        e.ofertaGanadora.add(filaVieja);
        EditarRequerimientoCompraServiceUtil.Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        try {
            List<RequerimientoCompraComparativa> ofertas = tx.listarComparativas(1388, 8338);
            RequerimientoCompraComparativaDetalle fila = ofertas.get(0).getDetalles().get(0);
            comprobar(fila.isPrecioAnterior() && fila.getIdDetalle() > 0 && fila.getCantidad() == null
                    && fila.getImporteUnitario() == null, "El editor conserva el ID del adicional, sin precargar su precio ni cantidad");
            ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraComparativaHelper helper =
                    new ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraComparativaHelper();
            comprobar(helper.obtenerPreciosPorPrestador(ofertas).get(Integer.valueOf(8338)).isEmpty(),
                    "El selector del adjudicatario omite el precio anterior");
            Map<Integer,String> errores = new HashMap<Integer,String>();
            Map<Integer, Map<Integer,RequerimientoCompraDetalle>> vistas =
                    new EditarRequerimientoCompraHelper().obtenerOfertasParaAdjudicar(e.requerimiento, ofertas, errores);
            comprobar(errores.isEmpty() && vistas.get(Integer.valueOf(8338)).get(e.origen.getId()).getCantidadInt() == 0,
                    "La proyeccion de la oferta nueva no usa las cuatro unidades del adicional historico");
            filaVieja.put("precio_anterior", Boolean.FALSE);
            ofertas = tx.listarComparativas(1388, 8338);
            fila = ofertas.get(0).getDetalles().get(0);
            comprobar(!fila.isPrecioAnterior() && fila.getCantidad().intValue() == 4
                    && new BigDecimal("53").equals(fila.getImporteUnitario()),
                    "Una oferta ratificada vuelve a mostrarse con su cantidad y precio");
        } finally {
            tx.cerrar();
        }
    }

    private static void probarCierreDeRenglonesNuevos(Field buscar, Field editar) throws Exception {
        Estado e = ofertaParaCierre(buscar, editar);
        RequerimientoCompraDetalle flete = copiar(e.origen);
        flete.setId(Integer.valueOf(446));
        flete.setIdPrestacion(Integer.valueOf(300));
        e.requerimiento.getDetalles().add(flete);
        e.respaldoRenglones.put(flete.getId(), Boolean.FALSE);
        e.ofertaGanadora.add(renglonOferta(10415, Integer.valueOf(5), new BigDecimal("12")));
        int estado = new EditarRequerimientoCompraHelper().guardarCotizacionPersistida(
                1388, "{445,446}", "{12,53}", "{}", Integer.valueOf(8338), null, "prueba");
        comprobar(estado == 3 && e.omitidosAdjudicacion.containsKey(flete.getId()) && e.commits == 1,
                "1516: el ganador omite el flete y el precio recibido de otra oferta no se adjudica");

        e = ofertaParaCierre(buscar, editar);
        e.respaldoRenglones.put(e.origen.getId(), Boolean.FALSE);
        e.ofertaGanadora.add(renglonOferta(10415, Integer.valueOf(1), new BigDecimal("12")));
        comprobarMotivoAdjudicacion(e, "nuevo PDF");
        comprobar(e.importesEscritos == 0 && e.requerimiento.getEstado() == 2,
                "1542: al reemplazar un producto, la oferta anterior no persiste importes ni cierra");
        e.respaldoRenglones.put(e.origen.getId(), Boolean.TRUE);
        estado = enviarCotizacion(e, "12");
        comprobar(estado == 3 && e.commits == 1, "1542: PDF posterior y nueva oferta identificada permiten cerrar");

        e = ofertaParaCierre(buscar, editar);
        e.respaldoRenglones.put(e.origen.getId(), Boolean.FALSE);
        e.ofertaGanadora.add(renglonOferta(10415, Integer.valueOf(0), BigDecimal.ZERO));
        comprobarMotivoAdjudicacion(e, "no cotiza cantidades");
        comprobar(e.omitidosAdjudicacion.isEmpty() && e.requerimiento.getEstado() == 2,
                "El unico producto sustituido sin oferta no desaparece por un cierre vacio");
    }

    private static void probarReadjudicacionConPresupuesto(Field buscar, Field editar) throws Exception {
        Estado e = ofertaParaCierre(buscar, editar);
        RequerimientoCompraDetalle segundo = copiar(e.origen);
        segundo.setId(Integer.valueOf(446));
        segundo.setIdPrestacion(Integer.valueOf(300));
        e.requerimiento.getDetalles().add(segundo);
        e.ofertaGanadora.add(renglonOferta(10415, Integer.valueOf(5), new BigDecimal("12")));
        Map<String,Object> otraOferta = renglonOferta(300, Integer.valueOf(5), new BigDecimal("53"));
        otraOferta.put("id_detalle", Integer.valueOf(78));
        e.ofertaGanadora.add(otraOferta);
        int estado = new EditarRequerimientoCompraHelper().guardarCotizacionPersistida(
                1388, "{445,446}", "{12,53}", "{}", Integer.valueOf(8338), null, "prueba");
        comprobar(estado == 3 && e.commits == 1 && e.estadosEscritos == 1 && e.importesEscritos == 2,
                "Dos prestaciones de una unidad cierran con oferta de cinco a 12 y 53 y presupuesto activo");
    }

    private static void probarCorreccionTrasRollback(Field buscar, Field editar) throws Exception {
        Estado e = ofertaParaCierre(buscar, editar);
        e.presupuestoSinDocumento = true;
        comprobarRechazoParaCorregir(e, "12", true, "documento vinculado");
        comprobar(e.importesEscritos == 1 && e.rollbacks == 1 && e.commits == 0,
                "El presupuesto sin archivo revierte incluso los importes escritos");

        e = ofertaParaCierre(buscar, editar);
        e.presupuesto = false;
        comprobarRechazoParaCorregir(e, "12", true, "presupuesto activo");
        e = ofertaParaCierre(buscar, editar);
        e.envio = null;
        comprobarRechazoParaCorregir(e, "12", true, "prestador seleccionado");
        e = ofertaParaCierre(buscar, editar);
        comprobarRechazoParaCorregir(e, "-12", true, "no puede ser negativo");
        e.ofertaGanadora.add(renglonOferta(10415, Integer.valueOf(1), new BigDecimal("12")));
        int estado = enviarCotizacion(e, "12");
        comprobar(estado == 3 && e.commits == 1 && e.rollbacks == 1,
                "Un envio manual con el precio corregido supera las validaciones y confirma una vez");

        e = ofertaParaCierre(buscar, editar);
        e.presupuestoSinDocumento = true;
        e.falloRollbackCotizacion = true;
        comprobarRechazoParaCorregir(e, "12", false, "No se pudo confirmar");
        e = ofertaParaCierre(buscar, editar);
        e.ofertaGanadora.add(renglonOferta(10415, Integer.valueOf(1), new BigDecimal("12")));
        e.falloCommitCotizacion = true;
        comprobarRechazoParaCorregir(e, "12", false, "No se pudo confirmar");
        comprobar(e.commits == 1 && e.rollbacks == 1, "El error de commit exige consultar aun tras rollback");
        e = ofertaParaCierre(buscar, editar);
        e.ofertaGanadora.add(renglonOferta(10415, Integer.valueOf(1), new BigDecimal("12")));
        e.falloEstado = true;
        comprobarRechazoParaCorregir(e, "12", false, "cambio mientras");
        e = ofertaParaCierre(buscar, editar);
        e.requerimiento.setEstado(3);
        comprobarRechazoParaCorregir(e, "-12", false, "no puede ser negativo");
        e = ofertaParaCierre(buscar, editar);
        RequerimientoCompraDetalle nuevoDetalle = copiar(e.origen);
        nuevoDetalle.setId(Integer.valueOf(555));
        e.requerimiento.getDetalles().add(nuevoDetalle);
        comprobarRechazoParaCorregir(e, "-12", false, "detalles cambiaron");
    }

    private static int enviarCotizacion(Estado e, String precio) throws Exception {
        RequerimientoCompraDetalle entrada = copiar(e.origen);
        entrada.setIdPrestador(Integer.valueOf(8338));
        entrada.setPrecioUnitarioEstimado(new BigDecimal(precio));
        return new EditarRequerimientoCompraHelper().guardarAvanceCotizacion(1388, Arrays.asList(entrada),
                new ArrayList<Integer>(), false, "prueba").getEstadoFinal();
    }

    private static void comprobarRechazoParaCorregir(Estado e, String precio, boolean corregible, String motivo)
            throws Exception {
        try {
            enviarCotizacion(e, precio);
            throw new AssertionError("Se esperaba rechazo de cotizacion: " + motivo);
        } catch (EditarRequerimientoCompraHelper.MensajeUsuarioException rechazo) {
            comprobar(rechazo.permiteCorregirCotizacion() == corregible && rechazo.getMessage().contains(motivo) && e.rollbacks == 1,
                    "Reintento de cotizacion " + corregible + " para " + motivo + " (resultado: " + rechazo.getMessage() + ")");
        }
    }

    private static void probarMotivosAdjudicacion(Field buscar, Field editar) throws Exception {
        Estado e = ofertaParaCierre(buscar,editar);
        e.envio = null;
        comprobarMotivoAdjudicacion(e,"env\u00edo de cotizaci\u00f3n confirmado");
        e = ofertaParaCierre(buscar,editar);
        e.envio = "ENVIADO";
        comprobarMotivoAdjudicacion(e,"sigue en ENVIADO");
        e = ofertaParaCierre(buscar,editar);
        e.proveedorBaja = true;
        comprobarMotivoAdjudicacion(e,"prestador seleccionado ya no");
        e = ofertaParaCierre(buscar,editar);
        e.proveedorSolicita = false;
        comprobarMotivoAdjudicacion(e,"Solicitar cotizaci\u00f3n");
        e = ofertaParaCierre(buscar,editar);
        e.rubrosPrestador.clear();
        comprobarMotivoAdjudicacion(e,"rubro compatible");
        e = ofertaParaCierre(buscar,editar);
        e.rubrosPrestador.clear();
        e.fichaExcepcionRubro = 8338;
        e.ofertaGanadora.add(renglonOferta(10415, Integer.valueOf(1), new BigDecimal("12.00")));
        new EditarRequerimientoCompraHelper().guardarCotizacionPersistida(
                1388, "{445}", "{12}", "{}", Integer.valueOf(8338), null, "prueba");
        comprobar(e.commits == 1 && e.rollbacks == 0, "Adjudicar admite la ficha exceptuada para el expediente.");
        e = ofertaParaCierre(buscar,editar);
        e.presupuestoSinDocumento = true;
        comprobarMotivoAdjudicacion(e,"documento vinculado");
        e = ofertaParaCierre(buscar,editar);
        e.presupuesto = false;
        comprobarMotivoAdjudicacion(e,"presupuesto activo del prestador adjudicado");
    }

    private static void comprobarMotivoAdjudicacion(Estado e, String esperado) throws Exception {
        String motivo = "";
        try {
            new EditarRequerimientoCompraHelper().guardarCotizacionPersistida(
                    1388,"{445}","{12}","{}",Integer.valueOf(8338),null,"prueba");
        } catch (EditarRequerimientoCompraHelper.MensajeUsuarioException rechazo) {
            motivo = rechazo.getMessage();
        }
        comprobar(motivo.toLowerCase(Locale.ENGLISH).contains(esperado.toLowerCase(Locale.ENGLISH))
                && e.rollbacks == 1 && e.commits == 0 && e.estadosEscritos == 0,
                "Validacion de adjudicacion especifica y transaccional: " + esperado);
    }

    private static void probarCierreConOferta(Field buscar, Field editar) throws Exception {
        Estado e = ofertaParaCierre(buscar, editar);
        e.ofertaGanadora.add(renglonOferta(10415, null, new BigDecimal("20.00")));
        List<RequerimientoCompraDetalle> recibidos = new ArrayList<RequerimientoCompraDetalle>();
        RequerimientoCompraDetalle recibido = copiar(e.origen);
        recibido.setIdPrestador(Integer.valueOf(8338));
        recibidos.add(recibido);
        String motivo = "";
        try {
            new EditarRequerimientoCompraHelper().cerrarCotizacion(1388, recibidos, "prueba");
        } catch (Exception esperado) {
            motivo = esperado.getMessage();
        }
        comprobar(e.commits == 0 && e.rollbacks == 1 && e.estadosEscritos == 0,
                "Cantidad faltante e importe 20.00 deben impedir cierre y revertir la adjudicacion"
                        + " (commit=" + e.commits + ", rollback=" + e.rollbacks + ", cambio_estado=" + e.estadosEscritos + ")");
        comprobar(motivo.toLowerCase(Locale.ENGLISH).contains("cantidad")
                && (motivo.contains("10415") || motivo.contains("ORIGEN")),
                "El mensaje de rechazo identifica la cantidad y la prestacion que QA debe completar");

        e = ofertaParaCierre(buscar, editar);
        e.ofertaGanadora.add(renglonOferta(10415, Integer.valueOf(2), null));
        motivo = "";
        try {
            new EditarRequerimientoCompraHelper().guardarCotizacionPersistida(
                    1388, "{445}", "{20}", "{}", Integer.valueOf(8338), null, "prueba");
        } catch (Exception esperado) {
            motivo = esperado.getMessage();
        }
        comprobar(e.commits == 0 && e.rollbacks == 1 && e.estadosEscritos == 0
                && motivo.toLowerCase(Locale.ENGLISH).contains("importe")
                && (motivo.contains("10415") || motivo.contains("ORIGEN")),
                "El cierre con importe faltante indica el campo y la prestacion sin confirmar el estado");

        e = ofertaParaCierre(buscar, editar);
        e.ofertaGanadora.add(renglonOferta(10415, Integer.valueOf(0), new BigDecimal("20")));
        comprobarMotivoAdjudicacion(e, "no cotiza cantidades");
        e = ofertaParaCierre(buscar, editar);
        e.ofertaGanadora.add(renglonOferta(10415, Integer.valueOf(0), BigDecimal.ZERO));
        comprobarMotivoAdjudicacion(e, "no cotiza cantidades");
        comprobar(e.adjudicadosPendientes.isEmpty() && e.requerimiento.getEstado() == 2,
                "Sin cantidades adjudicables se revierte la escritura y se mantiene el estado");

        e = ofertaParaCierre(buscar, editar);
        e.ofertaGanadora.add(renglonOferta(10415, Integer.valueOf(2), null));
        int estado = new EditarRequerimientoCompraHelper().guardarCotizacionPersistida(
                1388, "{445}", "{NULL}", "{}", Integer.valueOf(8338), null, "prueba");
        comprobar(estado == 2 && e.commits == 1 && e.estadosEscritos == 0,
                "Una comparativa incompleta permite guardar el avance que conserva A COTIZAR");

        e = ofertaParaCierre(buscar, editar);
        e.origen.setCantidad(Integer.valueOf(10));
        e.ofertaGanadora.add(renglonOferta(10415, Integer.valueOf(7), new BigDecimal("20.25")));
        RequerimientoCompraDetalle omitido = copiar(e.origen);
        omitido.setId(Integer.valueOf(446));
        omitido.setIdPrestacion(Integer.valueOf(300));
        e.requerimiento.getDetalles().add(omitido);
        EditarRequerimientoCompraHelper helper = new EditarRequerimientoCompraHelper();
        estado = helper.guardarCotizacionPersistida(
                1388, "{445,446}", "{99,NULL}", "{}", Integer.valueOf(8338), null, "prueba");
        comprobar(estado == 3 && e.commits == 1 && e.estadosEscritos == 1 && e.importesEscritos == 2,
                "La oferta completa y el renglon omitido permiten adjudicar con precios de pantalla desactualizados");
        RequerimientoCompraDetalle cotizado = e.requerimiento.getDetalles().get(0);
        comprobar(e.requerimiento.getDetalles().size() == 1, "El renglon omitido sale del detalle activo");
        RequerimientoCompraDetalle sinCotizar = e.omitidosAdjudicacion.get(omitido.getId());
        comprobar(cotizado != e.origen && cotizado.getIdInt() == 445 && cotizado.getIdPrestadorInt() == 8338
                && cotizado.getCantidadInt() == 7 && cotizado.getPrecioUnitarioEstimado().compareTo(new BigDecimal("20.25")) == 0
                && cotizado.getPrecioTotalEstimadoInformado().compareTo(new BigDecimal("141.75")) == 0,
                "La escritura confirmada guarda 7 de las 10 solicitadas, el unitario ganador y su total");
        comprobar(sinCotizar != null && sinCotizar != omitido && sinCotizar.getIdInt() == 446
                && sinCotizar.getIdPrestadorInt() == 8338
                && sinCotizar.getCantidadInt() == 0 && sinCotizar.getPrecioUnitarioEstimado().signum() == 0
                && sinCotizar.getPrecioTotalEstimadoInformado().signum() == 0 && e.comparativasEscritas == 0,
                "Se identifica que el ganador omitio la prestacion, con cantidad, unitario y total cero");
        estado = helper.guardarCotizacionPersistida(
                1388, "{445,446}", "{99,NULL}", "{}", Integer.valueOf(8338), null, "prueba");
        comprobar(estado == 3 && e.commits == 2 && e.importesEscritos == 2 && e.estadosEscritos == 1,
                "Reenviar el formulario original comprueba el cierre contra la oferta y no repite las escrituras");
        estado = helper.guardarCotizacionPersistida(
                1388, "{445}", "{20.25}", "{}", Integer.valueOf(8338), null, "prueba");
        comprobar(estado == 3 && e.commits == 3 && e.importesEscritos == 2 && e.estadosEscritos == 1,
                "El formulario recargado con el unico detalle activo confirma la misma adjudicacion");
        boolean ajeno = false;
        try {
            helper.guardarCotizacionPersistida(1388, "{445,999}", "{99,NULL}", "{}", Integer.valueOf(8338), null, "prueba");
        } catch (EditarRequerimientoCompraHelper.MensajeUsuarioException esperado) {
            ajeno = true;
        }
        comprobar(ajeno && e.commits == 3 && e.rollbacks == 1 && e.importesEscritos == 2,
                "Reemplazar el omitido del ganador por un ID ajeno impide confirmar la adjudicacion");
        cotizado.setCantidad(Integer.valueOf(8));
        String[] preciosReenviados = {"{99,NULL}", "{20.25,0}"};
        for (int i = 0; i < preciosReenviados.length; i++) {
            boolean conflicto = false;
            try {
                helper.guardarCotizacionPersistida(
                        1388, "{445,446}", preciosReenviados[i], "{}", Integer.valueOf(8338), null, "prueba");
            } catch (EditarRequerimientoCompraHelper.MensajeUsuarioException esperado) {
                conflicto = true;
            }
            comprobar(conflicto && e.rollbacks == i + 2 && e.commits == 3 && e.importesEscritos == 2,
                    "Cantidad distinta se rechaza incluso con los precios originales o los adjudicados: " + preciosReenviados[i]);
        }

        e = ofertaParaCierre(buscar, editar);
        e.requerimiento.setEstado(3);
        e.origen.setCantidad(Integer.valueOf(10));
        e.origen.setIdPrestador(Integer.valueOf(8338));
        e.ofertaGanadora.add(renglonOferta(10415, Integer.valueOf(7), new BigDecimal("20.25")));
        estado = helper.guardarCotizacionPersistida(
                1388, "{445}", "{10}", "{}", Integer.valueOf(8338), null, "prueba");
        comprobar(estado == 3 && e.origen.getCantidadInt() == 10 && e.commits == 1 && e.importesEscritos == 0,
                "El reintento de un cierre historico con comparativa conserva la cantidad original");
        boolean precioDistinto = false;
        try {
            helper.guardarCotizacionPersistida(1388, "{445}", "{20.25}", "{}", Integer.valueOf(8338), null, "prueba");
        } catch (EditarRequerimientoCompraHelper.MensajeUsuarioException esperado) {
            precioDistinto = esperado.getMessage().contains("precio unitario");
        }
        comprobar(precioDistinto && e.rollbacks == 1 && e.commits == 1 && e.importesEscritos == 0,
                "El reintento historico con un precio diferente conserva el rechazo aunque coincida con la oferta");

        e = ofertaParaCierre(buscar, editar);
        estado = new EditarRequerimientoCompraHelper().guardarCotizacionPersistida(
                1388, "{445}", "{20}", "{}", Integer.valueOf(8338), null, "prueba");
        comprobar(estado == 3 && e.commits == 1 && e.estadosEscritos == 1,
                "Presupuesto activo con cabecera sin desglose mantiene el cierre historico");
    }

    private static void probarPreciosPendientes(Field buscar, Field editar) throws Exception {
        EditarRequerimientoCompraHelper helper = new EditarRequerimientoCompraHelper();
        Estado e = ofertaParaCierre(buscar, editar);
        e.origen.setCantidad(Integer.valueOf(10));
        e.ofertaGanadora.add(renglonOferta(10415, Integer.valueOf(7), new BigDecimal("20")));
        int estado = helper.guardarCotizacionPersistida(
                1388, "{445}", "{NULL}", "{}", Integer.valueOf(8338), null, "prueba");
        comprobar(estado == 2 && e.commits == 1 && e.estadosEscritos == 0 && !e.cantidadesAdjudicadas
                && e.origen.getCantidadInt() == 10 && e.origen.getPrecioUnitarioEstimado() == null,
                "Vaciar el unitario de una prestacion ofrecida guarda un avance y conserva las 10 solicitadas");
        estado = helper.guardarCotizacionPersistida(
                1388, "{445}", "{20}", "{}", Integer.valueOf(8338), null, "prueba");
        comprobar(estado == 3 && e.commits == 2 && e.estadosEscritos == 1 && e.cantidadesAdjudicadas
                && e.requerimiento.getDetalles().get(0).getCantidadInt() == 7,
                "Completar el unitario del avance adjudica las siete unidades del ganador");

        e = ofertaParaCierre(buscar, editar);
        e.ofertaGanadora.add(renglonOferta(10415, null, new BigDecimal("20")));
        RequerimientoCompraDetalle omitido = copiar(e.origen);
        omitido.setId(Integer.valueOf(446));
        omitido.setIdPrestacion(Integer.valueOf(300));
        e.requerimiento.getDetalles().add(omitido);
        String motivo = "";
        try {
            helper.guardarCotizacionPersistida(1388, "{445,446}", "{20,NULL}", "{}", Integer.valueOf(8338), null, "prueba");
        } catch (EditarRequerimientoCompraHelper.MensajeUsuarioException ex) {
            motivo = ex.getMessage();
        }
        comprobar(motivo.contains("Falta la cantidad cotizada") && motivo.contains("10415")
                && e.rollbacks == 1 && e.commits == 0 && e.estadosEscritos == 0,
                "Un precio vacio en la prestacion omitida no oculta la cantidad faltante en la ofertada");
    }

    private static void probarRenglonesSinOferta(Field buscar, Field editar) throws Exception {
        EditarRequerimientoCompraHelper helper = new EditarRequerimientoCompraHelper();
        Integer[] cantidades = {Integer.valueOf(0), Integer.valueOf(0), null, null, Integer.valueOf(1), Integer.valueOf(0)};
        BigDecimal[] importes = {BigDecimal.ZERO, null, BigDecimal.ZERO, null, BigDecimal.ZERO, new BigDecimal("20")};
        for (int i = 0; i < cantidades.length; i++) {
            Estado e = ofertaParaCierre(buscar, editar);
            e.origen.setCodigoItem("9999009");
            e.ofertaGanadora.add(renglonOferta(10415, Integer.valueOf(2), BigDecimal.ZERO));
            RequerimientoCompraDetalle envio = copiar(e.origen);
            envio.setId(Integer.valueOf(446));
            envio.setIdPrestacion(Integer.valueOf(100000 + i));
            envio.setCodigoItem("ENVIO");
            envio.setCodigoNomenclador("9999009");
            e.requerimiento.getDetalles().add(envio);
            Map<String,Object> ofertaEnvio = renglonOferta(envio.getIdPrestacionInt(), cantidades[i], importes[i]);
            ofertaEnvio.put("id_detalle", Integer.valueOf(78));
            e.ofertaGanadora.add(ofertaEnvio);
            int estado = helper.guardarCotizacionPersistida(1388, "{445,446}", "{0,NULL}", "{}",
                    Integer.valueOf(8338), null, "prueba");
            RequerimientoCompraDetalle incluido = e.requerimiento.getDetalles().get(0);
            comprobar(estado == 3 && e.commits == 1 && e.requerimiento.getDetalles().size() == 1
                    && incluido.getIdInt() == 445 && incluido.getCantidadInt() == 2
                    && incluido.getPrecioUnitarioEstimado().signum() == 0
                    && e.omitidosAdjudicacion.containsKey(envio.getId()) && e.comparativasEscritas == 0,
                    "Se incluye la prestacion gratuita y se omite el envio sin adjudicar " + cantidades[i] + "/" + importes[i]);
            if (importes[i] != null) {
                comprobar(importes[i].equals(ofertaEnvio.get("importe_unitario")),
                        "El precio original del envio queda en el presupuesto: " + importes[i]);
            }
        }

        Estado e = ofertaParaCierre(buscar, editar);
        e.ofertaGanadora.add(renglonOferta(10415, Integer.valueOf(2), new BigDecimal("10")));
        RequerimientoCompraDetalle envio = copiar(e.origen);
        envio.setId(Integer.valueOf(446));
        envio.setIdPrestacion(Integer.valueOf(10609));
        envio.setCodigoNomenclador("9999009");
        e.requerimiento.getDetalles().add(envio);
        Map<String,Object> envioParcial = renglonOferta(10609, null, new BigDecimal("2500"));
        envioParcial.put("id_detalle", Integer.valueOf(78));
        e.ofertaGanadora.add(envioParcial);
        int estado = helper.guardarCotizacionPersistida(1388, "{445}", "{10}", "{446}",
                Integer.valueOf(8338), null, "prueba");
        comprobar(estado == 3 && e.bajasEscritas == 1 && e.commits == 1 && e.omitidosAdjudicacion.isEmpty()
                && e.requerimiento.getDetalles().size() == 1 && e.requerimiento.getDetalles().get(0).getIdInt() == 445
                && e.comparativasEscritas == 0 && e.ofertaGanadora.get(1).get("cantidad") == null,
                "Quitar manualmente el envio permite cerrar sin que la fila historica parcial bloquee la adjudicacion");
        estado = helper.guardarCotizacionPersistida(1388, "{445}", "{10}", "{}",
                Integer.valueOf(8338), null, "prueba");
        comprobar(estado == 3 && e.commits == 2 && e.bajasEscritas == 1 && e.importesEscritos == 1,
                "El reintento tras la baja manual conserva el presupuesto historico y el detalle activo");
    }

    private static Estado ofertaParaCierre(Field buscar, Field editar) throws Exception {
        Estado e = nuevo(445, 10415, 3);
        e.requerimiento.setEstado(2);
        e.rubrosPrestador.add("INSUMOS_DIABETES");
        e.cabeceraGanadora = true;
        instalar(e, buscar, editar);
        return e;
    }

    private static Map<String,Object> renglonOferta(int prestacion, Integer cantidad, BigDecimal importe) {
        Map<String,Object> fila = fila("id_detalle", Integer.valueOf(77));
        fila.put("id_prestacion", Integer.valueOf(prestacion));
        fila.put("cantidad", cantidad);
        fila.put("importe_unitario", importe);
        return fila;
    }

    private static void probarEdicionAntesDelRp(Field buscar, Field editar) throws Exception {
        EditarRequerimientoCompraHelper helper = new EditarRequerimientoCompraHelper();
        Estado e = nuevoParaBaja();
        e.existeRP = true;
        instalar(e,buscar,editar);
        boolean rechazo = false;
        try { helper.borrarDetalle(1388,445,"prueba"); }
        catch (Exception esperado) { rechazo = esperado.getMessage().indexOf("RP") >= 0; }
        comprobar(rechazo && e.bajasEscritas == 0 && e.rollbacks == 1,
                "La baja de un renglon valida el vinculo de RP bajo el bloqueo de creacion");

        e = nuevoParaBaja();
        e.requerimiento.setEstado(3);
        e.comparativa.add(e.origen.getIdPrestacion());
        instalar(e,buscar,editar);
        helper.borrarDetalle(1388,445,"prueba");
        comprobar(e.bajasEscritas == 1 && e.commits == 1 && e.estadosEscritos == 0
                && e.comparativasEscritas == 0, "COTIZADO permite retirar una de dos prestaciones y conserva las ofertas");
        comprobar(e.eventos.indexOf("LOCK_REQUERIMIENTO_DETALLES") >= 0
                && e.eventos.indexOf("LOCK_REQUERIMIENTO_DETALLES") < e.eventos.indexOf("CONSULTA_RP")
                && e.eventos.indexOf("CONSULTA_RP") < e.eventos.indexOf("CONSULTA_OC"),
                "La comprobacion de RP y OC usa la misma transaccion tras bloquear cabecera y detalle");

        e = nuevo(445,11515,3);
        instalar(e,buscar,editar);
        rechazo = false;
        try { helper.borrarDetalle(1388,445,"prueba"); }
        catch (Exception esperado) { rechazo = esperado.getMessage().indexOf("al menos una") >= 0; }
        comprobar(rechazo && e.bajasEscritas == 0 && e.rollbacks == 1,
                "COTIZADO conserva al menos una prestacion para crear el RP");

        e = nuevoParaBaja();
        e.existeOC = true;
        e.requerimiento.setEstado(3);
        instalar(e,buscar,editar);
        rechazar(e,copiar(e.origen));
        comprobar(e.detallesEscritos == 0 && e.commits == 0 && e.rollbacks == 1,
                "Una OC existente bloquea la correccion aunque el requerimiento figure COTIZADO");

        e = nuevoParaBaja();
        e.existeOC = true;
        instalar(e,buscar,editar);
        rechazo = false;
        try { guardarBajaCotizacion(e,remanente(e),Arrays.asList(Integer.valueOf(445))); }
        catch (Exception esperado) { rechazo = esperado.getMessage().indexOf("orden de compra") >= 0; }
        comprobar(rechazo && e.bajasEscritas == 0 && e.surgeEscritos == 0 && e.rollbacks == 1,
                "Un formulario de cotizacion abierto antes de crear la OC no puede retirar prestaciones");

        e = nuevoParaBaja();
        e.requerimiento.setEstado(1);
        e.existeRP = true;
        instalar(e,buscar,editar);
        rechazo = false;
        try { helper.guardarDetalle(copiar(e.origen),"prueba"); }
        catch (Exception esperado) { rechazo = esperado.getMessage().indexOf("RP") >= 0; }
        comprobar(rechazo && e.detallesEscritos == 0 && e.rollbacks == 1,
                "El guardado estructural de PENDIENTE tampoco modifica prestaciones con RP");

        e = nuevoParaBaja();
        e.requerimiento.setEstado(3);
        instalar(e,buscar,editar);
        rechazo = false;
        try { guardarBajaCotizacion(e,remanente(e),Arrays.asList(Integer.valueOf(445))); }
        catch (Exception esperado) { rechazo = esperado.getMessage().indexOf("actualice") >= 0; }
        comprobar(rechazo && e.bajasEscritas == 0 && e.commits == 0 && e.rollbacks == 1,
                "Un lote obsoleto no informa exito si la baja solicitada sigue activa en COTIZADO");
        e = nuevoParaBaja();
        e.requerimiento.setEstado(3);
        instalar(e,buscar,editar);
        List<RequerimientoCompraDetalle> conservados = remanente(e);
        rechazo = false;
        try { guardarBajaCotizacion(e,conservados,Arrays.asList(Integer.valueOf(444))); }
        catch (EditarRequerimientoCompraHelper.MensajeUsuarioException esperado) {
            rechazo = esperado.getMessage().contains("prestaciones enviadas");
        }
        comprobar(rechazo && e.bajasEscritas == 0 && e.commits == 0,
                "Omitir otro detalle todavia activo impide confirmar una baja como repetida");
        e.requerimiento.getDetalles().remove(e.origen);
        guardarBajaCotizacion(e,conservados,Arrays.asList(Integer.valueOf(445)));
        comprobar(e.bajasEscritas == 0 && e.commits == 1, "El reintento ya aplicado conserva la idempotencia");
    }
    private static void probarBajasConComparativa(Field buscar,Field editar)throws Exception{
        Estado directa=nuevoParaBaja();
        directa.origen.setPrecioUnitarioEstimado(BigDecimal.ZERO);
        directa.comparativa.add(Integer.valueOf(11515));
        instalar(directa,buscar,editar);
        new EditarRequerimientoCompraHelper().borrarDetalle(1388,445,"prueba");
        comprobar(directa.bajasEscritas == 1 && directa.commits == 1 && directa.comparativasEscritas == 0,
                "Baja de prestacion cotizada conserva el presupuesto original");

        Estado cotizacion=nuevoParaBaja();
        List<RequerimientoCompraDetalle> recibidos=remanente(cotizacion);
        // El presupuesto aparece despues de abrir la pantalla de cotizacion.
        cotizacion.comparativa.add(Integer.valueOf(11515));
        instalar(cotizacion,buscar,editar);
        guardarBajaCotizacion(cotizacion,recibidos,Arrays.asList(Integer.valueOf(445)));
        comprobar(cotizacion.bajasEscritas == 1 && cotizacion.commits == 1 && cotizacion.comparativasEscritas == 0,
                "La baja en cotizacion conserva incluso los presupuestos cargados desde que se abrio el formulario");

        Estado sinPresupuesto=nuevoParaBaja();sinPresupuesto.presupuesto=false;instalar(sinPresupuesto,buscar,editar);
        new EditarRequerimientoCompraHelper().borrarDetalle(1388,445,"prueba");
        comprobar(sinPresupuesto.bajasEscritas==1&&sinPresupuesto.commits==1&&sinPresupuesto.comparativasEscritas==0,
                "Baja directa sin presupuesto conserva su comportamiento");
        sinPresupuesto=nuevoParaBaja();sinPresupuesto.presupuesto=false;instalar(sinPresupuesto,buscar,editar);
        guardarBajaCotizacion(sinPresupuesto,remanente(sinPresupuesto),Arrays.asList(Integer.valueOf(445)));
        comprobar(sinPresupuesto.bajasEscritas==1&&sinPresupuesto.importesEscritos==1&&sinPresupuesto.commits==1,
                "Cotizacion parcial sin presupuesto conserva la baja y el importe remanente");

        Estado vaciado=nuevoParaBaja();vaciado.presupuesto=true;instalar(vaciado,buscar,editar);
        new EditarRequerimientoCompraHelper().borrarDetalle(1388,445,"prueba");
        comprobar(vaciado.bajasEscritas==1&&vaciado.commits==1,
                "Baja directa permite presupuesto cuyo renglon comparativo fue vaciado previamente");
        vaciado=nuevoParaBaja();vaciado.presupuesto=true;instalar(vaciado,buscar,editar);
        guardarBajaCotizacion(vaciado,remanente(vaciado),Arrays.asList(Integer.valueOf(445)));
        comprobar(vaciado.bajasEscritas==1&&vaciado.commits==1,
                "Cotizacion permite presupuesto cuyo renglon comparativo fue vaciado previamente");

        Estado compartida=nuevoParaBaja();compartida.requerimiento.getDetalles().get(1).setIdPrestacion(Integer.valueOf(11515));
        compartida.comparativa.add(Integer.valueOf(11515));instalar(compartida,buscar,editar);
        new EditarRequerimientoCompraHelper().borrarDetalle(1388,445,"prueba");
        comprobar(compartida.bajasEscritas==1&&compartida.commits==1&&compartida.comparativasEscritas==0,
                "Baja directa no rechaza si otro detalle vigente representa la misma prestacion cotizada");
        compartida=nuevoParaBaja();compartida.requerimiento.getDetalles().get(1).setIdPrestacion(Integer.valueOf(11515));
        compartida.comparativa.add(Integer.valueOf(11515));instalar(compartida,buscar,editar);
        guardarBajaCotizacion(compartida,remanente(compartida),Arrays.asList(Integer.valueOf(445)));
        comprobar(compartida.bajasEscritas==1&&compartida.commits==1&&compartida.comparativasEscritas==0,
                "Cotizacion conserva importes compartidos mientras quede otra representacion vigente");

        Estado todas=nuevoParaBaja();todas.requerimiento.getDetalles().get(1).setIdPrestacion(Integer.valueOf(11515));
        RequerimientoCompraDetalle tercero=copiar(todas.origen);tercero.setId(Integer.valueOf(447));tercero.setIdPrestacion(Integer.valueOf(11403));
        tercero.setPrecioUnitarioEstimado(null);todas.requerimiento.getDetalles().add(tercero);
        todas.comparativa.add(Integer.valueOf(11515));instalar(todas,buscar,editar);
        List<RequerimientoCompraDetalle> conservados=new ArrayList<RequerimientoCompraDetalle>();conservados.add(copiar(tercero));
        guardarBajaCotizacion(todas,conservados,Arrays.asList(Integer.valueOf(445),Integer.valueOf(446)));
        comprobar(todas.bajasEscritas == 2 && todas.commits == 1 && todas.comparativasEscritas == 0,
                "Retirar las dos filas de la prestacion mantiene su oferta historica y el tercer renglon activo");
    }
    private static Estado nuevoParaBaja()throws Exception{
        Estado e=nuevo(445,11515,3);e.requerimiento.setEstado(2);
        RequerimientoCompraDetalle otro=copiar(e.origen);otro.setId(Integer.valueOf(446));otro.setIdPrestacion(Integer.valueOf(11403));
        otro.setPrecioUnitarioEstimado(null);otro.setPrecioTotalEstimado(null);e.requerimiento.getDetalles().add(otro);return e;
    }
    private static List<RequerimientoCompraDetalle> remanente(Estado e){
        List<RequerimientoCompraDetalle> recibidos=new ArrayList<RequerimientoCompraDetalle>();
        recibidos.add(copiar(e.requerimiento.getDetalles().get(1)));return recibidos;
    }
    private static void guardarBajaCotizacion(Estado e,List<RequerimientoCompraDetalle> detalles,List<Integer> bajas)throws Exception{
        new EditarRequerimientoCompraHelper().guardarAvanceCotizacion(1388,detalles,bajas,false,"prueba");
    }
    private static void rechazar(Estado e,RequerimientoCompraDetalle entrada)throws Exception{
        boolean fallo=false;try{new EditarRequerimientoCompraHelper().corregirItem(entrada,"prueba");}
        catch(Exception esperada){fallo=true;}comprobar(fallo,"Operacion invalida rechazada por Helper real");
    }
    private static void comprobar(boolean valor,String nombre)throws Exception{
        if(!valor)throw new Exception("FALLO: "+nombre);pruebas++;System.out.println("OK "+nombre);
    }
    interface OperacionReserva {
        String ejecutar() throws Exception;
    }

    static String probarReservaEnTransaccion(RequerimientoCompra requerimiento, int caso,
            OperacionReserva operacion) throws Exception {
        Field buscar = BusquedaRequerimientoCompraServiceUtil.class.getDeclaredField("instance");
        Field editar = EditarRequerimientoCompraServiceUtil.class.getDeclaredField("instance");
        buscar.setAccessible(true);
        editar.setAccessible(true);
        Object lecturaAnterior = buscar.get(null);
        Object edicionAnterior = editar.get(null);
        Estado e = nuevo(445, 10415, 3);
        e.requerimiento = requerimiento;
        e.existeRP = true;
        e.rpEsperado = 68180;
        e.fallarReserva = caso == 1;
        e.falloCommitCotizacion = caso == 2;
        try {
            instalar(e, buscar, editar);
            String token = operacion.ejecutar();
            comprobar(caso == 0 && token != null && token.equals(e.tokenConfirmado)
                    && e.commits == 1 && e.rollbacks == 0 && e.estadosEscritos == 1
                    && e.requerimiento.getEstado() == 6, "CAS y reserva se confirman en la misma conexion");
            return token;
        } catch (Exception ex) {
            comprobar(caso != 0 && e.intentosReserva == 1 && e.estadosEscritos == 1
                    && e.commits == (caso == 2 ? 1 : 0) && e.rollbacks == 1
                    && e.requerimiento.getEstado() == 4 && e.tokenConfirmado == null,
                    "Rollback conserva estado y revierte reserva tras fallo de INSERT o de commit: " + caso + " " + ex);
            throw ex;
        } finally {
            buscar.set(null, lecturaAnterior);
            editar.set(null, edicionAnterior);
        }
    }

    interface PostAutorizar {
        String enviar(int id) throws Exception;
    }

    // La Action real recibe dos POST. Cada apertura tiene su propia conexion JDBC simulada.
    static void verificarReenvioAutorizar(PostAutorizar post) throws Exception {
        Field buscar = BusquedaRequerimientoCompraServiceUtil.class.getDeclaredField("instance");
        Field editar = EditarRequerimientoCompraServiceUtil.class.getDeclaredField("instance");
        buscar.setAccessible(true);
        editar.setAccessible(true);
        Object anteriorBusqueda = buscar.get(null);
        Object anteriorEdicion = editar.get(null);
        try {
            Estado e = nuevo(445, 10415, 3);
            e.requerimiento.setEstado(6);
            e.existeRP = true;
            e.configuracionAutomatico.put("COMPRAS_ROLES", "AUTORIZAR=AUTORIZAR_COMPRAS");
            instalar(e, buscar, editar);
            String primero = post.enviar(1388);
            comprobar(primero.contains("data-compras-guardado=\"true\"") && e.requerimiento.getEstado() == 7
                    && e.commits == 1 && e.estadosEscritos == 1, "Primer POST confirma un cambio 6 a 7");
            comprobar(Integer.valueOf(6).equals(e.parametrosCabecera.get(Integer.valueOf(4)))
                    && "recuperacion_action_fixture".equals(e.parametrosCabecera.get(Integer.valueOf(2))),
                    "CAS usa el estado anterior y el usuario autorizado");
            String segundo = post.enviar(1388);
            comprobar(segundo.contains("data-compras-guardado=\"false\"")
                    && segundo.contains("El requerimiento ya est\u00e1 autorizado.")
                    && e.requerimiento.getEstado() == 7 && e.estadosEscritos == 1 && e.commits == 1 && e.rollbacks == 1,
                    "POST repetido informa estado vigente y no ejecuta otro cambio");
            comprobar(Collections.frequency(e.eventos, "LOCK_REQUERIMIENTO_DETALLES") == 2,
                    "Los dos POST consultan bajo el bloqueo transaccional del requerimiento");
        } finally {
            buscar.set(null, anteriorBusqueda);
            editar.set(null, anteriorEdicion);
        }
    }

    private static void instalar(Estado e,Field buscar,Field editar)throws Exception{
        buscar.set(null,new Lecturas(e));editar.set(null,new Escrituras(e));
    }
    private static Estado nuevo(int detalle,int id,int tipo)throws Exception{
        Estado e=new Estado();e.origen=new RequerimientoCompraDetalle();
        e.origen.setId(Integer.valueOf(detalle));e.origen.setIdRequerimientoCompra(1388);
        e.origen.setTipoItem("NOMENCLADOR");e.origen.setIdPrestacion(Integer.valueOf(id));
        e.origen.setIdTipoNomenclador(Integer.valueOf(tipo));e.origen.setIdTipoPrestacion(Integer.valueOf(8));
        e.origen.setCodigoNomenclador("ORIGEN");e.origen.setDescripcionNomenclador("HISTORICO");
        e.origen.setCantidad(Integer.valueOf(1));e.origen.setPrecioUnitarioEstimado(new BigDecimal("10.00"));
        e.origen.setPrecioTotalEstimado(new BigDecimal("77.00"));e.origen.setObservaciones("NO CAMBIAR");
        e.requerimiento=RequerimientoCompra.paraMapeo();e.requerimiento.setIdRequerimientoCompra(1388);
        e.requerimiento.setIdSector(Integer.valueOf(2));e.requerimiento.setEstado(3);
        e.requerimiento.setDetalles(new ArrayList<RequerimientoCompraDetalle>());e.requerimiento.getDetalles().add(e.origen);
        e.canonicos.put(Integer.valueOf(id),nom(id,tipo,"ORIGEN","CANONICO ACTUAL DISTINTO"));
        e.canonicos.put(Integer.valueOf(300),nom(300,15,"NUEVO","NUEVA"));
        e.con=(Connection)Proxy.newProxyInstance(ComprasCorreccionJavaTransaccionTest.class.getClassLoader(),
                new Class[]{Connection.class},e);return e;
    }
    private static Nomenclador nom(int id,int tipo,String codigo,String descripcion){
        Nomenclador n=new Nomenclador();n.setId_prestacion(id);n.setId_tipo_nomenclador(tipo);
        n.setCodigo(codigo);n.setDescripcion(descripcion);return n;
    }
    private static RequerimientoCompraDetalle copiar(RequerimientoCompraDetalle d){
        RequerimientoCompraDetalle c=new RequerimientoCompraDetalle();c.setId(d.getId());
        c.setIdRequerimientoCompra(d.getIdRequerimientoCompra());c.setTipoItem(d.getTipoItem());
        c.setIdPrestacion(d.getIdPrestacion());c.setIdTipoNomenclador(d.getIdTipoNomenclador());
        c.setIdTipoPrestacion(d.getIdTipoPrestacion());c.setCodigoNomenclador(d.getCodigoNomenclador());
        c.setDescripcionNomenclador(d.getDescripcionNomenclador());c.setCantidad(d.getCantidad());
        c.setPrecioUnitarioEstimado(d.getPrecioUnitarioEstimado());c.setPrecioTotalEstimado(d.getPrecioTotalEstimadoInformado());
        c.setIdPrestador(d.getIdPrestador());c.setObservaciones(d.getObservaciones());return c;
    }
    private static RequerimientoCompraDetalle seleccionNueva(Estado e){
        RequerimientoCompraDetalle c=copiar(e.origen);c.setIdPrestacion(Integer.valueOf(300));
        c.setIdTipoNomenclador(Integer.valueOf(15));c.setCodigoNomenclador("NUEVO");c.setDescripcionNomenclador("NUEVA");return c;
    }
    private static class Escrituras extends EditarRequerimientoCompraServiceImpl{
        private final Estado e;Escrituras(Estado estado){e=estado;}
        public Transaccion abrirTransaccion()throws Exception{
            e.cerrada = false;
            e.con = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{Connection.class}, e);
            Constructor<Transaccion> constructor=Transaccion.class.getDeclaredConstructor(
                    EditarRequerimientoCompraServiceImpl.class,Connection.class);
            constructor.setAccessible(true);return constructor.newInstance(this,e.con);
        }
    }
    private static class Lecturas extends BusquedaRequerimientoCompraServiceImpl{
        private final Estado e;Lecturas(Estado estado){e=estado;}
        private void con(Connection con)throws Exception{if(con!=e.con)throw new Exception("Otra conexion");}
        public RequerimientoCompra getRequerimientoCompra(Connection con,int id)throws Exception{con(con);return e.requerimiento;}
        public RequerimientoCompra getRequerimientoPersistido(Connection con,int id)throws Exception{return getRequerimientoCompra(con,id);}
        public Nomenclador obtenerNomencladorCanonico(Connection con,int id)throws Exception{con(con);return e.canonicos.get(Integer.valueOf(id));}
        public List<RequerimientoCompraDetalle> getDetalles(Connection con,int id)throws Exception{
            con(con);if(id!=e.requerimiento.getIdRequerimientoCompra())throw new Exception("Otro requerimiento");
            e.lecturasDetallesAutomaticos++;return e.requerimiento.getDetalles();
        }

        public List<RequerimientoCompraDetalle> getDetallesPersistidos(Connection con,int id)throws Exception{return getDetalles(con,id);}

        public List<TipoPrestacionCompra> listarTiposPrestacion(Connection con)throws Exception{
            con(con);TipoPrestacionCompra t=new TipoPrestacionCompra();t.setId(Integer.valueOf(8));
            t.setIdSector(Integer.valueOf(2));t.setDescripcion("INSUMOS DIABETES");
            List<TipoPrestacionCompra> l=new ArrayList<TipoPrestacionCompra>();l.add(t);return l;
        }
        public List<RequerimientoCompraSector> listarSectores(Connection con)throws Exception{
            con(con);List<RequerimientoCompraSector> l=new ArrayList<RequerimientoCompraSector>();
            l.add(new RequerimientoCompraSector(Integer.valueOf(2)));return l;
        }
        public List<SectorNomencladorCompra> listarAsociacionesNomenclador(Connection con,int id)throws Exception{
            con(con);e.matricesLeidas++;SectorNomencladorCompra a=new SectorNomencladorCompra();
            String[] campos={"idSector","idTipoPrestacion","idTipoNomenclador","idTipoNomencladorCatalogo"};
            int[] valores={2,8,15,15};for(int i=0;i<campos.length;i++){
                Field f=SectorNomencladorCompra.class.getDeclaredField(campos[i]);f.setAccessible(true);f.set(a,Integer.valueOf(valores[i]));}
            List<SectorNomencladorCompra> l=new ArrayList<SectorNomencladorCompra>();l.add(a);return l;
        }
        public List<RequerimientoCompraPresupuesto> listarPresupuestos(Connection con,int id)throws Exception{
            con(con);List<RequerimientoCompraPresupuesto> l=new ArrayList<RequerimientoCompraPresupuesto>();
            if(e.presupuesto){RequerimientoCompraPresupuesto p=new RequerimientoCompraPresupuesto();
                p.setIdRequerimiento(Integer.valueOf(id));p.setTipoDocumento(Integer.valueOf(1));p.setIdPrestador(Integer.valueOf(8338));p.setDlFileEntryId(e.presupuestoSinDocumento ? null : Long.valueOf(12));l.add(p);}return l;
        }
        public List<RequerimientoCompraPresupuesto> listarDocumentos(Connection con,int id,int tipo)throws Exception{
            con(con);List<RequerimientoCompraPresupuesto> l=new ArrayList<RequerimientoCompraPresupuesto>();
            if (tipo == 1 && e.conDocumentoCambio) {
                RequerimientoCompraPresupuesto doc = new RequerimientoCompraPresupuesto();
                doc.setTipoDocumento(Integer.valueOf(1));
                doc.setIdRequerimiento(Integer.valueOf(id));
                doc.setIdPrestador(Integer.valueOf(8338));
                doc.setDlGroupId(Long.valueOf(12));
                doc.setDlFolderId(Long.valueOf(13));
                doc.setDlFileEntryId(Long.valueOf(14));
                doc.setNombrePersistido("presupuesto-8338.pdf");
                l.add(doc);
            }
            if(e.empresaAdjudicada){RequerimientoCompraPresupuesto p=new RequerimientoCompraPresupuesto();
                p.setIdRequerimiento(Integer.valueOf(id));p.setTipoDocumento(Integer.valueOf(3));
                p.setEmpresaAdjudicada(true);p.setDescripcionEmpresa("EMPRESA TEST");p.setDlFileEntryId(Long.valueOf(12));l.add(p);}return l;
        }
        public String getConfiguracionCompra(String clave)throws Exception{
            if(e.configuracionAutomatico.containsKey(clave))return e.configuracionAutomatico.get(clave);
            if("COMPRAS_ESTADOS_IDS".equals(clave))return e.estados;
            if("COMPRAS_TRANSICIONES_ESTADO".equals(clave))return e.transiciones;
            if("COMPRAS_ESTADOS_ANULAR".equals(clave))return "1;2;3";
            if("COMPRAS_ESTADOS_ELIMINAR_DETALLE".equals(clave))return "1;2;3";
            if("COMPRAS_ESTADOS_EDITAR_OBSERVACION_INTERNA".equals(clave))return "1;2;3;4;5;6;7;99";
            if("COMPRAS_SECTORES_SIN_COTIZACION_PRESTADOR".equals(clave))return "RRHH;SISTEMAS";
            if("COMPRAS_SECTORES_DETALLE_OBSERVACION".equals(clave))return "RRHH;LEGALES;SISTEMAS;OTROS";
            if("COMPRAS_ESTADOS_ENVIO".equals(clave))return "PENDIENTE=PENDIENTE;PROCESANDO=PROCESANDO;ENVIADO=ENVIADO;COTIZADO=COTIZADO;ERROR=ERROR;EMAIL_INVALIDO=EMAIL_INVALIDO";
            if("COMPRAS_ESTADOS_CORREGIR_ITEM".equals(clave))return "1;2;3";
            if("COMPRAS_EXCEPCIONES_PRESTADOR_REQUERIMIENTO".equals(clave))return e.excepcion;
            throw new Exception("Configuracion inesperada: "+clave);
        }
        public String getConfiguracionCompra(String clave,Connection con)throws Exception{con(con);return getConfiguracionCompra(clave);}
    }
    private static class Estado implements InvocationHandler{
        Connection con;RequerimientoCompra requerimiento;RequerimientoCompraDetalle origen;
        Map<Integer,Nomenclador> canonicos=new HashMap<Integer,Nomenclador>();
        Map<String,String> configuracionAutomatico=new HashMap<String,String>();
        int lecturasDetallesAutomaticos,intentosInsertarAutomatico;
        RequerimientoCompraDetalle bajaArchivada;
        Map<Integer,Object> registroCambioRenglon;
        int fichaExcepcionRubro;

        Integer estadoPendiente;
        String tokenPendiente, tokenConfirmado;
        int rpEsperado = 88;
        int intentosReserva;
        boolean fallarReserva;
        boolean cabeceraGanadora;
        boolean conDocumentoCambio;
        boolean falloRollbackCotizacion, falloCommitCotizacion;
        List<Map<String,Object>> ofertaGanadora = new ArrayList<Map<String,Object>>();
        boolean cantidadesAdjudicadas;
        Set<Integer> prestacionesBaja = new HashSet<Integer>();
        Set<Integer> bajasManualesPendientes = new HashSet<Integer>();
        Map<Integer,RequerimientoCompraDetalle> omitidosAdjudicacion = new HashMap<Integer,RequerimientoCompraDetalle>();
        Map<Integer, Boolean> respaldoRenglones = new HashMap<Integer, Boolean>();
        Map<Integer,RequerimientoCompraDetalle> adjudicadosPendientes = new HashMap<Integer,RequerimientoCompraDetalle>();

        List<Integer> comparativa=new ArrayList<Integer>();List<String> rubrosPrestador=new ArrayList<String>();
        List<String> eventos=new ArrayList<String>();Map<Integer,Object> parametrosDetalle;
        String excepcion="1297=33719082799";boolean proveedorSolicita=true,proveedorBaja;
        String sectorDescripcion="PRESTACIONES MEDICAS",estadoRp="VINCULADO";boolean vinculoBaja,empresaAdjudicada;
        boolean existeRP,existeOC,falloDetalle,cerrada;int commits,rollbacks,detallesEscritos,comparativasEscritas,llamadasReglaSQL,matricesLeidas;
        String usuarioActual="db_actual";int lecturasUsuario;String sqlDetalle,sqlCabecera;Map<Integer,Object> parametrosCabecera;
        String estados="PENDIENTE=1;A_COTIZAR=2;COTIZADO=3;RECLAMO_RP=4;ORDEN_COMPRA=5;PARA_AUTORIZAR=6;AUTORIZADO=7;ANULADO=99";
        String transiciones="1=2,99;2=3,99;3=4,99;4=6;6=7";
        String envio="COTIZADO";boolean presupuesto=true,presupuestoSinDocumento,rpBaja,falloEstado;int estadosEscritos,bajasEscritas,importesEscritos,surgeEscritos,cabecerasEscritas,observacionesEscritas;

        public Object invoke(Object proxy,Method method,Object[] args)throws Throwable{
            String nombre=method.getName();
            if ("commit".equals(nombre)) {
                commits++;
                if (falloCommitCotizacion) throw new SQLException("Fallo de commit simulado");
                List<RequerimientoCompraDetalle> activos = requerimiento.getDetalles();
                for (int i = activos.size() - 1; i >= 0; i--) {
                    if (bajasManualesPendientes.contains(activos.get(i).getId())) {
                        prestacionesBaja.add(activos.get(i).getIdPrestacion());
                        activos.remove(i);
                        continue;
                    }
                    RequerimientoCompraDetalle adjudicado = adjudicadosPendientes.get(activos.get(i).getId());
                    if (adjudicado == null) continue;
                    if (adjudicado.getCantidadInt() == 0) {
                        omitidosAdjudicacion.put(adjudicado.getId(), adjudicado);
                        prestacionesBaja.add(adjudicado.getIdPrestacion());
                        activos.remove(i);
                    } else {
                        activos.set(i, adjudicado);
                    }
                }
                if (!adjudicadosPendientes.isEmpty()) cantidadesAdjudicadas = true;
                adjudicadosPendientes.clear();
                bajasManualesPendientes.clear();
                if (estadoPendiente != null) requerimiento.setEstado(estadoPendiente.intValue());
                if (tokenPendiente != null) tokenConfirmado = tokenPendiente;
                tokenPendiente = null;
                estadoPendiente = null;
                return null;
            }
            if ("rollback".equals(nombre)) {
                rollbacks++;
                adjudicadosPendientes.clear();
                bajasManualesPendientes.clear();
                tokenPendiente = null;
                estadoPendiente = null;
                if (falloRollbackCotizacion) throw new SQLException("Fallo de rollback simulado");
                return null;
            }
            if("close".equals(nombre)){cerrada=true;return null;}if("isClosed".equals(nombre))return Boolean.valueOf(cerrada);
            if("setAutoCommit".equals(nombre))return null;if("getAutoCommit".equals(nombre))return Boolean.FALSE;
            if("prepareCall".equals(nombre)||"prepareStatement".equals(nombre))return sentencia((String)args[0]);
            throw new UnsupportedOperationException(nombre);
        }
        private Object sentencia(final String sql)throws Exception{
            final Estado estado=this;
            if(sql.contains("corregir_item_requerimiento")){llamadasReglaSQL++;throw new Exception("CALL legacy prohibido en prueba");}
            if(sql.contains("compras.insertar_concepto_automatico(")){
                intentosInsertarAutomatico++;throw new Exception("No debe insertar un automatico compatible ya existente");
            }

            Class<?> api=sql.startsWith("{call")?CallableStatement.class:PreparedStatement.class;
            return Proxy.newProxyInstance(ComprasCorreccionJavaTransaccionTest.class.getClassLoader(),new Class[]{api},
                new InvocationHandler(){Map<Integer,Object> parametros=new HashMap<Integer,Object>();
                public Object invoke(Object proxy,Method method,Object[] args)throws Throwable{
                    String n=method.getName();if(n.startsWith("set")){parametros.put((Integer)args[0],"setNull".equals(n)?null:args[1]);return null;}
                    if("close".equals(n))return null;
                    if("execute".equals(n) && sql.contains("compras.bloquear_requerimiento_y_detalles(")){
                        eventos.add("LOCK_REQUERIMIENTO_DETALLES");
                        return Boolean.TRUE;
                    }
                    if ("execute".equals(n) && sql.contains("compras.bloquear_documentos_autorizacion(")) {
                        eventos.add("LOCK_DOCUMENTOS");
                        return Boolean.TRUE;
                    }
                    if("executeQuery".equals(n)){
                        List<Map<String,Object>> filas=new ArrayList<Map<String,Object>>();
                        if (sql.contains("compras.consulta_huella_autorizacion(")) {
                            filas.add(fila("huella", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"));
                        } else if (sql.contains("compras.insertar_reserva_correo_autorizacion(")) {
                            intentosReserva++;
                            if (estadoPendiente == null || estadoPendiente.intValue() != 6 || commits != 0
                                    || !eventos.contains("LOCK_DOCUMENTOS")) throw new SQLException("Reserva sin CAS y bloqueo previos");
                            if (fallarReserva) throw new SQLException("INSERT de reserva rechazado");
                            tokenPendiente = (String) parametros.get(Integer.valueOf(2));
                            filas.add(fila("1", Integer.valueOf(1)));
                        } else if (sql.contains("compras.tiene_excepcion_rubro_cotizacion(")) {
                            filas.add(fila("1", Boolean.valueOf(fichaExcepcionRubro > 0
                                    && Integer.valueOf(requerimiento.getIdRequerimientoCompra()).equals(parametros.get(Integer.valueOf(1)))
                                    && Integer.valueOf(fichaExcepcionRubro).equals(parametros.get(Integer.valueOf(2))))));
                        } else if (sql.contains("compras.renglones_baja_manual(")) {
                            if (bajaArchivada != null && bajaArchivada.getId().equals(parametros.get(Integer.valueOf(2)))) {
                                Map<String,Object> baja = fila("id_detalle", bajaArchivada.getId());
                                baja.put("id_prestacion", bajaArchivada.getIdPrestacion());
                                baja.put("id_tipo_prestacion", bajaArchivada.getIdTipoPrestacion());
                                baja.put("id_tipo_nomenclador", bajaArchivada.getIdTipoNomenclador());
                                baja.put("codigo", bajaArchivada.getCodigoNomenclador());
                                baja.put("descripcion", bajaArchivada.getDescripcionNomenclador());
                                baja.put("cantidad", bajaArchivada.getCantidad());
                                baja.put("observaciones", bajaArchivada.getObservaciones());
                                filas.add(baja);
                            }
                        } else if (sql.contains("compras.insertar_detalle_requerimiento(")) {
                            detallesEscritos++;
                            sqlDetalle = sql;
                            parametrosDetalle = new HashMap<Integer,Object>(parametros);
                            filas.add(fila("1", Integer.valueOf(900)));
                        } else if (sql.contains("compras.registrar_sustitucion_detalle(")) {
                            registroCambioRenglon = new HashMap<Integer,Object>(parametros);
                            filas.add(fila("1", parametros.get(Integer.valueOf(3))));
                        } else if (sql.contains("compras.actualizar_referencia_en_comparativas(")) {
                            if(!parametros.get(Integer.valueOf(1)).equals(parametros.get(Integer.valueOf(4))))comparativasEscritas++;
                            filas.add(fila("1",Integer.valueOf(comparativasEscritas>0?1:0)));
                        } else if (sql.contains("compras.actualizar_observacion_interna(")) {
                            observacionesEscritas++; filas.add(fila("1",Integer.valueOf(1)));
                        } else if (sql.contains("compras.actualizar_estado_vigente(") || sql.contains("compras.anular_estado_vigente(")) {
                            estadosEscritos++; parametrosCabecera=new HashMap<Integer,Object>(parametros);
                            if (!falloEstado) estadoPendiente = (Integer) parametros.get(Integer.valueOf(1));
                            filas.add(fila("1",Integer.valueOf(falloEstado?0:1)));
                        } else if (sql.contains("compras.actualizar_surge_vigente(")) {
                            surgeEscritos++; filas.add(fila("1",Integer.valueOf(1)));
                        } else if (sql.contains("compras.bajar_detalle_activo(")) {
                            bajasManualesPendientes.add((Integer) parametros.get(Integer.valueOf(3)));
                            bajasEscritas++; filas.add(fila("1",Integer.valueOf(1)));
                        } else if (sql.contains("compras.listar_detalles_omitidos_por_adjudicacion(")) {
                            for (RequerimientoCompraDetalle omitido : omitidosAdjudicacion.values()) {
                                if (Integer.valueOf(omitido.getIdRequerimientoCompra()).equals(parametros.get(Integer.valueOf(1)))
                                        && omitido.getIdPrestador().equals(parametros.get(Integer.valueOf(2)))) {
                                    Map<String,Object> baja = fila("id_detalle", omitido.getId());
                                    baja.put("id_prestacion", omitido.getIdPrestacion());
                                    baja.put("1", omitido.getId());
                                    baja.put("2", omitido.getIdPrestacion());
                                    filas.add(baja);
                                }
                            }
                        } else if (sql.contains("compras.tiene_cantidades_adjudicadas(")) {
                            if (!Integer.valueOf(requerimiento.getIdRequerimientoCompra()).equals(parametros.get(Integer.valueOf(1)))) {
                                throw new SQLException("Consulta de cantidades adjudicadas para otro requerimiento");
                            }
                            filas.add(fila("1", Boolean.valueOf(cantidadesAdjudicadas)));
                        } else if (sql.contains("compras.respaldo_sustituciones_detalle(")) {
                            for (Map.Entry<Integer, Boolean> respaldo : respaldoRenglones.entrySet()) {
                                Map<String,Object> r = fila("id_detalle", respaldo.getKey());
                                r.put("pdf_nuevo", respaldo.getValue());
                                filas.add(r);
                            }
                        } else if (sql.contains("compras.actualizar_detalle_adjudicado(")) {
                            int actualizadas = 0;
                            for (RequerimientoCompraDetalle original : requerimiento.getDetalles()) {
                                if (original.getId().equals(parametros.get(Integer.valueOf(7)))
                                        && Integer.valueOf(original.getIdRequerimientoCompra()).equals(parametros.get(Integer.valueOf(6)))
                                        && "prueba".equals(parametros.get(Integer.valueOf(5)))) {
                                    RequerimientoCompraDetalle guardado = copiar(original);
                                    guardado.setCantidad((Integer) parametros.get(Integer.valueOf(1)));
                                    guardado.setPrecioUnitarioEstimado((BigDecimal) parametros.get(Integer.valueOf(2)));
                                    guardado.setPrecioTotalEstimado((BigDecimal) parametros.get(Integer.valueOf(3)));
                                    guardado.setIdPrestador((Integer) parametros.get(Integer.valueOf(4)));
                                    adjudicadosPendientes.put(guardado.getId(), guardado);
                                    actualizadas++;
                                }
                            }
                            importesEscritos += actualizadas;
                            filas.add(fila("1", Integer.valueOf(actualizadas)));
                        } else if (sql.contains("compras.actualizar_importes_detalle(")) {
                            importesEscritos++; parametrosDetalle=new HashMap<Integer,Object>(parametros);
                            filas.add(fila("1",Integer.valueOf(1)));
                        } else if(sql.contains("compras.usuario_conexion_compras(")){lecturasUsuario++;if(usuarioActual!=null)filas.add(fila("1",usuarioActual));}
                        else if (sql.contains("compras.listar_comparativas(")) {
                            Integer prestadorEsperado = cabeceraGanadora || origen.getIdPrestador() == null
                                    ? Integer.valueOf(8338) : origen.getIdPrestador();
                            if (!Integer.valueOf(1388).equals(parametros.get(Integer.valueOf(1)))
                                    || !prestadorEsperado.equals(parametros.get(Integer.valueOf(2)))) {
                                throw new SQLException("El cierre debe consultar solo el adjudicado y requerimiento actual");
                            }
                            Map<String,Object> cabecera = fila("id_comparativa", cabeceraGanadora ? Integer.valueOf(23) : null);
                            cabecera.put("prestador_id", prestadorEsperado);
                            filas.add(cabecera);
                        } else if (sql.contains("compras.listar_omitidos_ofertados_comparativa(")) {
                            for (RequerimientoCompraDetalle omitido : omitidosAdjudicacion.values()) {
                                Map<String,Object> f = fila("id_detalle", omitido.getId());
                                f.put("id_prestacion", omitido.getIdPrestacion());
                                f.put("codigo", omitido.getCodigoNomenclador());
                                f.put("descripcion", omitido.getDescripcionNomenclador());
                                filas.add(f);
                            }
                        } else if (sql.contains("compras.listar_detalles_comparativa(")) {
                            if (!Integer.valueOf(23).equals(parametros.get(Integer.valueOf(1)))) {
                                throw new SQLException("Cabecera inesperada");
                            }
                            for (Map<String,Object> renglon : ofertaGanadora) {
                                Map<String,Object> oferta = new HashMap<String,Object>(renglon);
                                boolean consultarBajas = Integer.valueOf(1388).equals(parametros.get(Integer.valueOf(2)));
                                oferta.put("baja_real", Boolean.valueOf(consultarBajas && prestacionesBaja.contains(oferta.get("id_prestacion"))));
                                filas.add(oferta);
                            }
                        }
                        else if(sql.contains("compras.buscar_orden_para_edicion(")){eventos.add("CONSULTA_OC");if(existeOC)filas.add(fila("1",Integer.valueOf(1)));}
                        else if(sql.contains("compras.buscar_vinculo_rp_para_edicion(")){eventos.add("CONSULTA_RP");if(existeRP)filas.add(fila("1",Integer.valueOf(1)));}
                        else if(sql.contains("compras.bloquear_prestaciones_de_comparativas(")){eventos.add("LOCK_COMPARATIVAS");for(Integer id:comparativa)filas.add(fila("1",id));}
                        else if(sql.contains("compras.bloquear_sector_para_edicion(")){
                            Map<String,Object> f=fila("descripcion",sectorDescripcion);f.put("requiere_afiliado",Boolean.FALSE);f.put("activo",Boolean.TRUE);f.put("baja_fecha",null);filas.add(f);
                        }else if(sql.contains("compras.relaciones_rp_para_edicion(")){
                            if(existeRP){Map<String,Object> f=fila("estado",estadoRp);f.put("id_reclamo_prestacional",Integer.valueOf(rpEsperado));f.put("rp_id",Integer.valueOf(rpEsperado));
                                f.put("rp_baja",rpBaja?new Timestamp(1):null);f.put("vinculo_baja",vinculoBaja?new Timestamp(1):null);filas.add(f);}
                        }else if(sql.contains("compras.bloquear_estado_prestador_cotizacion(")){if(envio!=null){Map<String,Object> f=fila("estado_envio",envio);f.put("1",envio);filas.add(f);}}
                        else if(sql.contains("compras.actualizar_cabecera_requerimiento(")){
                            sqlCabecera=FuncionesComprasFixture.cuerpo(sql);parametrosCabecera=new HashMap<Integer,Object>(parametros);cabecerasEscritas++;filas.add(fila("1",Integer.valueOf(1388)));
                        }else if(sql.contains("compras.corregir_detalle_activo(")||sql.contains("compras.actualizar_detalle_requerimiento(")){
                            if(falloDetalle)throw new SQLException("Fallo parcial simulado");
                            sqlDetalle=FuncionesComprasFixture.cuerpo(sql);parametrosDetalle=new HashMap<Integer,Object>(parametros);detallesEscritos++;
                            filas.add(fila("1",origen.getId()));
                        }else if(sql.contains("compras.prestador_para_correccion(")){
                            Map<String,Object> f=fila("id_prestador",Integer.valueOf(8338));f.put("cuit","20111111112");
                            f.put("baja_fecha",proveedorBaja?new Timestamp(1):null);
                            f.put("solicitar_cotizacion",Boolean.valueOf(proveedorSolicita));filas.add(f);
                        } else if (sql.contains("compras.rubros_prestador_para_correccion(")) {
                            for (String rubro : rubrosPrestador) {
                                // SETOF text expone una sola columna con el nombre de la funcion.
                                Map<String,Object> filaRubro = fila("rubros_prestador_para_correccion", rubro);
                                filaRubro.put("1", rubro);
                                filas.add(filaRubro);
                            }
                        }
                        else throw new Exception("SELECT inesperado: "+sql);
                        return resultado(filas);
                    }
                    throw new UnsupportedOperationException(n);
                }});
        }
    }
    private static Map<String,Object> fila(String campo,Object valor){Map<String,Object> f=new HashMap<String,Object>();f.put(campo,valor);return f;}
    private static ResultSet resultado(final List<Map<String,Object>> filas){
        return (ResultSet)Proxy.newProxyInstance(ComprasCorreccionJavaTransaccionTest.class.getClassLoader(),new Class[]{ResultSet.class},
            new InvocationHandler(){int pos=-1;boolean nulo;
            public Object invoke(Object proxy,Method method,Object[] args)throws Throwable{
                String n=method.getName();if("next".equals(n))return Boolean.valueOf(++pos<filas.size());
                if("close".equals(n))return null;if("wasNull".equals(n))return Boolean.valueOf(nulo);
                Object valor=filas.get(pos).get(String.valueOf(args[0]));nulo=valor==null;
                if("getInt".equals(n))return valor!=null?valor:Integer.valueOf(0);
                if("getObject".equals(n)||"getString".equals(n)||"getTimestamp".equals(n)||"getDate".equals(n)||"getBigDecimal".equals(n))return valor;
                if("getBoolean".equals(n))return valor!=null?valor:Boolean.FALSE;
                throw new UnsupportedOperationException(n);
            }});
    }
}