package ar.com.ospim.prestadores.action;

import ar.com.ospim.global.beans.ContactoElectronico;
import ar.com.ospim.liquidaciones.beans.ContactoElectronicoPrestador;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.ResultSet;
import java.util.List;
import java.util.Collections;
import ar.com.ospim.liquidaciones.beans.PrestadorLugarAtencion;

/** Ejecuta el validador de la entrada de ABM y el mapping real al volver a consultar. */
public class ComprasContactoComprasValidacionTest {
    private static void exigir(boolean condicion, String detalle) {
        if (!condicion) throw new AssertionError(detalle);
    }
    public static void main(String[] args) throws Exception {
        for (String valido : new String[] { "compras@example.invalid", "compras+oc@example.invalid" }) {
            exigir(ContactoElectronicoPrestador.emailOrdenCompraValido(valido), "correo C valido");
        }
        for (String invalido : new String[] { null, "", " ", "invalido", "<a@example.invalid>",
                "a@example.invalid;b@example.invalid", "a@example.invalid/b@example.invalid",
                "a@example.invalid\r\nBcc: b@example.invalid" }) {
            exigir(!ContactoElectronicoPrestador.emailOrdenCompraValido(invalido), "correo C invalido");
        }
        PrestadorLugarAtencion lugar = new PrestadorLugarAtencion();
        List<PrestadorLugarAtencion> lugares = Collections.singletonList(lugar);
        ContactoElectronicoPrestador nuevo = new ContactoElectronicoPrestador();
        nuevo.setTipo(ContactoElectronico.Tipo.EMAIL);
        nuevo.setEstado(ContactoElectronico.ESTADOS.NUEVO);
        nuevo.setContacto("orden@example.invalid");
        lugar.setContactosElectronicos(Collections.singletonList(nuevo));
        exigir(!EditarPrestadoresEntryAction.tieneOrdenCompraNueva(lugares), "E no habilita el alta");
        nuevo.setTipo(ContactoElectronico.Tipo.COMPRAS);
        exigir(EditarPrestadoresEntryAction.tieneOrdenCompraNueva(lugares), "alta con C en el lugar");
        lugar.setEstado(PrestadorLugarAtencion.ESTADOS.BAJA);
        exigir(!EditarPrestadoresEntryAction.tieneOrdenCompraNueva(lugares), "lugar dado de baja no habilita el alta");
        ResultSet rs = (ResultSet) Proxy.newProxyInstance(ResultSet.class.getClassLoader(),
                new Class[] { ResultSet.class }, new InvocationHandler() {
                    public Object invoke(Object proxy, Method metodo, Object[] valores) {
                        if (metodo.getName().equals("getInt")) return Integer.valueOf(42);
                        if (metodo.getName().equals("getString")) {
                            if ("tipo_contacto_e".equals(valores[0])) return "C";
                            if ("propio".equals(valores[0])) return "P";
                            if ("contacto".equals(valores[0])) return "compras@example.invalid";
                        }
                        return null;
                    }
                });
        ContactoElectronicoPrestador contacto = ContactoElectronicoPrestador.getMapping(rs);
        exigir(contacto.getTipo() == ContactoElectronico.Tipo.COMPRAS, "mapping C no se convierte en E");
        exigir("C".equals(contacto.getTipo().getId()), "persistencia usa el id de catalogo C");
        exigir(ContactoElectronico.Tipo.valueOf("COMPRAS") == contacto.getTipo(), "selector ABM acepta COMPRAS");
        System.out.println("OK ABM Compras: email individual, rechazo de listas/inyecion y mapping C.");
    }
}
