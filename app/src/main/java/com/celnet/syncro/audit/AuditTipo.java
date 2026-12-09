package com.celnet.syncro.audit;

/**
 * Catálogo cerrado de tipos de evento. Cada tipo lleva su categoría y su nivel por defecto.
 * Se amplía pantalla a pantalla según se migran; los nombres son códigos estables en inglés.
 */
public enum AuditTipo {
    // Autenticación
    AUTH_LOGIN(AuditEvento.Categoria.AUTENTICACION, AuditEvento.Nivel.INFO),
    AUTH_LOGIN_FAILED(AuditEvento.Categoria.AUTENTICACION, AuditEvento.Nivel.WARN),
    AUTH_LOGOUT(AuditEvento.Categoria.AUTENTICACION, AuditEvento.Nivel.INFO),

    // Comunicación
    DEVICE_CONNECTION(AuditEvento.Categoria.COMUNICACION, AuditEvento.Nivel.INFO),

    // Configuración
    DLMS_CONFIG_UPDATE(AuditEvento.Categoria.CONFIGURACION, AuditEvento.Nivel.WARN),
    FTP_CONFIG_UPDATE(AuditEvento.Categoria.CONFIGURACION, AuditEvento.Nivel.WARN),
    IEC_CONFIG_UPDATE(AuditEvento.Categoria.CONFIGURACION, AuditEvento.Nivel.WARN),
    STG_CONFIG_UPDATE(AuditEvento.Categoria.CONFIGURACION, AuditEvento.Nivel.WARN),

    // Lectura
    LOAD_PROFILE_READ(AuditEvento.Categoria.LECTURA, AuditEvento.Nivel.INFO),
    DIFF_CURRENT_READ(AuditEvento.Categoria.LECTURA, AuditEvento.Nivel.INFO),
    ICP_STATE_READ(AuditEvento.Categoria.LECTURA, AuditEvento.Nivel.INFO),
    METER_INFO_READ(AuditEvento.Categoria.LECTURA, AuditEvento.Nivel.INFO),
    CONTRACT_READ(AuditEvento.Categoria.LECTURA, AuditEvento.Nivel.INFO),
    METER_PARAMS_READ(AuditEvento.Categoria.LECTURA, AuditEvento.Nivel.INFO),
    PRIME_CHANNEL_READ(AuditEvento.Categoria.LECTURA, AuditEvento.Nivel.INFO),
    PRIME_SECURITY_READ(AuditEvento.Categoria.LECTURA, AuditEvento.Nivel.INFO),
    INSTANT_VALUES_READ(AuditEvento.Categoria.LECTURA, AuditEvento.Nivel.INFO),
    DISPLAY_PARAMS_READ(AuditEvento.Categoria.LECTURA, AuditEvento.Nivel.INFO),
    PORT_CONFIG_READ(AuditEvento.Categoria.LECTURA, AuditEvento.Nivel.INFO),
    TRAFO_RATIO_READ(AuditEvento.Categoria.LECTURA, AuditEvento.Nivel.INFO),
    EVENT_LOG_READ(AuditEvento.Categoria.LECTURA, AuditEvento.Nivel.INFO),
    CLOCK_READ(AuditEvento.Categoria.LECTURA, AuditEvento.Nivel.INFO),
    BILLING_READ(AuditEvento.Categoria.LECTURA, AuditEvento.Nivel.INFO),

    // Exportación / gestión de reportes
    REPORT_EXPORT(AuditEvento.Categoria.EXPORTACION, AuditEvento.Nivel.INFO),
    REPORT_SEND(AuditEvento.Categoria.EXPORTACION, AuditEvento.Nivel.INFO),
    REPORT_DELETE(AuditEvento.Categoria.EXPORTACION, AuditEvento.Nivel.WARN),

    // Control / escritura sobre el contador (operaciones sensibles: nivel WARN)
    CLOCK_PROGRAM(AuditEvento.Categoria.CONTROL, AuditEvento.Nivel.WARN),
    CONTRACT_PROGRAM(AuditEvento.Categoria.CONTROL, AuditEvento.Nivel.WARN),
    PRIME_CHANNEL_PROGRAM(AuditEvento.Categoria.CONTROL, AuditEvento.Nivel.WARN),
    PRIME_SECURITY_PROGRAM(AuditEvento.Categoria.CONTROL, AuditEvento.Nivel.WARN),
    DISPLAY_PARAMS_PROGRAM(AuditEvento.Categoria.CONTROL, AuditEvento.Nivel.WARN),
    PORT_CONFIG_PROGRAM(AuditEvento.Categoria.CONTROL, AuditEvento.Nivel.WARN),
    TRAFO_RATIO_PROGRAM(AuditEvento.Categoria.CONTROL, AuditEvento.Nivel.WARN),
    DIFF_CURRENT_PROGRAM(AuditEvento.Categoria.CONTROL, AuditEvento.Nivel.WARN),
    ICP_CONTROL(AuditEvento.Categoria.CONTROL, AuditEvento.Nivel.WARN),
    PASSWORD_CHANGE(AuditEvento.Categoria.CONTROL, AuditEvento.Nivel.WARN),

    // Acciones aún no migradas (texto libre de la versión anterior)
    LEGACY_ACTION(AuditEvento.Categoria.GENERAL, AuditEvento.Nivel.INFO);

    final AuditEvento.Categoria categoria;
    final AuditEvento.Nivel nivel;

    AuditTipo(AuditEvento.Categoria categoria, AuditEvento.Nivel nivel) {
        this.categoria = categoria;
        this.nivel = nivel;
    }
}