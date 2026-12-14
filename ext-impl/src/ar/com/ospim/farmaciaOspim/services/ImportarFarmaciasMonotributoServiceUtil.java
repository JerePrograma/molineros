package ar.com.ospim.farmaciaOspim.services;

import java.io.File;
import java.util.List;

public class ImportarFarmaciasMonotributoServiceUtil {

    private static final ImportarFarmaciasMonotributoServiceImpl service = new ImportarFarmaciasMonotributoServiceImpl();

    private ImportarFarmaciasMonotributoServiceUtil() {
    }

    public static int importarFarmaciasMonotributo(File archivo, String username) throws Exception {
        return service.importarFarmaciasMonotributo(archivo, username);
    }

    public static List<Object[]> getImportacionesFarmaciasMonotributo() throws Exception {
        return service.getImportacionesFarmaciasMonotributo();
    }
}