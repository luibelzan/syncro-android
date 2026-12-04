package com.celnet.syncro.export;

import com.celnet.syncro.models.cierres.CierreEnCursoFila;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Genera el XML del informe S27 (cierres en curso) en el formato del concentrador:
 * namespace http://stgdc/ws/S27, un bloque S27 por contrato y periodo (Pt 0..6) con
 * Mx (maxímetro) y Fx (fecha del maxímetro).
 */
public final class S27ReportXml {

    public static final String VERSION = "4.0";

    private static final DateTimeFormatter ENTRADA = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss");
    /** Fechas con estación: "yyyy/MM/dd HH:mm:ss.SSS" seguido de S (verano) o W (invierno). */
    private static final DateTimeFormatter ENTRADA_ESTACION = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss.SSS");
    private static final DateTimeFormatter SALIDA = DateTimeFormatter.ofPattern("yyyyMMddHHmmss'000'");

    private S27ReportXml() {}

    public static String generar(List<CierreEnCursoFila> datos, String cntId, String cncId, ZoneId zona) {
        StringBuilder sb = new StringBuilder();
        sb.append("<Report xmlns=\"http://stgdc/ws/S27\" IdRpt=\"S27\" IdPet=\"0\" Version=\"")
                .append(VERSION).append("\">\n");
        sb.append("    <Cnc Id=\"").append(esc(cncId)).append("\">\n");
        sb.append("        <Cnt Id=\"").append(esc(cntId)).append("\">\n");

        for (CierreEnCursoFila f : datos) {
            LocalDateTime fh = parsear(f.fecha);
            if (fh == null) fh = LocalDateTime.now(zona);
            String fhTxt = formatear(fh, zona, estacionDe(f.fecha));
            // Sin maxímetro, el concentrador espera el primer cuarto de hora del mes.
            String fxVacio = formatear(LocalDate.of(fh.getYear(), fh.getMonth(), 1).atTime(0, 15), zona);

            for (int p = 0; p < 7; p++) {
                String fxTexto = (f.maxDates != null && p < f.maxDates.length) ? f.maxDates[p] : null;
                LocalDateTime fx = parsear(fxTexto);
                String fxTxt = fx != null ? formatear(fx, zona, estacionDe(fxTexto)) : fxVacio;

                sb.append("            <S27 Fh=\"").append(fhTxt)
                        .append("\" Ctr=\"").append(f.contrato)
                        .append("\" Pt=\"").append(p)
                        .append("\" Mx=\"").append(f.maxDemand[p])
                        .append("\" Fx=\"").append(fxTxt).append("\">\n");
                sb.append("                <Value AIa=\"").append(f.aPlus[p])
                        .append("\" AEa=\"").append(f.aMinus[p])
                        .append("\" R1a=\"").append(f.qi[p])
                        .append("\" R2a=\"").append(f.qii[p])
                        .append("\" R3a=\"").append(f.qiii[p])
                        .append("\" R4a=\"").append(f.qiv[p])
                        .append("\"></Value>\n");
                sb.append("            </S27>\n");
            }
        }

        sb.append("        </Cnt>\n");
        sb.append("    </Cnc>\n");
        sb.append("</Report>");
        return sb.toString();
    }

    /** 'S' o 'W' si el texto trae la estación del reloj al final; null si no la trae. */
    private static Character estacionDe(String s) {
        if (s == null) return null;
        String t = s.trim();
        if (t.isEmpty()) return null;
        char u = t.charAt(t.length() - 1);
        return (u == 'S' || u == 'W') ? Character.valueOf(u) : null;
    }

    private static LocalDateTime parsear(String s) {
        if (s == null) return null;
        try {
            String t = s.trim();
            if (estacionDe(t) != null) {
                return LocalDateTime.parse(t.substring(0, t.length() - 1), ENTRADA_ESTACION);
            }
            return LocalDateTime.parse(t, ENTRADA);
        } catch (Exception e) {
            return null;   // "N/A" u otro formato
        }
    }

    /**
     * yyyyMMddHHmmssSSS + S (verano) o W (invierno). Si la fecha traía la estación (estado del
     * reloj del contador) se respeta; si no, se deduce de la zona horaria.
     */
    private static String formatear(LocalDateTime t, ZoneId zona, Character estacion) {
        char e;
        if (estacion != null) {
            e = estacion;
        } else {
            boolean verano = zona.getRules().isDaylightSavings(t.atZone(zona).toInstant());
            e = verano ? 'S' : 'W';
        }
        return t.format(SALIDA) + e;
    }

    /** Sin estación conocida (fecha sintética): se deduce de la zona horaria. */
    private static String formatear(LocalDateTime t, ZoneId zona) {
        return formatear(t, zona, null);
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }
}