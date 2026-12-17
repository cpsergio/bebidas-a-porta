package pt.bebidasaporta

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class Produto(val id: String, val nome: String, val categoria: String, val preco: Double, val imagem: String = "", val icone: String = "")

data class Zona(val nome: String, val taxa: Double, val tempo: String, val km: Double = 0.0)

data class Catalogo(
    val produtos: List<Produto>,
    val zonas: List<Zona>,
    val minimo: Double,
    val gratis: Double,
    val horario: String,
    val contacto: String,
    val aberto: Boolean,
    val baseLat: Double = 41.4867,
    val baseLng: Double = -8.3424
) {
    companion object {
        fun parse(txt: String): Catalogo {
            val o = JSONObject(txt)
            if (o.has("erro")) throw IOException(o.getString("erro"))
            val ps = o.getJSONArray("produtos")
            val zs = o.getJSONArray("zonas")
            val c = o.getJSONObject("config")
            val base = c.optJSONObject("base")
            val zonasLidas = (0 until zs.length()).map { i ->
                val z = zs.getJSONObject(i)
                Zona(z.getString("nome"), z.getDouble("taxa"), z.optString("tempo", ""), z.optDouble("km", 0.0))
            }
            // se a folha ainda não tiver distâncias, usa 3, 6 e 10 km (como o site)
            val zonasKm = if (zonasLidas.any { it.km > 0 }) zonasLidas
            else zonasLidas.mapIndexed { i, z -> z.copy(km = listOf(3.0, 6.0, 10.0).getOrElse(i) { 0.0 }) }
            return Catalogo(
                baseLat = base?.optDouble("lat", 41.4867) ?: 41.4867,
                baseLng = base?.optDouble("lng", -8.3424) ?: -8.3424,
                produtos = (0 until ps.length()).map { i ->
                    val p = ps.getJSONObject(i)
                    Produto(
                        p.getString("id"), p.getString("nome"), p.optString("categoria", "Outros"), p.getDouble("preco"),
                        p.optString("imagem"), p.optString("icone")
                    )
                },
                zonas = zonasKm,
                minimo = c.optDouble("minimo", 0.0),
                gratis = c.optDouble("gratis", 999999.0),
                horario = c.optString("horario", ""),
                contacto = c.optString("contacto", ""),
                aberto = c.optBoolean("aberto", true)
            )
        }

        fun exemplo() = Catalogo(
            produtos = listOf(
                Produto("sb20", "Super Bock mini 6×20 cl", "Cervejas", 5.49),
                Produto("vtto", "Vinho tinto Douro 75 cl", "Vinhos", 7.90),
                Produto("gin", "Gin 70 cl", "Destilados", 22.50),
                Produto("ton", "Água tónica 4×20 cl", "Sem álcool", 3.20),
                Produto("gelo", "Gelo 2 kg", "Extras", 1.99)
            ),
            zonas = listOf(
                Zona("Zona 1 · até 3 km", 2.5, "20–30 min", 3.0),
                Zona("Zona 2 · 3 a 6 km", 4.0, "30–40 min", 6.0),
                Zona("Zona 3 · 6 a 10 km", 6.0, "40–55 min", 10.0)
            ),
            minimo = 15.0, gratis = 50.0, horario = "22h–7h", contacto = "937 756 659", aberto = true
        )
    }
}

data class Encomenda(
    val numero: String,
    val data: String,
    val estado: String,
    val nome: String,
    val telemovel: String,
    val morada: String,
    val zona: String,
    val produtos: String,
    val total: Double,
    val pagamento: String,
    val obs: String,
    val local: String = ""
) {
    val seq: Int get() = numero.filter { it.isDigit() }.toIntOrNull() ?: 0

    companion object {
        fun parseLista(txt: String): List<Encomenda> {
            val o = JSONObject(txt)
            if (o.has("erro")) throw IOException(o.getString("erro"))
            val a = o.getJSONArray("encomendas")
            return (0 until a.length()).map { i ->
                val e = a.getJSONObject(i)
                Encomenda(
                    numero = e.optString("numero"), data = e.optString("data"), estado = e.optString("estado"),
                    nome = e.optString("nome"), telemovel = e.optString("telemovel"), morada = e.optString("morada"),
                    zona = e.optString("zona"), produtos = e.optString("produtos"), total = e.optDouble("total", 0.0),
                    pagamento = e.optString("pagamento"), obs = e.optString("obs"),
                    local = e.optString("local")
                )
            }
        }
    }
}

fun eur(v: Double): String = String.format(Locale("pt", "PT"), "%.2f €", v)

fun cod(s: String): String = URLEncoder.encode(s, "UTF-8")

object Api {
    val configurado: Boolean get() = BuildConfig.URL_ENCOMENDAS.startsWith("https://")

    suspend fun get(query: String): String = withContext(Dispatchers.IO) {
        pedir(BuildConfig.URL_ENCOMENDAS + "?" + query, null)
    }

    suspend fun post(o: JSONObject): String = withContext(Dispatchers.IO) {
        pedir(BuildConfig.URL_ENCOMENDAS, o.toString())
    }

    // O Apps Script responde com um redirecionamento; seguimo-lo à mão (sempre com GET).
    private fun pedir(inicio: String, corpo: String?): String {
        if (!configurado) throw IOException("App ainda não ligada ao servidor.")
        var url = inicio
        var body = corpo
        repeat(6) {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = 15000
                c.readTimeout = 30000
                val b = body
                if (b != null) {
                    c.requestMethod = "POST"
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "text/plain;charset=utf-8")
                    c.outputStream.use { it.write(b.toByteArray(Charsets.UTF_8)) }
                }
                val code = c.responseCode
                if (code in 300..399) {
                    val loc = c.getHeaderField("Location") ?: throw IOException("Resposta inválida do servidor.")
                    url = URL(URL(url), loc).toString()
                    body = null
                } else if (code >= 400) {
                    throw IOException("O servidor respondeu com erro $code.")
                } else {
                    val t = c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    if (t.trimStart().startsWith("<")) {
                        // o Apps Script devolve uma página HTML quando o código dá erro ou não tem acesso público
                        val txt = t.replace(Regex("(?s)<(script|style)[^>]*>.*?</\\1>"), " ")
                            .replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim().take(180)
                        throw IOException("O servidor devolveu uma página de erro: $txt")
                    }
                    return t
                }
            } finally {
                c.disconnect()
            }
        }
        throw IOException("Demasiados redirecionamentos.")
    }
}


/** Distância em linha reta, em km. */
fun distanciaKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val r = Math.PI / 180
    val dLat = (lat2 - lat1) * r
    val dLng = (lng2 - lng1) * r
    val a = Math.sin(dLat / 2).let { it * it } + Math.cos(lat1 * r) * Math.cos(lat2 * r) * Math.sin(dLng / 2).let { it * it }
    return 12742 * Math.asin(Math.sqrt(a))
}

/** Zona correspondente a uma distância (a primeira cujo limite de km a cobre), ou null se for longe demais. */
fun Catalogo.zonaPara(km: Double): Zona? = zonas.filter { it.km > 0 }.sortedBy { it.km }.firstOrNull { km <= it.km }
