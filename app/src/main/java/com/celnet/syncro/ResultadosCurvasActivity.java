package com.celnet.syncro;

import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.celnet.syncro.adapters.CurvaAdapter;
import com.celnet.syncro.adapters.CurvaCorrienteAdapter;
import com.celnet.syncro.adapters.CurvaEnergiaFaseAdapter;
import com.celnet.syncro.adapters.CurvaVoltajeAdapter;
import com.celnet.syncro.audit.AuditEvento;
import com.celnet.syncro.audit.AuditLog;
import com.celnet.syncro.audit.AuditTipo;
import com.celnet.syncro.export.Iec870CierresJson;
import com.celnet.syncro.export.Iec870CurvasJson;
import com.celnet.syncro.export.IecExcelExport;
import com.celnet.syncro.models.curvas.CurvaCorrienteFila;
import com.celnet.syncro.models.curvas.CurvaEnergiaFaseFila;
import com.celnet.syncro.models.curvas.CurvaFila;
import com.celnet.syncro.models.curvas.CurvaVoltajeFila;
import com.celnet.syncro.models.curvas.TipoCurva;
import com.celnet.syncro.export.Iec870CurvasXlsx;
import com.celnet.syncro.models.iec870.curvas.Iec870LoadProfileRow;
import com.celnet.syncro.session.ConnectionConfig;
import com.celnet.syncro.session.SessionManager;
import com.celnet.syncro.utils.Utils;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class ResultadosCurvasActivity extends BaseActivity {

    // =========================
    // GENERAR XML (S02)
    // =========================
    private String generarCurvasXML(ArrayList<CurvaFila> datos, String cntId, String cncId, String stgVersion) {
        StringBuilder sb = new StringBuilder();
        sb.append("<Report IdRpt=\"S02\" IdPet=\"0\" Version=\"").append(stgVersion).append("\">\n");
        sb.append("  <Cnc Id=\"").append(cncId).append("\">\n");
        sb.append(" <Cnt Id=\"").append(cntId).append("\" Magn=\"1\">\n");

        for (CurvaFila fila : datos) {
            sb.append("      <S02 ")
                    .append("Fh=\"").append(Utils.convertirFecha(fila.fechaHora)).append("\" ")
                    .append("Bc=\"").append(quitarParentesis(fila.bc)).append("\" ")
                    .append("AI=\"").append(fila.ai).append("\" ")
                    .append("AE=\"").append(fila.ae).append("\" ")
                    .append("R1=\"").append(fila.r1).append("\" ")
                    .append("R2=\"").append(fila.r2).append("\" ")
                    .append("R3=\"").append(fila.r3).append("\" ")
                    .append("R4=\"").append(fila.r4).append("\"/>\n");
        }

        sb.append("    </Cnt>\n");
        sb.append("  </Cnc>\n");
        sb.append("</Report>");

        return sb.toString();
    }

    // =========================
    // GENERAR XML (S44)
    // =========================
    private String generarCurvasS44XML(ArrayList<CurvaVoltajeFila> datos, String cntId, String cncId, String stgVersion) {
        StringBuilder sb = new StringBuilder();
        sb.append("<Report IdRpt=\"S44\" IdPet=\"0\" Version=\"").append(stgVersion).append("\">\n");
        sb.append("  <Cnc Id=\"").append(cncId).append("\">\n");
        sb.append(" <Cnt Id=\"").append(cntId).append("\">\n");

        for (CurvaVoltajeFila fila : datos) {
            sb.append("      <S44 ")
                    .append("Fh=\"").append(Utils.convertirFecha(fila.fechaHora)).append("\" ")
                    .append("Bc=\"04\" ")
                    .append("Max_L1v=\"").append(fila.maxL1).append("\" ")
                    .append("Max_L2v=\"").append(fila.maxL2).append("\" ")
                    .append("Max_L3v=\"").append(fila.maxL3).append("\" ")
                    .append("Av_L1v=\"").append(fila.avL1).append("\" ")
                    .append("Av_L2v=\"").append(fila.avL2).append("\" ")
                    .append("Av_L3v=\"").append(fila.avL3).append("\" ")
                    .append("Min_L1v=\"").append(fila.minL1).append("\" ")
                    .append("Min_L2v=\"").append(fila.minL2).append("\" ")
                    .append("Min_L3v=\"").append(fila.minL3).append("\"/>\n");
        }

        sb.append("    </Cnt>\n");
        sb.append("  </Cnc>\n");
        sb.append("</Report>");

        return sb.toString();
    }

    // =========================
    // GENERAR XML (S45)
    // =========================
    private String generarCurvasS45XML(ArrayList<CurvaCorrienteFila> datos, String cntId, String cncId, String stgVersion) {
        StringBuilder sb = new StringBuilder();
        sb.append("<Report IdRpt=\"S45\" IdPet=\"0\" Version=\"").append(stgVersion).append("\">\n");
        sb.append("  <Cnc Id=\"").append(cncId).append("\">\n");
        sb.append(" <Cnt Id=\"").append(cntId).append("\">\n");

        for (CurvaCorrienteFila fila : datos) {
            sb.append("      <S45 ")
                    .append("Fh=\"").append(Utils.convertirFecha(fila.fechaHora)).append("\" ")
                    // El status ya viene formateado como "(8A)"; el XML necesita "8A" sin paréntesis.
                    .append("Bc=\"").append(quitarParentesis(fila.status)).append("\" ")
                    .append("Max_L1i=\"").append(fila.maxL1).append("\" ")
                    .append("Max_L2i=\"").append(fila.maxL2).append("\" ")
                    .append("Max_L3i=\"").append(fila.maxL3).append("\" ")
                    .append("Max_IN=\"").append(fila.maxN).append("\" ")
                    .append("Av_L1i=\"").append(fila.avL1).append("\" ")
                    .append("Av_L2i=\"").append(fila.avL2).append("\" ")
                    .append("Av_L3i=\"").append(fila.avL3).append("\" ")
                    .append("Av_IN=\"").append(fila.avN).append("\" ")
                    .append("Min_L1i=\"").append(fila.minL1).append("\" ")
                    .append("Min_L2i=\"").append(fila.minL2).append("\" ")
                    .append("Min_L3i=\"").append(fila.minL3).append("\" ")
                    .append("Min_IN=\"").append(fila.minN).append("\"/>\n");
        }

        sb.append("    </Cnt>\n");
        sb.append("  </Cnc>\n");
        sb.append("</Report>");

        return sb.toString();
    }

    private String quitarParentesis(String status) {
        if (status == null) return "";
        return status.replace("(", "").replace(")", "");
    }

    // =========================
    // GENERAR XML (S43)
    // =========================
    private String generarCurvasS43XML(ArrayList<CurvaEnergiaFaseFila> datos, String cntId, String cncId, String stgVersion) {
        StringBuilder sb = new StringBuilder();
        sb.append("<Report IdRpt=\"S43\" IdPet=\"0\" Version=\"").append(stgVersion).append("\">\n");
        sb.append("  <Cnc Id=\"").append(cncId).append("\">\n");
        sb.append(" <Cnt Id=\"").append(cntId).append("\">\n");

        // Convención R/S/T -> L1/L2/L3
        for (CurvaEnergiaFaseFila fila : datos) {
            sb.append("      <S43 ")
                    .append("Fh=\"").append(Utils.convertirFecha(fila.fechaHora)).append("\" ")
                    .append("Bc=\"").append(quitarParentesis(fila.status)).append("\" ")
                    .append("AI_L1=\"").append(fila.eaPosR).append("\" ")
                    .append("AE_L1=\"").append(fila.eaNegR).append("\" ")
                    .append("R1_L1=\"").append(fila.q1R).append("\" ")
                    .append("R2_L1=\"").append(fila.q2R).append("\" ")
                    .append("R3_L1=\"").append(fila.q3R).append("\" ")
                    .append("R4_L1=\"").append(fila.q4R).append("\" ")
                    .append("AI_L2=\"").append(fila.eaPosS).append("\" ")
                    .append("AE_L2=\"").append(fila.eaNegS).append("\" ")
                    .append("R1_L2=\"").append(fila.q1S).append("\" ")
                    .append("R2_L2=\"").append(fila.q2S).append("\" ")
                    .append("R3_L2=\"").append(fila.q3S).append("\" ")
                    .append("R4_L2=\"").append(fila.q4S).append("\" ")
                    .append("AI_L3=\"").append(fila.eaPosT).append("\" ")
                    .append("AE_L3=\"").append(fila.eaNegT).append("\" ")
                    .append("R1_L3=\"").append(fila.q1T).append("\" ")
                    .append("R2_L3=\"").append(fila.q2T).append("\" ")
                    .append("R3_L3=\"").append(fila.q3T).append("\" ")
                    .append("R4_L3=\"").append(fila.q4T).append("\"/>\n");
        }

        sb.append("    </Cnt>\n");
        sb.append("  </Cnc>\n");
        sb.append("</Report>");

        return sb.toString();
    }
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_resultados_curvas);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        RecyclerView rv = findViewById(R.id.rvResultados);
        rv.setLayoutManager(new LinearLayoutManager(this));

        LinearLayout headerLayout = findViewById(R.id.headerLayout);
        ExtendedFloatingActionButton btnExport = findViewById(R.id.btnExport);

        HorizontalScrollView scrollS43 = findViewById(R.id.scrollHorizontalS43);
        RecyclerView rvS43 = findViewById(R.id.rvResultadosS43);
        rvS43.setLayoutManager(new LinearLayoutManager(this));
        LinearLayout headerLayoutS43 = findViewById(R.id.headerLayoutS43);

        String tipoCurvaStr = getIntent().getStringExtra("tipoCurva");
        TipoCurva tipoCurva = tipoCurvaStr != null ? TipoCurva.valueOf(tipoCurvaStr) : TipoCurva.INCREMENTAL_S02;
        String cntId = getIntent().getStringExtra("cntId");

        ArrayList<CurvaFila> datosS02 = null;
        ArrayList<CurvaVoltajeFila> datosS44 = null;
        ArrayList<CurvaCorrienteFila> datosS45 = null;
        ArrayList<CurvaEnergiaFaseFila> datosS43 = null;

        switch (tipoCurva) {
            case VOLTAGE_S44:
                datosS44 = getIntent().getParcelableArrayListExtra("datos_curva_voltaje");
                construirCabeceraS44(headerLayout);
                if (datosS44 != null) rv.setAdapter(new CurvaVoltajeAdapter(datosS44));
                break;
            case CURRENT_S45:
                datosS45 = getIntent().getParcelableArrayListExtra("datos_curva_corriente");
                construirCabeceraS45(headerLayout);
                if (datosS45 != null) rv.setAdapter(new CurvaCorrienteAdapter(datosS45));
                break;
            case INCREMENTAL_S02:
                datosS02 = getIntent().getParcelableArrayListExtra("datos_curva_tabla");
                construirCabeceraS02(headerLayout);
                if (datosS02 != null) rv.setAdapter(new CurvaAdapter(datosS02));
                break;
            case ENERGY_PHASE_S43:
                rv.setVisibility(View.GONE);
                headerLayout.setVisibility(View.GONE);
                scrollS43.setVisibility(View.VISIBLE);
                datosS43 = getIntent().getParcelableArrayListExtra("datos_curva_energia_fase");
                construirCabeceraS43(headerLayoutS43);
                if (datosS43 != null) rvS43.setAdapter(new CurvaEnergiaFaseAdapter(datosS43));
                break;
            default:
                datosS02 = getIntent().getParcelableArrayListExtra("datos_curva_tabla");
                construirCabeceraS02(headerLayout);
                if (datosS02 != null) rv.setAdapter(new CurvaAdapter(datosS02));
                break;
        }

        TipoCurva tipoFinal = tipoCurva;
        ArrayList<CurvaFila> finalDatosS02 = datosS02;
        ArrayList<CurvaVoltajeFila> finalDatosS44 = datosS44;
        ArrayList<CurvaCorrienteFila> finalDatosS45 = datosS45;
        ArrayList<CurvaEnergiaFaseFila> finalDatosS43 = datosS43;

        // Curva leída por IEC-870: el informe se exporta a Excel, no a XML
        if (getIntent().hasExtra("datos_curva_iec")) {
            @SuppressWarnings({"unchecked", "deprecation"})
            ArrayList<Iec870LoadProfileRow> registrosIec = (ArrayList<Iec870LoadProfileRow>)
                    getIntent().getSerializableExtra("datos_curva_iec");
            String periodoIec = getIntent().getStringExtra("periodo_iec");
            btnExport.setOnClickListener(v -> {
                if (registrosIec == null || registrosIec.isEmpty()) {
                    Toast.makeText(this, R.string.params_sin_datos, Toast.LENGTH_SHORT).show();
                    return;
                }
                // Formato elegido en la configuración STG de IEC (EXCEL / GISCE json)
                if (IecStgActivity.cargar(this).esJson()) {
                    exportarJsonIec(registrosIec, cntId, periodoIec);
                } else {
                    exportarExcelIec(registrosIec, cntId);
                }
            });
            return;
        }

        btnExport.setOnClickListener(v -> {

            if (tipoFinal != TipoCurva.INCREMENTAL_S02
                    && tipoFinal != TipoCurva.VOLTAGE_S44
                    && tipoFinal != TipoCurva.CURRENT_S45
                    && tipoFinal != TipoCurva.ENERGY_PHASE_S43) {
                Toast.makeText(this, R.string.rcu_export_no_disponible, Toast.LENGTH_SHORT).show();
                return;
            }

            boolean esS44 = tipoFinal == TipoCurva.VOLTAGE_S44;
            boolean esS45 = tipoFinal == TipoCurva.CURRENT_S45;
            boolean esS43 = tipoFinal == TipoCurva.ENERGY_PHASE_S43;

            if (esS44) {
                if (finalDatosS44 == null || finalDatosS44.isEmpty()) {
                    Toast.makeText(this, R.string.params_sin_datos, Toast.LENGTH_SHORT).show();
                    return;
                }
            } else if (esS45) {
                if (finalDatosS45 == null || finalDatosS45.isEmpty()) {
                    Toast.makeText(this, R.string.params_sin_datos, Toast.LENGTH_SHORT).show();
                    return;
                }
            } else if (esS43) {
                if (finalDatosS43 == null || finalDatosS43.isEmpty()) {
                    Toast.makeText(this, R.string.params_sin_datos, Toast.LENGTH_SHORT).show();
                    return;
                }
            } else {
                if (finalDatosS02 == null || finalDatosS02.isEmpty()) {
                    Toast.makeText(this, R.string.params_sin_datos, Toast.LENGTH_SHORT).show();
                    return;
                }
            }

            SharedPreferences prefs = getSharedPreferences("ftp_config", MODE_PRIVATE);
            String cncName = prefs.getString("cncName", "Syncro");
            String stgVersion = prefs.getString("stgVersion", "3.1.c");

            String xml;
            String idReporte;
            if (esS44) {
                xml = generarCurvasS44XML(finalDatosS44, cntId, cncName, stgVersion);
                idReporte = "S44";
            } else if (esS45) {
                xml = generarCurvasS45XML(finalDatosS45, cntId, cncName, stgVersion);
                idReporte = "S45";
            } else if (esS43) {
                xml = generarCurvasS43XML(finalDatosS43, cntId, cncName, stgVersion);
                idReporte = "S43";
            } else {
                xml = generarCurvasXML(finalDatosS02, cntId, cncName, stgVersion);
                idReporte = "S02";
            }

            final int nRegistros = esS44 ? finalDatosS44.size()
                    : esS45 ? finalDatosS45.size()
                    : esS43 ? finalDatosS43.size()
                    : finalDatosS02.size();

            cncName = cncName.replaceAll("\\s+", "_");

            String fechaActual = new SimpleDateFormat("yyyyMMddHHmmss", Locale.getDefault()).format(new Date());
            String nombreFichero = cncName + "_0_" + idReporte + "_0_" + fechaActual;

            File downloadsFolder = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            File syncroFolder = new File(downloadsFolder, "Syncro/Reports/DLMS");
            if (!syncroFolder.exists()) syncroFolder.mkdirs();

            File file = new File(syncroFolder, nombreFichero);

            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(xml.getBytes());
                fos.flush();
                auditarGeneracion(cntId, idReporte, file.getName(), nRegistros, null);

                String afterGenerate = prefs.getString("afterGenerate", "Guardar e intentar enviar al FTP inmediatamente");
                String afterSend = prefs.getString("afterSend", "Mover a la carpeta de backup del dispositivo");

                if (afterGenerate.equals("Solo guardar para enviar al FTP mas tarde")) {
                    Toast.makeText(this, R.string.params_guardado_posterior, Toast.LENGTH_LONG).show();
                    return;
                }

                new Thread(() -> {
                    boolean subidaCorrecta = false;
                    try {
                        String protocolo = prefs.getString("protocolo", "FTP");
                        if ("SFTP".equalsIgnoreCase(protocolo)) {
                            subidaCorrecta = Utils.subirArchivoSFTP(ResultadosCurvasActivity.this, file);
                        } else if ("FTPS".equalsIgnoreCase(protocolo)) {
                            subidaCorrecta = Utils.subirArchivoFTPS(ResultadosCurvasActivity.this, file);
                        } else {
                            subidaCorrecta = Utils.subirArchivoFTP(ResultadosCurvasActivity.this, file);
                        }
                        auditarEnvio(cntId, file.getName(), protocolo, afterSend,
                                subidaCorrecta ? null : "UPLOAD_FAILED",
                                subidaCorrecta ? null : "El servidor rechazó o no recibió el fichero");
                        if (subidaCorrecta) {
                            Utils.gestionarArchivoTrasEnvio(file, afterSend, ResultadosCurvasActivity.this);
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                        auditarEnvio(cntId, file.getName(), null, null, "UPLOAD_ERROR",
                                e.getClass().getSimpleName() + ": " + e.getMessage());
                    }

                    boolean resultadoFinal = subidaCorrecta;
                    runOnUiThread(() -> {
                        Toast.makeText(ResultadosCurvasActivity.this,
                                resultadoFinal ? R.string.params_enviado_ok : R.string.params_enviado_error,
                                Toast.LENGTH_LONG).show();
                    });
                }).start();

            } catch (IOException e) {
                e.printStackTrace();
                auditarGeneracion(cntId, idReporte, nombreFichero, nRegistros, e);
                Toast.makeText(this, R.string.rcu_error_xml, Toast.LENGTH_LONG).show();
            }
        });
    }

    // =========================
    // AUDITORÍA
    // =========================

    /** Registra en la auditoría la generación del reporte XML de curvas (DLMS) en el dispositivo. */
    private void auditarGeneracion(String cntId, String idReporte, String archivo, int registros,
                                   Exception error) {
        AuditEvento ev = AuditLog.evento(this, AuditTipo.REPORT_EXPORT)
                .descripcion("Generación del reporte de curvas (" + idReporte + ")")
                .contador(cntId, "DLMS")
                .detalle("archivo", archivo)
                .detalle("informe", idReporte)
                .detalle("formato", "XML")
                .detalle("registros", registros);
        if (error != null) {
            ev.fallo("WRITE_FAILED", error.getMessage());
        }
        ev.registrar();
    }

    /**
     * Registra en la auditoría el envío del reporte. errorCodigo == null significa envío correcto
     * (entonces afterSend es la acción posterior configurada).
     */
    private void auditarEnvio(String cntId, String archivo, String protocolo, String afterSend,
                              String errorCodigo, String errorMensaje) {
        AuditEvento ev = AuditLog.evento(this, AuditTipo.REPORT_SEND)
                .descripcion("Envío de reporte por " + (protocolo != null ? protocolo : "FTP"))
                .contador(cntId, "DLMS")
                .detalle("archivo", archivo)
                .detalle("origen", "DLMS");
        if (protocolo != null) {
            ev.detalle("protocolo_envio", protocolo);
        }
        if (errorCodigo != null) {
            ev.fallo(errorCodigo, errorMensaje);
        } else if (afterSend != null) {
            ev.detalle("accion_posterior", afterSend);
        }
        ev.registrar();
    }

    // =========================
    // EXPORTACIÓN A EXCEL (IEC-870)
    // =========================

    /** Guarda la curva en Descargas/Syncro/Reports/IEC como .xlsx. */
    private void exportarExcelIec(ArrayList<Iec870LoadProfileRow> registros, String contador) {
        if (registros == null || registros.isEmpty()) {
            Toast.makeText(this, R.string.params_sin_datos, Toast.LENGTH_SHORT).show();
            return;
        }
        IecExcelExport.exportar(this, contador,
                id -> nombreExcel(id, registros),
                out -> Iec870CurvasXlsx.generar(out, contador, registros),
                "CURVA_CARGA", registros.size());
    }

    /** Curva horaria/cuartihoraria en JSON; se guarda y envía igual que el Excel (carpeta IEC + FTP de IEC). */
    private void exportarJsonIec(ArrayList<Iec870LoadProfileRow> registros, String contador,
                                 String periodo) {
        IecConfigContadorActivity.Config serial = IecConfigContadorActivity.cargar(this);
        ConnectionConfig cc = SessionManager.getInstance().getConnectionConfig();
        Iec870CierresJson.Puerto puerto = new Iec870CierresJson.Puerto(
                serial.baud, serial.dataBits, serial.parity, serial.stopBits,
                cc != null ? cc.getIecLinkAddress() : 0,
                cc != null ? cc.getIecMeasuringPoint() : 0,
                cc != null ? cc.getIecPassword() : 0);
        IecExcelExport.exportar(this, contador,
                id -> IecExcelExport.limpiar(id) + "_Curvas_" + IecExcelExport.fechaActual() + ".json",
                out -> Iec870CurvasJson.generar(out, contador != null ? contador : "", registros,
                        periodo, puerto),
                "CURVA_CARGA", registros.size());
    }

    /** "IdCnt_Curvas_yyyyMMddHHmmss.xlsx" (la fecha y hora de la exportación, como en DLMS). */
    private static String nombreExcel(String id, ArrayList<Iec870LoadProfileRow> registros) {
        return IecExcelExport.limpiar(id) + "_Curvas_" + IecExcelExport.fechaActual() + ".xlsx";
    }

    // =========================
    // CABECERAS DINÁMICAS
    // =========================
    private void construirCabeceraS02(LinearLayout header) {
        header.removeAllViews();
        addHeaderCell(header, getString(R.string.rcu_fecha_hora), 2, false);
        addHeaderCell(header, "Bc", 1, true);
        addHeaderCell(header, "AI", 1, true);
        addHeaderCell(header, "AE", 1, true);
        addHeaderCell(header, "R1", 1, true);
        addHeaderCell(header, "R2", 1, true);
        addHeaderCell(header, "R3", 1, true);
        addHeaderCell(header, "R4", 1, true);
    }

    private void construirCabeceraS44(LinearLayout header) {
        header.removeAllViews();
        addHeaderCell(header, getString(R.string.rcu_fecha_hora), 2, false);
        addHeaderCell(header, "Max_L1v", 1, true);
        addHeaderCell(header, "Max_L2v", 1, true);
        addHeaderCell(header, "Max_L3v", 1, true);
        addHeaderCell(header, "Av_L1v", 1, true);
        addHeaderCell(header, "Av_L2v", 1, true);
        addHeaderCell(header, "Av_L3v", 1, true);
        addHeaderCell(header, "Min_L1v", 1, true);
        addHeaderCell(header, "Min_L2v", 1, true);
        addHeaderCell(header, "Min_L3v", 1, true);
        addHeaderCell(header, "Status", 1, true);
    }

    private void construirCabeceraS45(LinearLayout header) {
        header.removeAllViews();
        addHeaderCell(header, getString(R.string.rcu_fecha_hora), 2, false);
        addHeaderCell(header, "Max_L1i", 1, true);
        addHeaderCell(header, "Max_L2i", 1, true);
        addHeaderCell(header, "Max_L3i", 1, true);
        addHeaderCell(header, "Max_Ni", 1, true);
        addHeaderCell(header, "Av_L1i", 1, true);
        addHeaderCell(header, "Av_L2i", 1, true);
        addHeaderCell(header, "Av_L3i", 1, true);
        addHeaderCell(header, "Av_Ni", 1, true);
        addHeaderCell(header, "Min_L1i", 1, true);
        addHeaderCell(header, "Min_L2i", 1, true);
        addHeaderCell(header, "Min_L3i", 1, true);
        addHeaderCell(header, "Min_Ni", 1, true);
        addHeaderCell(header, "Status", 1, true);
    }

    private void addHeaderCell(LinearLayout header, String texto, float peso, boolean alinearFin) {
        TextView tv = new TextView(this);
        tv.setText(texto);
        tv.setAllCaps(true);
        tv.setTypeface(tv.getTypeface(), Typeface.BOLD);
        tv.setTextSize(12);
        tv.setTextColor(getResources().getColor(R.color.primary_dark, getTheme()));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, peso);
        tv.setLayoutParams(lp);
        if (alinearFin) tv.setGravity(Gravity.END);
        header.addView(tv);
    }

    private void construirCabeceraS43(LinearLayout header) {
        header.removeAllViews();
        addHeaderCellFixed(header, getString(R.string.rcu_fecha_hora), 130);
        addHeaderCellFixed(header, "EA+ R", 80); addHeaderCellFixed(header, "EA- R", 80);
        addHeaderCellFixed(header, "Q1 R", 80); addHeaderCellFixed(header, "Q2 R", 80);
        addHeaderCellFixed(header, "Q3 R", 80); addHeaderCellFixed(header, "Q4 R", 80);
        addHeaderCellFixed(header, "EA+ S", 80); addHeaderCellFixed(header, "EA- S", 80);
        addHeaderCellFixed(header, "Q1 S", 80); addHeaderCellFixed(header, "Q2 S", 80);
        addHeaderCellFixed(header, "Q3 S", 80); addHeaderCellFixed(header, "Q4 S", 80);
        addHeaderCellFixed(header, "EA+ T", 80); addHeaderCellFixed(header, "EA- T", 80);
        addHeaderCellFixed(header, "Q1 T", 80); addHeaderCellFixed(header, "Q2 T", 80);
        addHeaderCellFixed(header, "Q3 T", 80); addHeaderCellFixed(header, "Q4 T", 80);
        addHeaderCellFixed(header, "Status", 80);
    }

    private void addHeaderCellFixed(LinearLayout header, String texto, int widthDp) {
        TextView tv = new TextView(this);
        tv.setText(texto);
        tv.setAllCaps(true);
        tv.setTypeface(tv.getTypeface(), Typeface.BOLD);
        tv.setTextSize(12);
        tv.setTextColor(getResources().getColor(R.color.primary_dark, getTheme()));
        float density = getResources().getDisplayMetrics().density;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (widthDp * density), ViewGroup.LayoutParams.WRAP_CONTENT);
        tv.setLayoutParams(lp);
        tv.setGravity(Gravity.END);
        header.addView(tv);
    }
}