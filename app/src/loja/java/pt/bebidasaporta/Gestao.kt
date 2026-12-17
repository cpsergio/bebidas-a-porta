package pt.bebidasaporta

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

// ---------- dados da gestão ----------

data class ProdutoAdm(
    val id: String, val nome: String, val categoria: String, val preco: Double, val ativo: Boolean,
    val imagem: String = "", val icone: String = ""
)

data class ZonaAdm(val nome: String, val taxa: String, val tempo: String, val km: String)

data class DadosAdm(
    val produtos: List<ProdutoAdm>,
    val zonas: List<ZonaAdm>,
    val minimo: String,
    val gratis: String,
    val horario: String,
    val contacto: String,
    val aberto: Boolean,
    val lat: String,
    val lng: String
)

/** Número para mostrar num campo: 2.5 → "2,5", 3.0 → "3". */
fun numTxt(d: Double): String {
    if (d.isNaN()) return ""
    val t = if (d == Math.floor(d)) d.toLong().toString()
    else String.format(Locale.US, "%.4f", d).trimEnd('0').trimEnd('.')
    return t.replace('.', ',')
}

fun lerNum(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()

object Gestao {
    private fun ler(txt: String): DadosAdm {
        val r = JSONObject(txt)
        if (r.has("erro")) {
            val e = r.getString("erro")
            throw IOException(if (e == "codigo") "Código da loja errado." else e)
        }
        val o = if (r.has("dados")) r.getJSONObject("dados") else r
        val ps = o.getJSONArray("produtos")
        val zs = o.getJSONArray("zonas")
        val c = o.getJSONObject("config")
        val base = c.optJSONObject("base")
        return DadosAdm(
            produtos = (0 until ps.length()).map { i ->
                val p = ps.getJSONObject(i)
                ProdutoAdm(
                    p.getString("id"), p.optString("nome"), p.optString("categoria"), p.optDouble("preco", 0.0), p.optBoolean("ativo", true),
                    p.optString("imagem"), p.optString("icone")
                )
            },
            zonas = (0 until zs.length()).map { i ->
                val z = zs.getJSONObject(i)
                ZonaAdm(z.optString("nome"), numTxt(z.optDouble("taxa", 0.0)), z.optString("tempo"), numTxt(z.optDouble("km", 0.0)))
            },
            minimo = numTxt(c.optDouble("minimo", 0.0)),
            gratis = c.optDouble("gratis", 0.0).let { if (it >= 999999) "" else numTxt(it) },
            horario = c.optString("horario"),
            contacto = c.optString("contacto"),
            aberto = c.optBoolean("aberto", true),
            lat = base?.let { numTxt(it.optDouble("lat")) } ?: "",
            lng = base?.let { numTxt(it.optDouble("lng")) } ?: ""
        )
    }

    suspend fun carregar(token: String): DadosAdm = ler(Api.get("acao=admin&token=" + cod(token)))

    suspend fun enviar(token: String, o: JSONObject): DadosAdm = ler(Api.post(o.put("token", token)))
}

// ---------- separador Produtos ----------

@Composable
fun ProdutosEcra(token: String) {
    val scope = rememberCoroutineScope()
    var dados by remember { mutableStateOf<DadosAdm?>(null) }
    var erro by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    var editar by remember { mutableStateOf<ProdutoAdm?>(null) }
    var renomear by remember { mutableStateOf<String?>(null) }
    var apagarCat by remember { mutableStateOf<String?>(null) }

    fun carregar() {
        scope.launch {
            ocupado = true
            try { dados = Gestao.carregar(token); erro = null } catch (e: Exception) { erro = e.message ?: "Sem ligação." }
            ocupado = false
        }
    }

    fun acao(o: JSONObject) {
        scope.launch {
            ocupado = true
            try { dados = Gestao.enviar(token, o); erro = null } catch (e: Exception) { erro = e.message ?: "Sem ligação. Nada foi alterado." }
            ocupado = false
        }
    }

    LaunchedEffect(Unit) { carregar() }

    val d = dados
    val categorias = d?.produtos?.map { it.categoria }?.distinct() ?: emptyList()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Produtos", fontSize = 28.sp, fontWeight = FontWeight.Black)
                    Text("Toca num produto para o editar.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                }
                Button(onClick = { editar = ProdutoAdm("", "", categorias.firstOrNull() ?: "", 0.0, true) }, enabled = d != null) { Text("+ Novo") }
            }
            if (ocupado) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            if (erro != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(erro ?: "", color = Amarelo, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { carregar() }) { Text("Tentar de novo") }
                }
            }
        }
        if (d != null && d.produtos.isEmpty()) {
            item { Text("Ainda não há produtos. Toca em + Novo.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        d?.produtos?.groupBy { it.categoria }?.forEach { (cat, lista) ->
            item(key = "cat_$cat") {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 14.dp)) {
                    Text(cat.ifBlank { "Sem categoria" }, color = Amarelo, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { renomear = cat }) { Text("Renomear") }
                    TextButton(onClick = { apagarCat = cat }) { Text("Eliminar", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            items(lista, key = { "p_" + it.id }) { p ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth().clickable { editar = p }
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        ImagemProduto(p.imagem, p.icone, p.id.ifEmpty { p.nome }, p.categoria, 52.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.nome, fontWeight = FontWeight.SemiBold, color = if (p.ativo) Tinta else Mudo)
                            Text(
                                eur(p.preco) + if (p.ativo) "" else " · escondido",
                                fontWeight = FontWeight.Bold, color = if (p.ativo) Tinta else Mudo
                            )
                        }
                        Switch(
                            checked = p.ativo,
                            enabled = !ocupado,
                            onCheckedChange = { v -> acao(produtoJson(p.copy(ativo = v))) }
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(40.dp)) }
    }

    editar?.let { p ->
        DialogoProduto(
            p = p,
            categorias = categorias,
            onGuardar = { novo, foto, remover -> acao(produtoJson(novo, foto, remover)); editar = null },
            onApagar = { acao(JSONObject().put("acao", "apagarProduto").put("id", p.id)); editar = null },
            onFechar = { editar = null }
        )
    }

    renomear?.let { cat ->
        var novo by remember(cat) { mutableStateOf(cat) }
        AlertDialog(
            onDismissRequest = { renomear = null },
            title = { Text("Renomear categoria") },
            text = { Campo("Novo nome", novo) { novo = it } },
            confirmButton = {
                Button(enabled = novo.isNotBlank(), onClick = {
                    acao(JSONObject().put("acao", "categoria").put("de", cat).put("para", novo.trim())); renomear = null
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { renomear = null }) { Text("Cancelar") } }
        )
    }

    apagarCat?.let { cat ->
        val n = d?.produtos?.count { it.categoria == cat } ?: 0
        AlertDialog(
            onDismissRequest = { apagarCat = null },
            title = { Text("Eliminar \"$cat\"?") },
            text = { Text(if (n == 1) "Vai ser eliminado também 1 produto desta categoria." else "Vão ser eliminados também os $n produtos desta categoria. Não dá para desfazer.") },
            confirmButton = {
                Button(onClick = { acao(JSONObject().put("acao", "apagarCategoria").put("nome", cat)); apagarCat = null }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { apagarCat = null }) { Text("Cancelar") } }
        )
    }
}

private fun produtoJson(p: ProdutoAdm, fotoNova: String? = null, removerFoto: Boolean = false): JSONObject {
    val o = JSONObject().put("id", p.id).put("nome", p.nome).put("categoria", p.categoria).put("preco", p.preco)
        .put("ativo", p.ativo).put("icone", p.icone)
    if (fotoNova != null) o.put("imagemNova", fotoNova)
    if (removerFoto) o.put("removerImagem", true)
    return JSONObject().put("acao", "produto").put("produto", o)
}

/** Lê a fotografia escolhida, roda-a direita, reduz para 800 px e devolve (pré-visualização, JPEG em base64). */
private fun prepararFoto(ctx: Context, uri: Uri): Pair<Bitmap, String>? = runCatching {
    val opcoes = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opcoes) }
    var amostra = 1
    while (maxOf(opcoes.outWidth, opcoes.outHeight) / (amostra * 2) >= 800) amostra *= 2
    val bruto = ctx.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = amostra })
    } ?: return null
    val graus = ctx.contentResolver.openInputStream(uri)?.use {
        when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    } ?: 0f
    val escala = minOf(1f, 800f / maxOf(bruto.width, bruto.height))
    val m = Matrix().apply { postScale(escala, escala); postRotate(graus) }
    val bmp = Bitmap.createBitmap(bruto, 0, 0, bruto.width, bruto.height, m, true)
    val saida = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, 80, saida)
    bmp to Base64.encodeToString(saida.toByteArray(), Base64.NO_WRAP)
}.getOrNull()

@Composable
private fun DialogoProduto(
    p: ProdutoAdm,
    categorias: List<String>,
    onGuardar: (ProdutoAdm, String?, Boolean) -> Unit,
    onApagar: () -> Unit,
    onFechar: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val inicial = iconeDe(p.icone, p.id.ifEmpty { "novo" }, p.categoria)
    var forma by remember { mutableStateOf(inicial.first) }
    var cor by remember { mutableStateOf(inicial.second) }
    var iconeMudou by remember { mutableStateOf(false) }
    var fotoNova by remember { mutableStateOf<String?>(null) }
    var previa by remember { mutableStateOf<Bitmap?>(null) }
    var removerFoto by remember { mutableStateOf(false) }
    var aPreparar by remember { mutableStateOf(false) }
    val escolher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            aPreparar = true
            scope.launch {
                val r = withContext(Dispatchers.Default) { prepararFoto(ctx, uri) }
                if (r != null) { previa = r.first; fotoNova = r.second; removerFoto = false }
                aPreparar = false
            }
        }
    }
    val temFoto = previa != null || (p.imagem.isNotEmpty() && !removerFoto)
    var nome by remember { mutableStateOf(p.nome) }
    var cat by remember { mutableStateOf(p.categoria) }
    var preco by remember { mutableStateOf(if (p.id.isEmpty()) "" else numTxt(p.preco)) }
    var ativo by remember { mutableStateOf(p.ativo) }
    var confirmarApagar by remember { mutableStateOf(false) }
    val valor = lerNum(preco)
    val ok = nome.isNotBlank() && cat.isNotBlank() && valor != null && valor >= 0

    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text(if (p.id.isEmpty()) "Novo produto" else "Editar produto") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Campo("Nome (ex.: Gin 70 cl)", nome) { nome = it }
                Campo("Categoria", cat) { cat = it }
                if (categorias.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        categorias.forEach { c -> FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c) }) }
                    }
                }
                Campo("Preço (€)", preco, KeyboardType.Decimal) { preco = it }

                Text("Imagem", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val pv = previa
                    when {
                        pv != null -> Image(
                            pv.asImageBitmap(), null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(84.dp).clip(RoundedCornerShape(14.dp))
                        )
                        temFoto -> ImagemProduto(p.imagem, "", p.id, p.categoria, 84.dp)
                        else -> ImagemProduto("", "$forma|$cor", p.id.ifEmpty { "novo" }, cat, 84.dp)
                    }
                    Column(Modifier.padding(start = 12.dp)) {
                        OutlinedButton(onClick = { escolher.launch("image/*") }, enabled = !aPreparar) {
                            Text(if (aPreparar) "A preparar…" else if (temFoto) "Trocar fotografia" else "Escolher fotografia")
                        }
                        if (temFoto) TextButton(onClick = { previa = null; fotoNova = null; removerFoto = p.imagem.isNotEmpty() }) {
                            Text("Usar ícone em vez de foto", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (!temFoto) {
                    Text("Ícone", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FORMAS.forEach { f ->
                            FilterChip(selected = forma == f, onClick = { forma = f; iconeMudou = true }, label = { Text(NOMES_FORMAS[f] ?: f) })
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CORES_ICONE.forEach { c ->
                            Box(
                                Modifier.size(36.dp).clip(CircleShape).background(corHex(c))
                                    .border(3.dp, if (cor == c) Tinta else Color.Transparent, CircleShape)
                                    .clickable { cor = c; iconeMudou = true }
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Switch(checked = ativo, onCheckedChange = { ativo = it })
                    Text("  Visível para os clientes")
                }
                if (p.id.isNotEmpty()) {
                    TextButton(onClick = { if (confirmarApagar) onApagar() else confirmarApagar = true }, modifier = Modifier.padding(top = 8.dp)) {
                        Text(
                            if (confirmarApagar) "Toca outra vez para eliminar" else "Eliminar produto",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = ok, onClick = {
                val icone = if (iconeMudou || p.icone.isNotEmpty()) "$forma|$cor" else ""
                onGuardar(p.copy(nome = nome.trim(), categoria = cat.trim(), preco = valor ?: 0.0, ativo = ativo, icone = icone), fotoNova, removerFoto && fotoNova == null)
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onFechar) { Text("Cancelar") } }
    )
}

// ---------- separador Entregas ----------

@Composable
fun EntregasEcra(token: String) {
    val scope = rememberCoroutineScope()
    var carregado by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    var aviso by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    val zonas = remember { mutableStateListOf<ZonaAdm>() }
    var minimo by remember { mutableStateOf("") }
    var gratis by remember { mutableStateOf("") }
    var horario by remember { mutableStateOf("") }
    var contacto by remember { mutableStateOf("") }
    var aberto by remember { mutableStateOf(true) }
    var lat by remember { mutableStateOf("") }
    var lng by remember { mutableStateOf("") }

    fun aplicar(d: DadosAdm) {
        zonas.clear(); zonas.addAll(d.zonas)
        minimo = d.minimo; gratis = d.gratis; horario = d.horario; contacto = d.contacto
        aberto = d.aberto; lat = d.lat; lng = d.lng
        carregado = true
    }

    fun carregar() {
        scope.launch {
            ocupado = true
            try { aplicar(Gestao.carregar(token)); erro = null } catch (e: Exception) { erro = e.message ?: "Sem ligação." }
            ocupado = false
        }
    }

    fun enviar(o: JSONObject, ok: String) {
        scope.launch {
            ocupado = true; aviso = null
            try { aplicar(Gestao.enviar(token, o)); erro = null; aviso = ok } catch (e: Exception) { erro = e.message ?: "Sem ligação. Nada foi alterado." }
            ocupado = false
        }
    }

    LaunchedEffect(Unit) { carregar() }

    val zonasOk = zonas.isNotEmpty() && zonas.all { it.nome.isNotBlank() && (lerNum(it.taxa) ?: -1.0) >= 0 && (lerNum(it.km) ?: 0.0) > 0 }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Entregas", fontSize = 28.sp, fontWeight = FontWeight.Black)
            if (ocupado) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            if (erro != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(erro ?: "", color = Amarelo, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { carregar() }) { Text("Tentar de novo") }
                }
            }
            if (aviso != null) Text(aviso ?: "", color = Color(0xFF8BD39A), fontSize = 14.sp)
        }
        if (carregado) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = if (aberto) Color(0xFF1F3B2B) else Cartao)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (aberto) "Loja aberta" else "Loja fechada", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(
                                if (aberto) "Os clientes podem encomendar." else "Os clientes veem os produtos mas não encomendam.",
                                fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = aberto, enabled = !ocupado, onCheckedChange = { v ->
                            aberto = v
                            enviar(JSONObject().put("acao", "config").put("aberto", v), if (v) "Loja aberta." else "Loja fechada.")
                        })
                    }
                }
            }
            item {
                Seccao("Zonas e preços de entrega")
                Text(
                    "Cada zona vai até à distância indicada, medida em linha reta desde o ponto de partida. Ordena-as da mais perto para a mais longe.",
                    fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            itemsIndexed(zonas) { i, z ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(12.dp)) {
                        Campo("Nome da zona", z.nome) { zonas[i] = zonas[i].copy(nome = it) }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.weight(1f)) { Campo("Até (km)", z.km, KeyboardType.Decimal) { zonas[i] = zonas[i].copy(km = it) } }
                            Box(Modifier.weight(1f)) { Campo("Preço (€)", z.taxa, KeyboardType.Decimal) { zonas[i] = zonas[i].copy(taxa = it) } }
                        }
                        Campo("Tempo de entrega (ex.: 20–30 min)", z.tempo) { zonas[i] = zonas[i].copy(tempo = it) }
                        TextButton(onClick = { zonas.removeAt(i) }) { Text("Remover zona", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val ult = zonas.lastOrNull()
                        val km = (lerNum(ult?.km ?: "0") ?: 0.0) + 3
                        zonas.add(ZonaAdm("Zona ${zonas.size + 1}", "", "", numTxt(km)))
                    }) { Text("+ Adicionar zona") }
                    Button(enabled = zonasOk && !ocupado, onClick = {
                        val arr = JSONArray()
                        zonas.sortedBy { lerNum(it.km) ?: 0.0 }.forEach {
                            arr.put(JSONObject().put("nome", it.nome.trim()).put("taxa", it.taxa).put("tempo", it.tempo.trim()).put("km", it.km))
                        }
                        enviar(JSONObject().put("acao", "zonas").put("zonas", arr), "Zonas guardadas.")
                    }) { Text("Guardar zonas") }
                }
                if (!zonasOk) Text("Cada zona precisa de nome, preço e distância maior que zero.", color = Amarelo, fontSize = 13.sp)
            }
            item {
                Seccao("Encomendas")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { Campo("Pedido mínimo (€)", minimo, KeyboardType.Decimal) { minimo = it } }
                    Box(Modifier.weight(1f)) { Campo("Entrega grátis a partir de (€)", gratis, KeyboardType.Decimal) { gratis = it } }
                }
                Text("Deixa \"entrega grátis\" vazio para nunca ser grátis.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Campo("Horário (ex.: 21h–5h)", horario) { horario = it }
                Campo("Contacto mostrado aos clientes", contacto, KeyboardType.Phone) { contacto = it }

                Seccao("Ponto de partida das entregas")
                Text("Coordenadas de onde saem as entregas. Caldas das Taipas: 41,4867 e -8,3424.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { Campo("Latitude", lat, KeyboardType.Text) { lat = it } }
                    Box(Modifier.weight(1f)) { Campo("Longitude", lng, KeyboardType.Text) { lng = it } }
                }
                val numerosOk = lerNum(minimo) != null && (gratis.isBlank() || lerNum(gratis) != null) &&
                    lerNum(lat) != null && lerNum(lng) != null
                Button(
                    enabled = numerosOk && !ocupado,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(52.dp),
                    onClick = {
                        enviar(
                            JSONObject().put("acao", "config")
                                .put("minimo", minimo).put("gratis", if (gratis.isBlank()) "999999" else gratis)
                                .put("horario", horario.trim()).put("contacto", contacto.trim())
                                .put("lat", lat).put("lng", lng),
                            "Definições guardadas."
                        )
                    }
                ) { Text("Guardar definições") }
                if (!numerosOk) Text("Verifica os números (usa vírgula ou ponto nas casas decimais).", color = Amarelo, fontSize = 13.sp)
                Spacer(Modifier.height(40.dp))
            }
        }
    }
}
