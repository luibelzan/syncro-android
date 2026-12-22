package com.celnet.syncro.audit;

import android.content.Context;

import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

/**
 * Programa la subida de los registros de auditoría a Firestore.
 *
 * Los registros siempre se escriben primero en local (AuditLog). Esta clase solo pide a
 * WorkManager que, cuando haya red, ejecute {@link AuditSyncWorker}. Sin red no pasa nada:
 * el trabajo espera y los registros siguen en el dispositivo.
 *
 * Nunca lanza excepciones: un fallo al programar no debe afectar a la app.
 */
public final class AuditSync {

    private static final String TRABAJO_PERIODICO = "audit_sync_periodico";
    private static final String TRABAJO_AHORA = "audit_sync_ahora";
    private static final long PERIODO_HORAS = 3;

    private AuditSync() { }

    private static Constraints conRed() {
        return new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
    }

    /** Subida periódica de respaldo. Llamar al arrancar la app (no duplica si ya existe). */
    public static void programar(Context contexto) {
        try {
            PeriodicWorkRequest peticion = new PeriodicWorkRequest.Builder(
                    AuditSyncWorker.class, PERIODO_HORAS, TimeUnit.HOURS)
                    .setConstraints(conRed())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                    .build();
            WorkManager.getInstance(contexto.getApplicationContext())
                    .enqueueUniquePeriodicWork(TRABAJO_PERIODICO,
                            ExistingPeriodicWorkPolicy.KEEP, peticion);
        } catch (Exception ignorada) { }
    }

    /** Pide una subida en cuanto haya red (al arrancar y al cerrar cada sesión). */
    public static void solicitar(Context contexto) {
        try {
            OneTimeWorkRequest peticion = new OneTimeWorkRequest.Builder(AuditSyncWorker.class)
                    .setConstraints(conRed())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .build();
            WorkManager.getInstance(contexto.getApplicationContext())
                    .enqueueUniqueWork(TRABAJO_AHORA,
                            ExistingWorkPolicy.APPEND_OR_REPLACE, peticion);
        } catch (Exception ignorada) { }
    }
}