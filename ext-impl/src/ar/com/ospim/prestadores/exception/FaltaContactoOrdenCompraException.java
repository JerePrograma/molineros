package ar.com.ospim.prestadores.exception;

import com.liferay.portal.SystemException;

public class FaltaContactoOrdenCompraException extends SystemException {
    private static final long serialVersionUID = 1L;

    public FaltaContactoOrdenCompraException() {
        super("Para solicitar cotizaciones, cargue un correo de tipo ORDEN DE COMPRA en un lugar de atenci\u00f3n vigente.");
    }
}
