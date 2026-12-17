package pt.bebidasaporta

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

const val CANAL = "encomendas"

fun criarCanal(ctx: Context) {
    val canal = NotificationChannel(CANAL, "Encomendas novas", NotificationManager.IMPORTANCE_HIGH)
    ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
}

@SuppressLint("MissingPermission")
fun notificar(ctx: Context, n: Int, texto: String, id: Int = 1) {
    if (Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) return
    criarCanal(ctx)
    val abrir = PendingIntent.getActivity(
        ctx, id, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
    val aviso = NotificationCompat.Builder(ctx, CANAL)
        .setSmallIcon(R.drawable.ic_notif)
        .setContentTitle(if (n == 1) "Nova encomenda" else "$n encomendas novas")
        .setContentText(texto)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setContentIntent(abrir)
        .setAutoCancel(true)
        .setDefaults(NotificationCompat.DEFAULT_ALL)
        .build()
    NotificationManagerCompat.from(ctx).notify(id, aviso)
}

// Verifica encomendas novas de 15 em 15 minutos, mesmo com a app fechada.
class VerificarWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("loja", Context.MODE_PRIVATE)
        val token = prefs.getString("token", "") ?: ""
        if (token.isEmpty()) return Result.success()
        return try {
            val lista = Encomenda.parseLista(Api.get("acao=encomendas&token=" + cod(token)))
            val ultimo = prefs.getInt("ultimo", 0)
            val novas = lista.filter { it.seq > ultimo && it.estado == "Nova" }
            if (novas.isNotEmpty()) {
                notificar(applicationContext, novas.size, novas.joinToString { "${it.numero} · ${eur(it.total)}" })
            }
            val max = lista.maxOfOrNull { it.seq } ?: 0
            if (max > ultimo) prefs.edit().putInt("ultimo", max).apply()
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}

fun agendar(ctx: Context) {
    val pedido = PeriodicWorkRequestBuilder<VerificarWorker>(15, TimeUnit.MINUTES)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("verificar", ExistingPeriodicWorkPolicy.KEEP, pedido)
}
