package ar.com.ospim.autorizaciones.beans;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;

import ar.com.ospim.afiliados.beans.Afiliado;
import ar.com.ospim.global.beans.Prestacion;

public class AutorizacionPrestacionalPrestacion  {
	
	
	private int id;
	private Prestacion prestacion;
	private BigDecimal cantidad;
	private BigDecimal importe;
	private Integer copago;
	private Integer viajesAlMes;
	private Double kmAlDia;
	private Double kmAlMes;
	private Double kmImporte;
	private Double hsEsperaDia;
	private Double hsEsperaMes;
	private Double hsImporte;
	
	public AutorizacionPrestacionalPrestacion() {
		prestacion=new Prestacion();
		cantidad= BigDecimal.ZERO;
		copago=0;
		importe=BigDecimal.ZERO;
	}

	public int getId() {
		return id;
	}

	public void setId(int id) {
		this.id = id;
	}

	public Prestacion getPrestacion() {
		return prestacion;
	}

	public void setPrestacion(Prestacion prestacion) {
		this.prestacion = prestacion;
	}

	public BigDecimal getCantidad() {
		return cantidad;
	}

	public void setCantidad(BigDecimal cantidad) {
		this.cantidad = cantidad;
	}

	public BigDecimal getImporte() {
		return importe;
	}

	public void setImporte(BigDecimal importe) {
		this.importe = importe;
	}

		public Integer getCopago() {
		return copago;
	}

	public void setCopago(Integer copago) {
		this.copago = copago;
	}

	public Integer getViajesAlMes() {
		return viajesAlMes;
	}

	public void setViajesAlMes(Integer viajesAlMes) {
		this.viajesAlMes = viajesAlMes;
	}

	public Double getKmAlDia() {
		return kmAlDia;
	}

	public void setKmAlDia(Double kmAlDia) {
		this.kmAlDia = kmAlDia;
	}

	public Double getKmAlMes() {
		return kmAlMes;
	}

	public void setKmAlMes(Double kmAlMdes) {
		this.kmAlMes = kmAlMdes;
	}

	public Double getKmImporte() {
		return kmImporte;
	}

	public void setKmImporte(Double kmImporte) {
		this.kmImporte = kmImporte;
	}

	public Double getHsEsperaDia() {
		return hsEsperaDia;
	}

	public void setHsEsperaDia(Double hsEsperaDia) {
		this.hsEsperaDia = hsEsperaDia;
	}

	public Double getHsEsperaMes() {
		return hsEsperaMes;
	}

	public void setHsEsperaMes(Double hsEsperaMes) {
		this.hsEsperaMes = hsEsperaMes;
	}

	public Double getHsImporte() {
		return hsImporte;
	}

	public void setHsImporte(Double hsImporte) {
		this.hsImporte = hsImporte;
	}
	
	public static AutorizacionPrestacionalPrestacion getMapping(ResultSet rs, String prefix)
			throws SQLException {
		AutorizacionPrestacionalPrestacion ap = new AutorizacionPrestacionalPrestacion();
		ap.setCantidad(rs.getBigDecimal(prefix + "cantidad"));
		ap.setImporte(rs.getBigDecimal(prefix + "importe_total"));
		ap.setViajesAlMes(rs.getInt(prefix+ "cantidad_viajes_mes"));
		ap.setKmAlDia(rs.getDouble(prefix+"cantidad_kilometros_dia"));
		ap.setKmAlMes(rs.getDouble(prefix+"cantidad_kilometros_mes"));
		ap.setKmImporte(rs.getDouble(prefix+ "importe_kilometro_unit"));
		ap.setHsEsperaDia(rs.getDouble(prefix + "hs_espera_dia"));
		ap.setHsEsperaMes(rs.getDouble(prefix + "hs_espera_mes"));
		ap.setHsImporte(rs.getDouble(prefix	+ "importe_hs_espera_unit"));
		Prestacion p =new Prestacion();
		p.setId_prestacion(rs.getInt(prefix+ "id_prestacion"));
		p.setDescripcion(rs.getString(prefix+"descripcion"));
		p.setCodigo(rs.getString(prefix+"codigo"));
		ap.setPrestacion(p);
		
		return ap;
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj)
			return true;
		if (obj == null)
			return false;
		if (getClass() != obj.getClass())
			return false;
		AutorizacionPrestacionalPrestacion other = (AutorizacionPrestacionalPrestacion) obj;
		if (prestacion.getId_prestacion() == 0) {
			if (other.getPrestacion().getId_prestacion() != 0)
				return false;
		} else if (prestacion.getId_prestacion()!=other.getPrestacion().getId_prestacion())
			return false;
		return true;
	}

	
}