package ar.com.ospim.farmaciaOspim.services;

import java.sql.Timestamp;
import java.util.List;

import ar.com.ospim.farmaciaOspim.beans.ImportacionVademecumAdmifarm;
import ar.com.ospim.farmaciaOspim.beans.ImportacionVademecumAdmifarm.Registro;
import ar.com.ospim.farmaciaOspim.beans.ImportacionVademecumAdmifarm.Resumen;

public interface VademecumAdmifarmService {

    public List<Registro> getRegistrosVigentes(String tipo) throws Exception;

    public List<Resumen> getListado(String tipo) throws Exception;

    // Cada elemento contiene Timestamp fecha y Long cantidad, en ese orden.
    public List<Object[]> getImportaciones(String tipo) throws Exception;

    // Conserva el historico y reemplaza el vigente en una sola transaccion.
    public ImportacionVademecumAdmifarm importar(String tipo,
            List<Registro> registros) throws Exception;

    public ImportacionVademecumAdmifarm getImportacion(String tipo,
            Timestamp fecha) throws Exception;
}
