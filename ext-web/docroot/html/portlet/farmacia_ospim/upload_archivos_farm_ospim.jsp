<%@ include file="/html/portlet/farmacia_ospim/init.jsp"%>
<%@ page import="ar.com.ospim.liquidaciones.beans.Prestador" %>


<liferay-ui:error key="errormedespecialperiodonocoincide" message="error-medicacion-especial-periodonocoincide"/>
<liferay-ui:error key="errormedespecialarchivonombre" message="error-medicacion-especial-archivonombre"/>
<liferay-ui:error key="errormedespecialperiodoyaprocesado" message="error-medicacion-especial-periodoyaprocesado"/>
<liferay-ui:error key="errormedespecialdatosdentrodearchivo" message="error-medicacion-especial-datosdentrodearchivo"/>

<liferay-ui:error key="errordesgloseperiodonocoincide" message="error-desglose-periodonocoincide"/>
<liferay-ui:error key="errordesglosearchivonombre" message="error-desglose-archivonombre"/>
<liferay-ui:error key="errordesgloseperiodoyaprocesado" message="error-desglose-periodoyaprocesado"/>
<liferay-ui:error key="errordesglosedatosdentrodearchivo" message="error-desglose-datosdentrodearchivo"/>

<liferay-ui:error key="erroradmifarmperiodonocoincide" message="error-admifarm-periodonocoincide"/>
<liferay-ui:error key="erroradmifarmarchivonombre" message="error-admifarm-archivonombre"/>
<liferay-ui:error key="erroradmifarmperiodoyaprocesado" message="error-admifarm-periodoyaprocesado"/>
<liferay-ui:error key="erroradmifarmdatosdentrodearchivo" message="error-admifarm-datosdentrodearchivo"/>

<liferay-ui:error key="erroradmifarmgeneralperiodonocoincide" message="error-admifarm-general-periodonocoincide"/>
<liferay-ui:error key="erroradmifarmgeneralarchivonombre" message="error-admifarm-general-archivonombre"/>
<liferay-ui:error key="erroradmifarmgeneralperiodoyaprocesado" message="error-admifarm-general-periodoyaprocesado"/>
<liferay-ui:error key="erroradmifarmgeneraldatosdentrodearchivo" message="error-admifarm-general-datosdentrodearchivo"/>

<liferay-ui:error key="error-farmacias-admifarm-archivo" message="Debe seleccionar un archivo."/>
<liferay-ui:error key="error-farmacias-admifarm-formato" message="El archivo informado no tiene el formato requerido."/>
<liferay-ui:error key="error-farmacias-admifarm-nombre" message="El archivo debe llamarse 526_Ospim_General.xlsx."/>
<liferay-ui:error key="error-farmacias-admifarm-procesamiento" message="Ocurrió un error al importar las Farmacias Admifarm."/>
<liferay-ui:error key="error-farmacias-admifarm-consulta" message="No se pudo consultar el historial de importaciones."/>

<liferay-ui:error key="error-farmacias-monotributo-archivo" message="Debe seleccionar un archivo."/>
<liferay-ui:error key="error-farmacias-monotributo-formato" message="El archivo informado no tiene el formato requerido."/>
<liferay-ui:error key="error-farmacias-monotributo-nombre" message="El archivo debe llamarse 501_monotributo.xlsx."/>
<liferay-ui:error key="error-farmacias-monotributo-procesamiento" message="Ocurrió un error al importar las Farmacias Monotributo."/>
        
<c:choose>
	<c:when
		test='<%= SessionMessages.contains(renderRequest, "request_processed") %>'>
		<liferay-ui:success key="request_processed" message="Ok-medicacion-especial-grabacion" />		
	</c:when>
</c:choose>
<c:choose>
	<c:when
		test='<%= SessionMessages.contains(renderRequest, "request_processed_desglose") %>'>
		<liferay-ui:success key="request_processed_desglose" message="Ok-desglose-grabacion" />		
	</c:when>
</c:choose>
<c:choose>
	<c:when
		test='<%= SessionMessages.contains(renderRequest, "request_processed_admifarm") %>'>
		<liferay-ui:success key="request_processed_admifarm" message="Ok-admifarm-grabacion" />		
	</c:when>
</c:choose>
<c:choose>
	<c:when 
		test='<%= SessionMessages.contains(renderRequest, "request_processed_admifarm_general") %>'>
		<liferay-ui:success key="request_processed_admifarm_general" message="Ok-admifarm-general-grabacion"/>
	</c:when>
</c:choose>
<c:choose>
	<c:when test='<%= SessionMessages.contains(renderRequest, "farmacias-admifarm-importadas") %>'>
        <liferay-ui:success key="farmacias-admifarm-importadas" message="Las Farmacias Admifarm fueron importadas correctamente."/>
    </c:when>
</c:choose>
<c:choose>
    <c:when test='<%= SessionMessages.contains(renderRequest, "farmacias-monotributo-importadas") %>'>
        <liferay-ui:success key="farmacias-monotributo-importadas" message="Las Farmacias Monotributo fueron importadas correctamente."/>
    </c:when>
</c:choose>
<%

Calendar fechaDesde = CalendarFactoryUtil.getCalendar();
fechaDesde.add(Calendar.MONTH, -1);
Calendar current = CalendarFactoryUtil.getCalendar();
String portlet_name=null;
portlet_name="farmaciaospim";	
List<String> errores = (List<String>)request.getAttribute("errores");
//String opcionSeleccionada = "0";
String opcionSeleccionada = ParamUtil.getString(renderRequest, "tipoImportacion", "2");
if (SessionMessages.contains(renderRequest, "sel_proceso_archivo")) {
    opcionSeleccionada = "1"; // desglose compañía farmacia
} else if (SessionMessages.contains(renderRequest, "sel_proceso_admifarm")) {
    opcionSeleccionada = "2"; // admifarm monotributo
} else if (SessionMessages.contains(renderRequest, "sel_proceso_general")) {
	opcionSeleccionada = "3"; // admifarm general
} else if (SessionMessages.contains(renderRequest, "sel_proceso_farmacias")) {
    opcionSeleccionada = "4";
} else if (SessionMessages.contains(renderRequest, "sel_proceso_farmacias_mono")) {
    opcionSeleccionada = "5";
}

List<Prestador> list = TraeListasServiceUtil.getPrestodresInexistentesMedicacionEspecial();
%> 

<table align="center" style="width: 100%; margin-bottom: 15px;">
    <tr>
        <td style="vertical-align: top; width: 70%;">

            <div style="margin-bottom: 4px;">
                <input type="radio"
                       name="<portlet:namespace />importacion_tipo"
                       id="desgloseradio"
                       onclick="abrirDiv(1);"
                       value="true" />
                <label for="desgloseradio">Consumo Compañía Farmacia</label>
            </div>

            <div style="margin-bottom: 4px;">
                <input type="radio"
                       name="<portlet:namespace />importacion_tipo"
                       id="admifarmradio"
                       onclick="abrirDiv(2);"
                       value="false" />
                <label for="admifarmradio">Consumo Admifarm Monotributo</label>
            </div>

            <div style="margin-bottom: 4px;">
                <input type="radio"
                       name="<portlet:namespace />importacion_tipo"
                       id="generalradio"
                       onclick="abrirDiv(3);"
                       value="false" />
                <label for="generalradio">Consumo Admifarm Ospim General</label>
            </div>

            <div style="margin-bottom: 4px;">
                <input type="radio"
                       name="<portlet:namespace />importacion_tipo"
                       id="farmaciashabilitadasradio"
                       onclick="abrirDiv(4);"
                       value="false" />
                <label for="farmaciashabilitadasradio">526 - Farmacias Operativas Ospim</label>
            </div>

            <div style="margin-bottom: 4px;">
                <input type="radio"
                       name="<portlet:namespace />importacion_tipo"
                       id="farmaciasmonoradio"
                       onclick="abrirDiv(5);"
                       value="false" />
                <label for="farmaciasmonoradio">501 - Farmacias Operativas Monotributo</label>
            </div>

        </td>

		<!--  
        <td style="vertical-align: top; text-align: right; width: 30%;">
            <% if(!list.isEmpty()){ %>
                <a href="#"
                   onclick="javascript:<portlet:namespace />prestadoresInexistentes()">
                   Prestadores Inexistentes
                </a>&nbsp;

                <a href="javascript:void(0)"
                   onclick="help(event, 'helpPrestadoresInexistentes')">
                    <img style="height: 16px; width: 16px"
                         src="/html/themes/classic/images/arrows/02_x.png"
                         title="Ayuda"
                         alt="Ayuda"/>
                </a>
            <% } %>
        </td>
        -->
        
    </tr>
</table>



<div id="<portlet:namespace />divmedespecial">				
<form action="" method="post" name="<portlet:namespace />fm" enctype="multipart/form-data">
	<fieldset class="block-labels">
	<legend>
		<liferay-ui:message key="subir-archivo-medesp" />
	</legend>
		<table style="width: 900px;"  > <!-- class="lfr-table"-->  
		<tr>
			<td>
				<table>
					<tr>						
						<td colspan="2"><label>Período archivo:</label>&nbsp;
							<liferay-ui:input-date
							dayParam="fechaArchivoDia"
 							dayNullable="<%= true %>" 
							dayValue="01"
							monthParam="fechaArchivoMes"
							monthValue="<%= fechaDesde.get(Calendar.MONTH)+1 %>"
							yearParam="fechaArchivoAnio"
							yearValue="<%= fechaDesde.get(Calendar.YEAR) %>"
							yearRangeStart="<%= current.get(Calendar.YEAR) - 10 %>"
							yearRangeEnd="<%= fechaDesde.get(Calendar.YEAR)+1 %>"
							firstDayOfWeek="<%= fechaDesde.getFirstDayOfWeek() - 1 %>"
							monthAndYearNullable="<%= false %>"
							disabled="<%= false %>" />
						</td>
					</tr>
					<tr>						
						<td colspan="2">&nbsp;&nbsp;</td>
					</tr>	
					<tr>	
						<td>
							<input type="file" name="archivo"/>			
						</td>
						<td>
							<a href="javascript:void(0)" onclick="help(event, 'helpMedEsp22')"><img style="height: 16px; width: 16px" src="/html/images/help.png" title="Ayuda" alt="Ayuda"/></a>			
						</td>
						<td>							
							<input type="submit" value="<liferay-ui:message key="upload-file" />" onClick="<portlet:namespace />uploadArchivo()"/>
							
						</td>
					</tr>	
				</table>
			</td>			
			<td>&nbsp;</td>
			<td>&nbsp;</td>
			<td>
				<table>
					<tr>						
						<td><label><liferay-ui:message key="listado-archivos-importados-medespecial" />:</label></td>
					</tr>
					<tr>
				 		<td colspan="3">&nbsp;</td>
				 	</tr>	
				 	<tr>
				 		<td colspan="3">
							<div id="<portlet:namespace />archivos_novedades">								
								<jsp:include page='/html/portlet/farmacia_ospim/archivos_subidos_medespecial.jsp' />
							</div>
						</td>
					</tr>		
				</table>
			</td>			
		</tr>		
		</table>
	</fieldset>
</form>
</div>


<div id="<portlet:namespace />divarchivodesglose">				
<form action="" method="post" name="<portlet:namespace />frmmeddesglose" enctype="multipart/form-data">
	<fieldset class="block-labels">
	<legend>
		<liferay-ui:message key="subir-archivo-desglose" />
	</legend>
		<table style="width: 900px;"  >   
		<tr>
			<td>
				<table>
					<tr>						
						<td colspan="2"><label>Período archivo:</label>&nbsp;
							<liferay-ui:input-date
							dayParam="fechaDesgloseArchivoDia"
 							dayNullable="<%= true %>" 
							dayValue="01"
							monthParam="fechaDesgloseArchivoMes"
							monthValue="<%= fechaDesde.get(Calendar.MONTH)+1 %>"
							yearParam="fechaDesgloseArchivoAnio"
							yearValue="<%= fechaDesde.get(Calendar.YEAR) %>"
							yearRangeStart="<%= current.get(Calendar.YEAR) - 10 %>"
							yearRangeEnd="<%= fechaDesde.get(Calendar.YEAR)+1 %>"
							firstDayOfWeek="<%= fechaDesde.getFirstDayOfWeek() - 1 %>"
							monthAndYearNullable="<%= false %>"
							disabled="<%= false %>" />
						</td>
					</tr>
					<tr>						
						<td colspan="2">&nbsp;&nbsp;</td>
					</tr>	
					<tr>	
						<td>
							<input type="file" name="archivo"/>			
						</td>
						<td>
							<a href="javascript:void(0)" onclick="help(event, 'helpArchivoPrevencion')"><img style="height: 16px; width: 16px" src="/html/images/help.png" title="Ayuda" alt="Ayuda"/></a>			
						</td>
						<td>							
							<input type="submit" value="<liferay-ui:message key="upload-file" />" onClick="<portlet:namespace />uploadArchivoDesglose()"/>
						</td>
					</tr>	
				</table>
			</td>			
			<td>&nbsp;</td>
			<td>&nbsp;</td>
			<td>
				<table>
					<tr>						
						<td><label><liferay-ui:message key="listado-archivos-importados-desglose" />:</label></td>	
					</tr>
					<tr>
				 		<td colspan="3">&nbsp;</td>
				 	</tr>	
				 	<tr>
				 		<td colspan="3">
							<div id="<portlet:namespace />archivos_novedades">								
								<jsp:include page='/html/portlet/farmacia_ospim/archivos_prevencion_liquidacion.jsp' />
							</div>
						</td>
					</tr>		
				</table>
			</td>			
		</tr>		
		</table>
	</fieldset>
</form>
</div>

<div id="<portlet:namespace />divadmifarm">
<form action="" method="post" name="<portlet:namespace />frmadmifarm" enctype="multipart/form-data">
	<fieldset class="block-labels">
		<legend>Subir Archivo Admifarm Monotributo</legend>

		<table style="width: 900px;">
			<tr>
				<td>
					<table>
						<tr>
							<td colspan="3"><label>Período archivo:</label>&nbsp;
								<liferay-ui:input-date
									dayParam="fechaAdmifarmDia"
									dayNullable="<%= true %>"
									dayValue="01"
									monthParam="fechaAdmifarmMes"
									monthValue="<%= fechaDesde.get(Calendar.MONTH)+1 %>"
									yearParam="fechaAdmifarmAnio"
									yearValue="<%= fechaDesde.get(Calendar.YEAR) %>"
									yearRangeStart="<%= current.get(Calendar.YEAR) - 10 %>"
									yearRangeEnd="<%= fechaDesde.get(Calendar.YEAR)+1 %>"
									firstDayOfWeek="<%= fechaDesde.getFirstDayOfWeek() - 1 %>"
									monthAndYearNullable="<%= false %>"
									disabled="<%= false %>" />
							</td>
						</tr>

						<tr><td colspan="2">&nbsp;</td></tr>

						<tr>
							<td><input type="file" name="archivo" /></td>
							<td>
								<a href="javascript:void(0)" onclick="help(event,'helpAdmifarm')">
									<img style="height:16px;width:16px" src="/html/images/help.png" title="Ayuda" alt="Ayuda"/>
								</a>
							</td>
							<td>
								<input type="submit" value="<liferay-ui:message key='upload-file' />"
								       onClick="<portlet:namespace />uploadArchivoAdmifarm()"/>
							</td>
						</tr>
					</table>
				</td>

				<td>&nbsp;</td><td>&nbsp;</td>

				<td>
					<table>
						<tr><td><label>Listado Archivos Admifarm:</label></td></tr>
						<tr><td>&nbsp;</td></tr>
						<tr>
							<td>
								<div id="<portlet:namespace />archivos_admifarm">
									<jsp:include page='/html/portlet/farmacia_ospim/archivos_admifarm.jsp' />
								</div>
							</td>
						</tr>
					</table>
				</td>

			</tr>
		</table>
	</fieldset>
</form>
</div>

<div id="<portlet:namespace />divadmifarmgeneral">
	<form action=""
		  method="post"
		  name="<portlet:namespace />frmadmifarmgeneral"
		  enctype="multipart/form-data">

		<fieldset class="block-labels">
			<legend>Subir Archivo Admifarm Ospim General</legend>

			<table style="width: 900px;">
				<tr>
					<td>
						<table>
							<tr>
								<td colspan="3">
									<label>Período archivo:</label>&nbsp;

									<liferay-ui:input-date
										dayParam="fechaAdmifarmGeneralDia"
										dayNullable="<%= true %>"
										dayValue="01"
										monthParam="fechaAdmifarmGeneralMes"
										monthValue="<%= fechaDesde.get(Calendar.MONTH) + 1 %>"
										yearParam="fechaAdmifarmGeneralAnio"
										yearValue="<%= fechaDesde.get(Calendar.YEAR) %>"
										yearRangeStart="<%= current.get(Calendar.YEAR) - 10 %>"
										yearRangeEnd="<%= fechaDesde.get(Calendar.YEAR) + 1 %>"
										firstDayOfWeek="<%= fechaDesde.getFirstDayOfWeek() - 1 %>"
										monthAndYearNullable="<%= false %>"
										disabled="<%= false %>"
									/>
								</td>
							</tr>

							<tr>
								<td colspan="3">&nbsp;</td>
							</tr>

							<tr>
								<td>
									<input type="file" name="archivo"/>
								</td>

								<td>
									<a href="javascript:void(0)"
									   onclick="help(event, 'helpAdmifarmGeneral')">

										<img
											style="height:16px;width:16px"
											src="/html/images/help.png"
											title="Ayuda"
											alt="Ayuda"
										/>
									</a>
								</td>

								<td>
									<input
										type="submit"
										value="<liferay-ui:message key='upload-file' />"
										onclick="<portlet:namespace />uploadArchivoAdmifarmGeneral()"
									/>
								</td>
							</tr>
						</table>
					</td>

					<td>&nbsp;</td>
					<td>&nbsp;</td>

					<td>
						<table>
							<tr>
								<td>
									<label>Listado Archivos Admifarm Ospim General:</label>
								</td>
							</tr>

							<tr>
								<td>&nbsp;</td>
							</tr>

							<tr>
								<td>
									<div id="<portlet:namespace />archivos_admifarm_ospim_general">
										<jsp:include
											page="/html/portlet/farmacia_ospim/archivos_admifarm_ospim_general.jsp"
										/>
									</div>
								</td>
							</tr>
						</table>
					</td>
				</tr>
			</table>
		</fieldset>
	</form>
</div>

<div id="<portlet:namespace />divfarmaciashabilitadas" style="min-width: 900px;">
    <jsp:include page="/html/portlet/farmacia_ospim/farmacias_admifarm.jsp"/>
</div>

<div id="<portlet:namespace />divfarmaciasmono" style="min-width: 900px; display: none;">
    <jsp:include page="/html/portlet/farmacia_ospim/farmacias_monotributo.jsp"/>
</div>

<div
    id="helpFarmaciasAdmifarm"
    class="containerPlus draggable {buttons:'c', skin:'default', width:'700',title:'Ayuda',closed:'true'}"
    style="top: 20px; left: 150px">

    El archivo excel de Farmacias Operativas debe contener las siguientes columnas:

    <br/><br/>

    1. Código<br/>
    2. Denominación Comercial<br/>
    3. Dirección<br/>
    4. C.P.<br/>
    5. Localidad<br/>
    6. Provincia<br/>
    7. Región<br/>
    8. CUIT<br/>
    9. Teléfonos

    <hr/>

    El archivo debe llamarse:
    <b>526_Ospim_General.xlsx</b>

    <hr/>

    El sistema valida que:

    <ul>
        <li>El nombre del archivo sea el requerido.</li>
        <li>El archivo tenga formato .xlsx.</li>
        <li>El archivo incluya la primera fila con los nombres de las columnas (encabezado).</li>
    </ul>

</div>

<div
    id="helpFarmaciasAdmifarmMono"
    class="containerPlus draggable {buttons:'c', skin:'default', width:'700',title:'Ayuda',closed:'true'}"
    style="top: 20px; left: 150px">

    El archivo excel de Farmacias Monotributo debe contener las siguientes columnas:

    <br/><br/>

    1. Código<br/>
    2. Denominación Comercial<br/>
    3. Dirección<br/>
    4. C.P.<br/>
    5. Localidad<br/>
    6. Provincia<br/>
    7. Región<br/>
    8. CUIT<br/>
    9. Teléfonos

    <hr/>

    El archivo debe llamarse:
    <b>501_monotributo.xlsx</b>

    <hr/>

    El sistema valida que:

    <ul>
        <li>El nombre del archivo sea el requerido.</li>
        <li>El archivo tenga formato .xlsx.</li>
        <li>El archivo incluya la primera fila con los nombres de las columnas (encabezado).</li>
    </ul>

</div>

<div id="helpArchivoPrevencion" class="containerPlus draggable {buttons:'c', skin:'default', width:'700',title:'Ayuda',closed:'true'}" style="top: 20px; left: 150px">
El diseño del archivo prevencion farmacia es:<br> 
periodo,cod_col,colegio,cod_farmacia,farmacia,cuit,direccion,localidad,region,codReg,codReceta,orden,env,pvp,entidad,porcentaje,troquel<br>
,registro,nombre comercial,pot,forma farm,cont,principio,accion,fecha,dispensa,matricula,profesional,grupo<br>,nombre_benef,tp 
  
<hr>
Los datos deben ir separados por | (pipe) <br>
El archivo informado debe llamarse <b>CONSUMOAMBULATORIO_mmaaaa.CSV</b>&nbsp;donde:<br>
mm    : indica el mes del archivo a procesar de 01 a 12. <br>
aaaa  : indica el año del archivo a procesar por ejemplo 2017,2018,... 
<hr>
El sistema valida que:<br>
 <ul>
  <li>El nombre del archivo cumpla con el formato requerido.</li>
  <li>No se procese un archivo de per&iacute;odo ya procesado</li>
  <li>El archivo debe incluir la primera fila con los nombres de las columnas (encabezado)</li>  
</ul> 
</div>


<div id="helpMedEsp22" class="containerPlus draggable {buttons:'c', skin:'default', width:'700',title:'Ayuda',closed:'true'}" style="top: 100px; left: 250px">
El formato de archivo medicaci&oacuten especial es:<br> 
Periodo,Fec Doc Cont , Nro Req , Nombre Tipo Proveedor , Proveedor , Cuil Afiliado , Nombre Afiliado , 
<br> Desc Articulo , Cantidad , Moneda , Precio Unitario Sin Iva , Iva Unitario , Precio Unitario Con Iva ,  <br>
Total Con Iva, Iva Total  , Total Sin Iva , Cuenta , Plan , Afiliado, Documento , Troquel

 
<hr>
Los datos deben ir separados por ; (punto y coma)<br>
El archivo informado debe llamarse <b>MEDESPmmaaaa.CSV</b>&nbsp;donde:<br>
mm    : indica el mes del archivo a procesar de 01 a 12. <br>
aaaa  : indica el año del archivo a procesar por ejemplo 2017,2018,... 
<hr>
El sistema valida que:<br>
 <ul>
  <li>La primer columna Periodo cumpla el formato mm/aaaa, por ejemplo 08/2017.</li>
  <li>No se procese un archivo de per&iacute;odo ya procesado</li>  
</ul> 
</div>

<div id="helpAdmifarm" class="containerPlus draggable {buttons:'c', skin:'default', width:'700',title:'Ayuda',closed:'true'}" style="top: 20px; left: 150px">
El diseño del archivo Admifarm Monotributo es:<br> 
Período, CodPlan, DescPlan, CodAfiliado, NombreAfiliado, Prescripcion, Venta,
TipoMatrícula, Matrícula, NombrePrestador, RegMed, Troquel, Nombre, Presentación,
AF, PA, NroLote, NroOrden, NroReceta, NroItem, Cantidad, PU100, Total, PorcDesc,
ACargoOS, PorcBonif, ImpBonif, ImpNeto, CodFarmacia, DenomComercial, Localidad,
Provincia, Región, Laboratorio, Autorización
  
<hr>
Los datos deben ir separados por | (pipe) <br>
El archivo informado debe llamarse <b>CONSUMOMONOTRIBUTO_mmaaaa.CSV</b>&nbsp;donde:<br>
mm    : indica el mes del archivo a procesar de 01 a 12. <br>
aaaa  : indica el año del archivo a procesar por ejemplo 2017,2018,... 
<hr>
El sistema valida que:<br>
 <ul>
  <li>El nombre del archivo cumpla con el formato requerido.</li>
  <li>No se procese un archivo de per&iacute;odo ya procesado</li>
  <li>El archivo debe incluir la primera fila con los nombres de las columnas (encabezado)</li>  
</ul> 
</div>

<div id="helpAdmifarmGeneral" class="containerPlus draggable {buttons:'c', skin:'default', width:'700',title:'Ayuda',closed:'true'}" style="top: 20px; left: 150px">
El diseño del archivo Admifarm Ospim General es:<br> 
Período, CodPlan, DescPlan, CodAfiliado, NombreAfiliado, Prescripcion, Venta,
TipoMatrícula, Matrícula, NombrePrestador, RegMed, Troquel, Nombre, Presentación,
AF, PA, NroLote, NroOrden, NroReceta, NroItem, Cantidad, PU100, Total, PorcDesc,
ACargoOS, PorcBonif, ImpBonif, ImpNeto, CodFarmacia, DenomComercial, Localidad,
Provincia, Región, Laboratorio, Autorización
  
<hr>
Los datos deben ir separados por | (pipe) <br>
El archivo informado debe llamarse <b>CONSUMOOSPIMGENERAL_mmaaaa.CSV</b>&nbsp;donde:<br>
mm    : indica el mes del archivo a procesar de 01 a 12. <br>
aaaa  : indica el año del archivo a procesar por ejemplo 2017,2018,... 
<hr>
El sistema valida que:<br>
 <ul>
  <li>El nombre del archivo cumpla con el formato requerido.</li>
  <li>No se procese un archivo de per&iacute;odo ya procesado</li>
  <li>El archivo debe incluir la primera fila con los nombres de las columnas (encabezado)</li>  
</ul> 
</div>

<!-- Div para mostrar procesando -->
<div align="center" id="<portlet:namespace />procesando">
		<table style="align:center;">
		<tr>
		<td><liferay-ui:message key='procesando'/></td>
		<td align="center">
			<img alt="<liferay-ui:message key='procesando'/>" src="<%= themeDisplay.getPathThemeImages() %>/progress_bar/loading_animation.gif" />
		</td>
		</tr>
		</table>		
</div>			

<div id="helpPrestadoresInexistentes" class="containerPlus draggable {buttons:'c', skin:'default', width:'700',title:'Ayuda',closed:'true'}" style="top: 20px; left: 150px">
Listado de Prestadores no encontrados con el proceso de Medicación Especial
</div>

<script type="text/javascript">	
	
jQuery("#<portlet:namespace />fechaArchivoDia").hide();
jQuery("#<portlet:namespace />fechaDesgloseArchivoDia").hide();
jQuery("#<portlet:namespace />divarchivodesglose").hide();
jQuery("#<portlet:namespace />divadmifarm").hide();
jQuery("#<portlet:namespace />procesando").hide();
jQuery("#<portlet:namespace />fechaAdmifarmGeneralDia").hide();
jQuery("#<portlet:namespace />divadmifarmgeneral").hide();
jQuery("#<portlet:namespace />divfarmaciashabilitadas").hide();
jQuery("#<portlet:namespace />divfarmaciasmono").hide();

var radio = document.getElementsByClassName('<portlet:namespace />importacion_tipo');

<% if ("1".equals(opcionSeleccionada)) { %>
    jQuery("#desgloseradio").attr('checked', 'checked');
    abrirDiv("1");

<% } else if ("2".equals(opcionSeleccionada)) { %>
    jQuery("#admifarmradio").attr('checked', 'checked');
    abrirDiv("2");

<% } else if ("3".equals(opcionSeleccionada)) { %>
    jQuery("#generalradio").attr('checked', 'checked');
    abrirDiv("3");

<% } else if ("4".equals(opcionSeleccionada)) { %>
    jQuery("#farmaciashabilitadasradio").attr('checked', 'checked');
    abrirDiv("4");

<% } else if ("5".equals(opcionSeleccionada)) { %>
    jQuery("#farmaciasmonoradio").attr('checked', 'checked');
    abrirDiv("5");
<% } %>

	function <portlet:namespace />buscaArchivos(){
		var fechaUltimoArchivoDia=jQuery('#<portlet:namespace />fechaUltimoArchivoDia').val();			
		var fechaUltimoArchivoMes=jQuery('#<portlet:namespace />fechaUltimoArchivoMes').val();		
		var fechaUltimoArchivoAnio=jQuery('#<portlet:namespace />fechaUltimoArchivoAnio').val();	

		<%-- var url = '<portlet:renderURL windowState="<%= LiferayWindowState.EXCLUSIVE.toString() %>"/>&struts_action=/afiliados/buscaArchivosNovedades&
		fechaUltimoArchivoDia='+fechaUltimoArchivoDia+'&fechaUltimoArchivoMes='+fechaUltimoArchivoMes+'&fechaUltimoArchivoAnio='+fechaUltimoArchivoAnio;		
 		 --%>
  		
		var xportletUrl = '/afiliados/buscaArchivosNovedades';
		
		var url= '<liferay-portlet:renderURL windowState="<%= LiferayWindowState.EXCLUSIVE.toString()%>">'+
		'<liferay-portlet:param name="struts_action" value="__xportletUrl" />'+
		'<liferay-portlet:param name="fechaUltimoArchivoDia" value="__fechaUltimoArchivoDia"/>'+
		'<liferay-portlet:param name="fechaUltimoArchivoMes" value="__fechaUltimoArchivoMes"/>'+
		'<liferay-portlet:param name="fechaUltimoArchivoAnio" value="__fechaUltimoArchivoAnio"/>'+
		'</liferay-portlet:renderURL>';
	
	    url = url.replace("__xportletUrl",xportletUrl); 
  	    url = url.replace("__fechaUltimoArchivoDia", fechaUltimoArchivoDia);
  	    url = url.replace("__fechaUltimoArchivoMes", fechaUltimoArchivoMes);
  	    url = url.replace("__fechaUltimoArchivoAnio",fechaUltimoArchivoAnio );
  		
  		jQuery("#<portlet:namespace />archivos_novedades").load(url);
 		
	}

	
	function <portlet:namespace />buscaArchivosDesglose(){
		var fechaUltimoArchivoDia=jQuery('#<portlet:namespace />fechaUltimoArchivoDia').val();			
		var fechaUltimoArchivoMes=jQuery('#<portlet:namespace />fechaUltimoArchivoMes').val();		
		var fechaUltimoArchivoAnio=jQuery('#<portlet:namespace />fechaUltimoArchivoAnio').val();	
  		<%-- var url = '<portlet:renderURL windowState="<%= LiferayWindowState.EXCLUSIVE.toString() %>"/>&struts_action=/afiliados/buscaArchivosNovedades&
  		fechaUltimoArchivoDia='+fechaUltimoArchivoDia+'&fechaUltimoArchivoMes='+fechaUltimoArchivoMes+'&fechaUltimoArchivoAnio='+fechaUltimoArchivoAnio;
  		 --%>
        var xportletUrl = '/afiliados/buscaArchivosNovedades';		
		var url= '<liferay-portlet:renderURL windowState="<%= LiferayWindowState.EXCLUSIVE.toString()%>">'+
		'<liferay-portlet:param name="struts_action" value="__xportletUrl" />'+
		'<liferay-portlet:param name="fechaUltimoArchivoDia" value="__fechaUltimoArchivoDia"/>'+
		'<liferay-portlet:param name="fechaUltimoArchivoMes" value="__fechaUltimoArchivoMes"/>'+
		'<liferay-portlet:param name="fechaUltimoArchivoAnio" value="__fechaUltimoArchivoAnio"/>'+
		'</liferay-portlet:renderURL>';
	
	    url = url.replace("__xportletUrl",xportletUrl); 
  	    url = url.replace("__fechaUltimoArchivoDia", fechaUltimoArchivoDia);
  	    url = url.replace("__fechaUltimoArchivoMes", fechaUltimoArchivoMes);
  	    url = url.replace("__fechaUltimoArchivoAnio",fechaUltimoArchivoAnio );
  	    
 		jQuery("#<portlet:namespace />archivos_novedades").load(url);   
	}
		
		function <portlet:namespace />uploadArchivo() {
			var url = '<portlet:actionURL windowState="<%= LiferayWindowState.MAXIMIZED.toString() %>"/>&struts_action=/<%=portlet_name%>/upload_alto_costo';
			document.<portlet:namespace />fm.method = 'post';
			submitForm(document.<portlet:namespace />fm, url);
		}
		
		function <portlet:namespace />uploadArchivoDesglose() {
			jQuery("#<portlet:namespace />procesando").show("slow");			
			var url = '<portlet:actionURL windowState="<%= LiferayWindowState.MAXIMIZED.toString() %>"/>&struts_action=/<%=portlet_name%>/upload_desglose_farmacia';
			document.<portlet:namespace />frmmeddesglose.method = 'post';			
			submitForm(document.<portlet:namespace />frmmeddesglose, url);
			jQuery("#<portlet:namespace />procesando").hide();
		}
		
		function <portlet:namespace />uploadArchivoAdmifarm() {
			jQuery("#<portlet:namespace />procesando").show("slow");
		    var url = '<portlet:actionURL windowState="<%= LiferayWindowState.MAXIMIZED.toString() %>"/>&struts_action=/<%=portlet_name%>/upload_admifarm';
		    document.<portlet:namespace />frmadmifarm.method = "post";
		    submitForm(document.<portlet:namespace />frmadmifarm, url);
		    jQuery("#<portlet:namespace />procesando").hide();
		}

		function <portlet:namespace />uploadArchivoAdmifarmGeneral() {
			jQuery("#<portlet:namespace />procesando").show("slow");
		    var url = '<portlet:actionURL windowState="<%= LiferayWindowState.MAXIMIZED.toString() %>"/>&struts_action=/<%=portlet_name%>/upload_admifarm_general';
			document.<portlet:namespace />frmadmifarmgeneral.method = "post";
			submitForm(document.<portlet:namespace />frmadmifarmgeneral,url);
			jQuery("#<portlet:namespace />procesando").hide();
		}

		function abrirDiv(tipo) {

			jQuery("#<portlet:namespace />divmedespecial").hide();
			jQuery("#<portlet:namespace />divarchivodesglose").hide();
			jQuery("#<portlet:namespace />divadmifarm").hide();
			jQuery("#<portlet:namespace />divadmifarmgeneral").hide();
			jQuery("#<portlet:namespace />divfarmaciashabilitadas").hide();
			jQuery("#<portlet:namespace />divfarmaciasmono").hide();
			   
			if (tipo == 0) {
				jQuery("#<portlet:namespace />divmedespecial").show();
			}
			else if (tipo == 1) {
				jQuery("#<portlet:namespace />divarchivodesglose").show();
			}
			else if (tipo == 2) {
				jQuery("#<portlet:namespace />divadmifarm").show();
			}
			else if (tipo == 3) {
				jQuery("#<portlet:namespace />divadmifarmgeneral").show();
			}
			else if (tipo == 4) {
			    jQuery("#<portlet:namespace />divfarmaciashabilitadas").show();
			}
			else if (tipo == 5) {
		        jQuery("#<portlet:namespace />divfarmaciasmono").show();
		    }
		}	
	
	function <portlet:namespace />prestadoresInexistentes(){
		window.location.href ='/xlsservlet/?reporte=REPORTE_PRESTADORES_INEXISTENTES';
	}
		
</script>