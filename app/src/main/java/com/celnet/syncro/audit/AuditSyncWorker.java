package com.celnet.syncro.audit;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

/** Ejecuta la subida de auditoría en segundo plano. Si falla, WorkManager reintenta con espera creciente. */
public class AuditSyncWorker extends Worker {

    private static final int MAX_INTENTOS = 6; // solo para la petición puntual; la periódica sigue sola

    public AuditSyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        try {
            new AuditUploader(getApplicationContext()).subirPendiente();
            return Result.success();
        } catch (Exception e) {
            Log.w("AuditSync", "Subida de auditoría pendiente: " + e);
            return getRunAttemptCount() >= MAX_INTENTOS ? Result.failure() : Result.retry();
        }
    }
}