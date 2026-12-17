package pt.bebidasaporta

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val CANAL_VIGIA = "vigia"

// Fica à escuta do canal de avisos (ntfy.sh) e mostra uma notificação
// no momento em que entra uma encomenda, mesmo com a app fechada.
class VigiaService : Service() {
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tarefa: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = getSharedPreferences("loja", Context.MODE_PRIVATE)
        if (prefs.getString("token", "").isNullOrEmpty() || BuildConfig.NTFY_TOPICO.isEmpty()) {
            stopSelf()
            return START_NOT_STICKY
        }
        arrancarPrimeiroPlano()
        if (tarefa?.isActive != true) tarefa = escopo.launch { escutar() }
        return START_STICKY
    }

    override fun onDestroy() {
        escopo.cancel()
        super.onDestroy()
    }

    private fun arrancarPrimeiroPlano() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CANAL_VIGIA, "À espera de encomendas", NotificationManager.IMPORTANCE_MIN).apply {
                setShowBadge(false)
            }
        )
        val abrir = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n: Notification = NotificationCompat.Builder(this, CANAL_VIGIA)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("À espera de encomendas")
            .setContentText("Recebes um aviso logo que entre uma encomenda.")
            .setOngoing(true)
            .setContentIntent(abrir)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(2, n)
        }
    }

    private suspend fun escutar() {
        val prefs = getSharedPreferences("loja", Context.MODE_PRIVATE)
        criarCanal(this)
        while (escopo.isActive) {
            try {
                val desde = prefs.getString("ntfy_ultimo", null)
                val url = "https://ntfy.sh/${BuildConfig.NTFY_TOPICO}/json" + (if (desde != null) "?since=$desde" else "")
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 15000
                c.readTimeout = 120000 // o ntfy manda um sinal de vida a cada ~45 s
                try {
                    c.inputStream.bufferedReader(Charsets.UTF_8).useLines { linhas ->
                        for (linha in linhas) {
                            if (!escopo.isActive) break
                            if (linha.isBlank()) continue
                            val o = JSONObject(linha)
                            if (o.optString("event") != "message") continue
                            prefs.edit().putString("ntfy_ultimo", o.optString("id")).apply()
                            val texto = o.optString("message", "Nova encomenda")
                            val num = Regex("B(\\d+)").find(texto)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                            val ultimo = prefs.getInt("ultimo", 0)
                            if (num == 0 || num > ultimo) {
                                if (num > ultimo) prefs.edit().putInt("ultimo", num).apply()
                                notificar(this, 1, texto, if (num > 0) 100 + num else 99)
                            }
                        }
                    }
                } finally {
                    c.disconnect()
                }
            } catch (e: Exception) {
                // sem rede ou ligação cortada: tenta de novo daqui a pouco
            }
            delay(5000)
        }
    }

    companion object {
        fun iniciar(ctx: Context) {
            if (BuildConfig.NTFY_TOPICO.isEmpty()) return
            runCatching { ctx.startForegroundService(Intent(ctx, VigiaService::class.java)) }
        }

        fun parar(ctx: Context) {
            ctx.stopService(Intent(ctx, VigiaService::class.java))
        }
    }
}

// Volta a ligar a escuta depois de o telemóvel reiniciar ou a app ser atualizada.
class ArranqueReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val prefs = ctx.getSharedPreferences("loja", Context.MODE_PRIVATE)
        if (!prefs.getString("token", "").isNullOrEmpty()) {
            VigiaService.iniciar(ctx)
            agendar(ctx)
        }
    }
}
