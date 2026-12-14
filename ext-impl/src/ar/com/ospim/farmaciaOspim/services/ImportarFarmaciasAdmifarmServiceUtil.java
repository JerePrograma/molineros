package ar.com.ospim.farmaciaOspim.services;

import java.io.File;
import java.util.List;

public class ImportarFarmaciasAdmifarmServiceUtil {

    private static final ImportarFarmaciasAdmifarmServiceImpl service =
        new ImportarFarmaciasAdmifarmServiceImpl();

    private ImportarFarmaciasAdmifarmServiceUtil() {
    }

    public static int importarFarmaciasAdmifarm(
            File archivo, String username) throws Exception {

        return service.importarFarmaciasAdmifarm(archivo, username);
    }

    public static List<Object[]> getImportacionesFarmaciasAdmifarm()
            throws Exception {

        return service.getImportacionesFarmaciasAdmifarm();
    }
}