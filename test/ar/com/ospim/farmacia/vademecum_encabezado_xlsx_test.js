// Ejecutar con Nashorn de JDK 8, el classpath del portal y un directorio temporal.
var Helper = Java.type('ar.com.ospim.farmaciaOspim.helper.VademecumAdmifarmHelper');
var Libro = Java.type('org.apache.poi.xssf.usermodel.XSSFWorkbook');
var File = Java.type('java.io.File');
var Out = Java.type('java.io.FileOutputStream');
var directorio = new File(String(arguments[0]));

function leer(tipo, primerValor, registro) {
    var libro = new Libro();
    var archivo = File.createTempFile('cabecera-vademecum-', '.xlsx', directorio);
    try {
        var hoja = libro.createSheet();
        if (primerValor !== null) {
            var primera = hoja.createRow(0);
            var celda = primera.createCell(0);
            if (typeof primerValor === 'number') {
                celda['setCellValue(double)'](primerValor);
            } else {
                celda['setCellValue(java.lang.String)'](primerValor);
            }
            primera.createCell(1).setCellValue('Nombre');
        }
        var segunda = hoja.createRow(1);
        if (registro !== null) segunda.createCell(0).setCellValue(registro);
        segunda.createCell(1).setCellValue('Medicamento');
        var salida = new Out(archivo);
        try { libro.write(salida); } finally { salida.close(); }
    } finally { libro.close(); }
    return Helper.leerArchivo(archivo, archivo.getName(), tipo);
}

['ampliado', 'pmo'].forEach(function(tipo) {
    [8765, '08765', 12345678901234568].forEach(function(codigo) {
        try { leer(tipo, codigo, '54321'); }
        catch (e) {
            if (String(e).indexOf('Falta el encabezado') >= 0) return;
            throw e;
        }
        throw new Error(tipo + ' acepto una primera fila de datos y omitio el registro ' + codigo);
    });
    ['Cod. Registro', null].forEach(function(titulo) {
        var leidos = leer(tipo, titulo, '54321');
        if (leidos.size() != 1 || String(leidos.get(0).getRegistro().toPlainString()) != '54321') {
            throw new Error(tipo + ' perdio los datos con una fila de encabezado reservada');
        }
    });
    var sinCodigo = leer(tipo, 'Registro', null);
    if (sinCodigo.size() != 1 || sinCodigo.get(0).getRegistro() !== null ||
            String(sinCodigo.get(0).getValores()[0]) != 'Medicamento') {
        throw new Error(tipo + ' altero un medicamento sin codigo bajo un encabezado valido');
    }
    print('OK ' + tipo + ': seis casos XLSX');
});
