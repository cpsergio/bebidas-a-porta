package pt.bebidasaporta

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.coroutines.resume

data class Ponto(val lat: Double, val lng: Double)

data class MoradaGps(val rua: String, val porta: String, val incompleta: Boolean)

/** Localização e moradas: usa o GPS do telemóvel e o serviço de moradas do Android; se falhar, o OpenStreetMap. */
object Local {
    private val PT = Locale("pt", "PT")

    @SuppressLint("MissingPermission")
    suspend fun obter(ctx: Context): Ponto? {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val fornecedores = buildList {
            if (Build.VERSION.SDK_INT >= 31 && lm.allProviders.contains(LocationManager.FUSED_PROVIDER)) add(LocationManager.FUSED_PROVIDER)
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) add(LocationManager.NETWORK_PROVIDER)
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) add(LocationManager.GPS_PROVIDER)
        }
        for (f in fornecedores) {
            val loc = withTimeoutOrNull(15000) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val sinal = androidx.core.os.CancellationSignal()
                    cont.invokeOnCancellation { sinal.cancel() }
                    runCatching {
                        LocationManagerCompat.getCurrentLocation(lm, f, sinal, Executors.newSingleThreadExecutor()) { l ->
                            if (cont.isActive) cont.resume(l)
                        }
                    }.onFailure { if (cont.isActive) cont.resume(null) }
                }
            }
            if (loc != null) return Ponto(loc.latitude, loc.longitude)
        }
        // último recurso: a última posição conhecida (até 10 minutos)
        val recente = fornecedores.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .filter { System.currentTimeMillis() - it.time < 10 * 60 * 1000 }.maxByOrNull { it.time }
        return recente?.let { Ponto(it.latitude, it.longitude) }
    }

    /** Coordenadas → rua e localidade. */
    @Suppress("DEPRECATION")
    suspend fun morada(ctx: Context, p: Ponto): MoradaGps? = withContext(Dispatchers.IO) {
        if (Geocoder.isPresent()) {
            runCatching {
                val a = Geocoder(ctx, PT).getFromLocation(p.lat, p.lng, 1)?.firstOrNull()
                if (a != null) {
                    val rua = a.thoroughfare ?: ""
                    val terra = a.locality ?: a.subLocality ?: a.subAdminArea ?: ""
                    if (rua.isNotEmpty() || terra.isNotEmpty())
                        return@withContext MoradaGps(juntar(rua, a.postalCode, terra), a.subThoroughfare ?: "", rua.isEmpty())
                }
            }
        }
        runCatching {
            val j = JSONObject(http("https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=${p.lat}&lon=${p.lng}&zoom=18&addressdetails=1&accept-language=pt"))
            val a = j.optJSONObject("address") ?: JSONObject()
            val rua = listOf("road", "pedestrian", "footway", "residential").firstNotNullOfOrNull { a.optString(it).ifEmpty { null } } ?: ""
            val terra = listOf("village", "town", "suburb", "city_district", "city", "municipality").firstNotNullOfOrNull { a.optString(it).ifEmpty { null } } ?: ""
            if (rua.isEmpty() && terra.isEmpty()) null
            else MoradaGps(juntar(rua, a.optString("postcode"), terra), a.optString("house_number"), rua.isEmpty())
        }.getOrNull()
    }

    /** Morada escrita → coordenadas. */
    @Suppress("DEPRECATION")
    suspend fun procurar(ctx: Context, texto: String): Ponto? = withContext(Dispatchers.IO) {
        val q = "$texto, Portugal"
        if (Geocoder.isPresent()) {
            runCatching {
                val a = Geocoder(ctx, PT).getFromLocationName(q, 1)?.firstOrNull()
                if (a != null) return@withContext Ponto(a.latitude, a.longitude)
            }
        }
        runCatching {
            val arr = JSONArray(http("https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&countrycodes=pt&accept-language=pt&q=" + URLEncoder.encode(texto, "UTF-8")))
            if (arr.length() == 0) null else arr.getJSONObject(0).let { Ponto(it.getString("lat").toDouble(), it.getString("lon").toDouble()) }
        }.getOrNull()
    }

    private fun juntar(rua: String, cp: String?, terra: String): String =
        listOf(rua, listOf(cp ?: "", terra).filter { it.isNotBlank() }.joinToString(" ")).filter { it.isNotBlank() }.joinToString(", ")

    private fun http(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8000
            c.readTimeout = 8000
            c.setRequestProperty("User-Agent", "JaAi-app/1.0 (Android)")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}
