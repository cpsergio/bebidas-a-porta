package pt.bebidasaporta

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            Tema {
                Box(Modifier.fillMaxSize().background(Fundo).safeDrawingPadding()) { AppCliente() }
            }
        }
    }
}

private val PAGAMENTOS = listOf(
    "MB WAY" to "Pagas no telemóvel quando chegarmos",
    "Multibanco (TPA)" to "Cartão no terminal do estafeta",
    "Dinheiro" to "Leva trocos se possível"
)
private val Verde = Color(0xFF5FD18B)
private val Linha2 = Color(0xFF33293F)

private fun subtotal(c: Catalogo, m: Map<String, Int>) = c.produtos.sumOf { (m[it.id] ?: 0) * it.preco }
private fun artigos(m: Map<String, Int>) = m.values.sum()
private fun kmTxt(km: Double) = String.format(java.util.Locale("pt", "PT"), "%.1f km", km)

private fun tirar(m: SnapshotStateMap<String, Int>, id: String) {
    val q = (m[id] ?: 0) - 1
    if (q <= 0) m.remove(id) else m[id] = q
}

/** "22h–7h" → "das 22h às 7h" */
private fun horarioFrase(h: String): String {
    val p = h.split(Regex("\\s*[–-]\\s*"))
    return if (p.size == 2 && p.all { it.isNotBlank() }) "das ${p[0]} às ${p[1]}" else h
}

/** Onde entregar: coordenadas, distância e zona (calculada pela distância). */
data class Destino(val ponto: Ponto, val km: Double, val zona: Zona?, val porGps: Boolean, val moradaUsada: String)

@Composable
fun AppCliente() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("cliente", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var catalogo by remember { mutableStateOf<Catalogo?>(null) }
    var aviso by remember { mutableStateOf<String?>(null) }
    val carrinho = remember { mutableStateMapOf<String, Int>() }
    var passo by remember { mutableStateOf(0) } // 0 loja, 1 carrinho, 2 entrega, 3 pagamento, 4 feito
    var maior by remember { mutableStateOf(prefs.getBoolean("maior18", false)) }
    var numero by remember { mutableStateOf("") }
    var total by remember { mutableStateOf(0.0) }
    var pedirApagar by remember { mutableStateOf(false) }
    if (pedirApagar) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pedirApagar = false },
            title = { Text("Apagar os teus dados?") },
            text = { Text("Apagamos o nome, telemóvel, morada e carrinho guardados neste telemóvel.") },
            confirmButton = {
                TextButton(onClick = {
                    prefs.edit().remove("nome").remove("tel").remove("morada").remove("porta").remove("pag").apply()
                    carrinho.clear(); pedirApagar = false
                }) { Text("Apagar") }
            },
            dismissButton = { TextButton(onClick = { pedirApagar = false }) { Text("Cancelar") } }
        )
    }

    fun carregar() {
        scope.launch {
            aviso = null
            catalogo = try {
                val t = Api.get("acao=catalogo")
                val c = Catalogo.parse(t)
                prefs.edit().putString("catalogo", t).apply()
                c
            } catch (e: Exception) {
                aviso = "Sem ligação ao servidor. A mostrar o último catálogo."
                prefs.getString("catalogo", null)?.let { runCatching { Catalogo.parse(it) }.getOrNull() } ?: Catalogo.exemplo()
            }
        }
    }

    LaunchedEffect(Unit) { carregar() }
    BackHandler(enabled = passo in 1..3) { passo -= 1 }
    BackHandler(enabled = passo == 4) { passo = 0 }

    if (!maior) {
        PortaoIdade { prefs.edit().putBoolean("maior18", true).apply(); maior = true }
        return
    }

    val c = catalogo
    when {
        c == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        passo == 0 -> Loja(c, carrinho, aviso, onRecarregar = { carregar() }, onApagar = { pedirApagar = true }) { passo = 1 }
        passo == 4 -> Feito(numero, total, c.contacto) { passo = 0 }
        else -> Encomenda(c, carrinho, prefs, passo, irPara = { passo = it }) { n, t ->
            numero = n; total = t; carrinho.clear(); passo = 4
        }
    }
}

// ---------- confirmação de idade ----------

@Composable
private fun PortaoIdade(onSim: () -> Unit) {
    var recusou by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(88.dp).background(Coral, RoundedCornerShape(22.dp)), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.simbolo), null, Modifier.size(78.dp))
        }
        Text(
            if (recusou) "Lamentamos" else "Tens 18 anos ou mais?",
            fontSize = 28.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 20.dp, bottom = 10.dp)
        )
        Text(
            if (recusou) "Só podemos vender bebidas alcoólicas a maiores de 18 anos."
            else "Vendemos bebidas alcoólicas apenas a maiores de 18 anos. Pedimos o documento de identificação na entrega.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
        )
        if (!recusou) {
            Button(onClick = onSim, modifier = Modifier.fillMaxWidth().padding(top = 24.dp).height(54.dp)) {
                Text("Sim, tenho 18 ou mais", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(onClick = { recusou = true }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(54.dp)) { Text("Não") }
        }
    }
}

// ---------- loja ----------

@Composable
private fun Loja(
    c: Catalogo,
    carrinho: SnapshotStateMap<String, Int>,
    aviso: String?,
    onRecarregar: () -> Unit,
    onApagar: () -> Unit,
    onVer: () -> Unit
) {
    val cats = remember(c) { listOf("Todos") + c.produtos.map { it.categoria }.distinct() }
    var cat by remember { mutableStateOf("Todos") }
    var busca by remember { mutableStateOf("") }
    val lista = c.produtos.filter {
        (cat == "Todos" || it.categoria == cat) && (it.nome + " " + it.categoria).contains(busca.trim(), ignoreCase = true)
    }
    val n = artigos(carrinho)
    val sub = subtotal(c, carrinho)

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = if (n > 0) 100.dp else 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).background(Coral, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                        Image(painterResource(R.drawable.simbolo), null, Modifier.size(38.dp))
                    }
                    Text("Já Aí", fontSize = 26.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(start = 10.dp).weight(1f))
                    Row(
                        Modifier.background(Cartao, RoundedCornerShape(99.dp)).padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(8.dp).background(if (c.aberto) Verde else Coral, CircleShape))
                        Text(if (c.aberto) "  Aberto" else "  Fechado", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            item {
                Column(Modifier.fillMaxWidth().background(Coral, RoundedCornerShape(22.dp)).padding(20.dp)) {
                    Text("Bebidas geladas?", color = Escuro, fontSize = 28.sp, fontWeight = FontWeight.Black)
                    Text("Já aí.", color = Escuro, fontSize = 28.sp, fontWeight = FontWeight.Black)
                    Text(
                        "Escolhe as bebidas, diz-nos onde estás e vês logo quanto custa a entrega. Pagas só quando chegarmos.",
                        color = Escuro, modifier = Modifier.padding(top = 8.dp)
                    )
                    Text(
                        "Estamos abertos apenas em horário noturno, ${horarioFrase(c.horario)}.",
                        color = Escuro, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp)
                    )
                    if (!c.aberto) {
                        Text(
                            "Estamos fechados de momento. Podes ver os produtos, mas não enviar encomendas.",
                            color = Amarelo, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 10.dp).background(Escuro, RoundedCornerShape(12.dp)).padding(10.dp)
                        )
                    }
                }
            }
            if (aviso != null) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(aviso, color = Amarelo, modifier = Modifier.weight(1f), fontSize = 14.sp)
                        TextButton(onClick = onRecarregar) { Text("Tentar de novo") }
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = busca, onValueChange = { busca = it }, singleLine = true,
                    placeholder = { Text("Procurar gin, cerveja, gelo…") },
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    cats.forEach { k -> FilterChip(selected = cat == k, onClick = { cat = k }, label = { Text(k) }) }
                }
            }
            if (lista.isEmpty()) {
                item { Text("Não encontrámos nada. Experimenta outra palavra.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp)) }
            }
            items(lista, key = { it.id }) { p ->
                Card(colors = CardDefaults.cardColors(containerColor = Cartao)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        ImagemProduto(p.imagem, p.icone, p.id, p.categoria, 76.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.categoria, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            Text(p.nome, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            Text(eur(p.preco), fontWeight = FontWeight.Black, fontSize = 18.sp, modifier = Modifier.padding(top = 2.dp))
                        }
                        Quantidade(carrinho[p.id] ?: 0, { carrinho[p.id] = minOf(99, (carrinho[p.id] ?: 0) + 1) }, { tirar(carrinho, p.id) })
                    }
                }
            }
            item {
                Text(
                    "Proibida a venda de bebidas alcoólicas a menores de 18 anos e a pessoas visivelmente embriagadas. Seja responsável.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                Text(
                    "Sergio Emanuel Lobo Neto Ferreira (Já Aí) · NIF 261041762 · São Estêvão de Briteiros, Guimarães · geral@jaai.pt · Preços com IVA incluído",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                TextButton(onClick = onApagar, modifier = Modifier.fillMaxWidth()) { Text("Apagar os meus dados deste aparelho", fontSize = 13.sp) }
            }
        }
        if (n > 0) {
            Row(
                Modifier.align(Alignment.BottomCenter).padding(12.dp).fillMaxWidth()
                    .background(Coral, RoundedCornerShape(18.dp)).clickable(onClick = onVer).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(32.dp).background(Escuro, CircleShape), contentAlignment = Alignment.Center) {
                    Text("$n", color = Coral, fontWeight = FontWeight.Black)
                }
                Text("Ver carrinho", color = Escuro, fontWeight = FontWeight.Black, fontSize = 17.sp, modifier = Modifier.padding(start = 12.dp).weight(1f))
                Text(eur(sub), color = Escuro, fontWeight = FontWeight.Black, fontSize = 17.sp)
            }
        }
    }
}

// ---------- encomenda em 3 passos ----------

@Composable
private fun Encomenda(
    c: Catalogo,
    carrinho: SnapshotStateMap<String, Int>,
    prefs: SharedPreferences,
    passo: Int,
    irPara: (Int) -> Unit,
    onFeito: (String, Double) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var nome by remember { mutableStateOf(prefs.getString("nome", "") ?: "") }
    var tel by remember { mutableStateOf(prefs.getString("tel", "") ?: "") }
    var morada by remember { mutableStateOf(prefs.getString("morada", "") ?: "") }
    var porta by remember { mutableStateOf(prefs.getString("porta", "") ?: "") }
    var obs by remember { mutableStateOf("") }
    var pag by remember { mutableStateOf(prefs.getString("pag", PAGAMENTOS[0].first) ?: PAGAMENTOS[0].first) }
    var maior by remember { mutableStateOf(false) }
    var maiorEm by remember { mutableStateOf("") }
    var nif by remember { mutableStateOf("") }
    var destino by remember { mutableStateOf<Destino?>(null) }
    var infoLocal by remember { mutableStateOf<Pair<String, Boolean>?>(null) } // texto, correu bem?
    var aLocalizar by remember { mutableStateOf(false) }
    var gpsPedido by remember { mutableStateOf(false) }
    var aEnviar by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    var pid by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(carrinho.toMap()) { pid = null }

    val itens = c.produtos.filter { (carrinho[it.id] ?: 0) > 0 }
    val sub = subtotal(c, carrinho)
    val z = destino?.zona
    val taxa = if (itens.isEmpty() || z == null || sub >= c.gratis) 0.0 else z.taxa
    val total = sub + taxa
    val falta = c.minimo - sub
    val temGratis = c.gratis > 0.0 && c.gratis < 999999.0
    val chaveMorada = "$morada|$porta"

    fun definir(p: Ponto, porGps: Boolean) {
        val km = distanciaKm(c.baseLat, c.baseLng, p.lat, p.lng)
        val zona = c.zonaPara(km)
        destino = Destino(p, km, zona, porGps, if (porGps) "" else chaveMorada)
        val quem = if (porGps) "Estás a" else "A morada fica a"
        infoLocal = if (zona != null) {
            val ent = if (sub >= c.gratis) "grátis" else eur(zona.taxa)
            "$quem ${kmTxt(km)}. Entrega $ent · chega em ${zona.tempo}." to true
        } else "$quem ${kmTxt(km)}. Lamentamos, ainda não entregamos tão longe." to false
    }

    fun usarGps() {
        scope.launch {
            aLocalizar = true
            infoLocal = "A obter a localização…" to true
            val p = Local.obter(ctx)
            if (p == null) {
                infoLocal = "Não foi possível obter a localização. Escreve a morada: calculamos a entrega a partir dela." to false
            } else {
                definir(p, true)
                val m = Local.morada(ctx, p)
                if (m != null) {
                    if (m.rua.isNotBlank()) morada = m.rua
                    if (m.porta.isNotBlank() && porta.isBlank()) porta = m.porta
                }
                if (m == null || m.incompleta) {
                    infoLocal = ((infoLocal?.first ?: "") + " Não conseguimos identificar a rua: escreve-a.") to (destino?.zona != null)
                }
            }
            aLocalizar = false
        }
    }

    val pedirPermissao = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) usarGps()
        else infoLocal = "Não autorizaste a localização. Escreve a morada: calculamos a entrega a partir dela." to false
    }

    fun pedirGps() {
        val tem = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (tem) usarGps() else pedirPermissao.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    // ao entrar no passo "Entrega" pela primeira vez, pede logo a localização
    LaunchedEffect(passo) { if (passo == 2 && destino == null && !gpsPedido) { gpsPedido = true; pedirGps() } }

    fun continuarEntrega() {
        scope.launch {
            val d = destino
            if (d == null || (!d.porGps && d.moradaUsada != chaveMorada)) {
                aLocalizar = true
                infoLocal = "A calcular a entrega…" to true
                val p = Local.procurar(ctx, morada.trim())
                aLocalizar = false
                if (p == null) {
                    infoLocal = "Não conseguimos encontrar esta morada. Confirma a rua e a localidade, ou usa a localização." to false
                    return@launch
                }
                definir(p, false)
            }
            if (destino?.zona != null) irPara(3)
        }
    }

    fun enviar() {
        val d = destino ?: return
        val zz = d.zona ?: return
        scope.launch {
            aEnviar = true
            erro = null
            try {
                val arr = JSONArray()
                itens.forEach { arr.put(JSONObject().put("id", it.id).put("qtd", carrinho[it.id] ?: 0)) }
                val id = pid ?: UUID.randomUUID().toString().also { pid = it }
                val o = JSONObject()
                    .put("acao", "nova").put("itens", arr).put("zona", zz.nome)
                    .put("lat", d.ponto.lat).put("lng", d.ponto.lng)
                    .put("nome", nome.trim()).put("telemovel", tel.trim())
                    .put("morada", morada.trim().replace(Regex("\\s*\\n\\s*"), ", ") + ", " + porta.trim())
                    .put("pagamento", pag).put("obs", obs.trim())
                    .put("maior18", maior).put("maior18Em", maiorEm).put("pid", id)
                val nifLimpo = nif.filter { it.isDigit() }
                if (nifLimpo.isNotEmpty()) o.put("nif", nifLimpo)
                val r = try {
                    JSONObject(Api.post(o))
                } catch (e: Exception) {
                    // a resposta não chegou: pergunta ao servidor se a encomenda ficou registada
                    var achou: JSONObject? = null
                    for (i in 0 until 6) {
                        delay(3000)
                        val q = runCatching { JSONObject(Api.get("acao=pedido&pid=" + cod(id))) }.getOrNull()
                        if (q != null && q.optBoolean("ok") && q.has("numero")) { achou = q; break }
                    }
                    achou ?: throw e
                }
                if (r.optBoolean("ok")) {
                    prefs.edit().putString("nome", nome.trim()).putString("tel", tel.trim())
                        .putString("morada", morada.trim()).putString("porta", porta.trim()).putString("pag", pag).apply()
                    pid = null
                    onFeito(r.getString("numero"), r.optDouble("total", total))
                } else {
                    erro = r.optString("erro", "Não foi possível enviar a encomenda.")
                }
            } catch (e: Exception) {
                erro = "Não recebemos confirmação. Toca em Confirmar outra vez: se a encomenda já tiver entrado, não fica repetida. Dúvidas? ${c.contacto}"
            } finally {
                aEnviar = false
            }
        }
    }

    // estado do botão principal
    val dadosOk = nome.isNotBlank() && tel.isNotBlank() && morada.isNotBlank() && porta.isNotBlank()
    val nifDigitos = nif.filter { it.isDigit() }
    val nifMau = nifDigitos.isNotEmpty() && !nifValido(nifDigitos)
    val foraDaArea = destino != null && destino?.zona == null && (destino?.porGps == true || destino?.moradaUsada == chaveMorada)
    val podeAvancar: Boolean
    val textoBotao: String
    val nota: String?
    when (passo) {
        1 -> {
            podeAvancar = itens.isNotEmpty() && falta <= 0
            textoBotao = if (itens.isEmpty()) "Continuar" else "Continuar · ${eur(sub)}"
            nota = if (itens.isNotEmpty() && falta > 0) "Pedido mínimo de ${eur(c.minimo)}. Faltam ${eur(falta)}." else null
        }
        2 -> {
            podeAvancar = dadosOk && !aLocalizar && !foraDaArea && !nifMau
            textoBotao = if (aLocalizar) "A calcular a entrega…" else if (z != null) "Continuar · entrega ${if (taxa > 0) eur(taxa) else "grátis"}" else "Continuar"
            nota = if (foraDaArea) "A morada fica fora da nossa área de entrega." else if (!dadosOk) "Preenche nome, telemóvel, morada e n.º da porta."
                else if (nifMau) "O NIF não parece válido (9 dígitos). Podes deixá-lo em branco." else null
        }
        else -> {
            podeAvancar = c.aberto && maior && !aEnviar && z != null
            textoBotao = if (aEnviar) "A enviar…" else "Encomenda com obrigação de pagar · ${eur(total)}"
            nota = if (!c.aberto) "A loja está fechada de momento." else if (!maior) "Confirma que tens 18 anos ou mais." else null
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { irPara(passo - 1) }) { Text(if (passo == 1) "‹ Produtos" else "‹ Voltar") }
            Spacer(Modifier.weight(1f))
            for (n in 1..3) {
                Box(
                    Modifier.padding(horizontal = 3.dp).size(26.dp).background(
                        when { n < passo -> Verde; n == passo -> Coral; else -> Cartao }, CircleShape
                    ),
                    contentAlignment = Alignment.Center
                ) { Text(if (n < passo) "✓" else "$n", color = if (n <= passo) Escuro else Mudo, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
            Text(listOf("Carrinho", "Entrega", "Pagamento")[passo - 1], color = Mudo, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp, end = 8.dp))
        }
        if (aLocalizar) LinearProgressIndicator(Modifier.fillMaxWidth())

        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (passo) {
                1 -> {
                    item { Text("O teu carrinho", fontSize = 26.sp, fontWeight = FontWeight.Black) }
                    if (itens.isEmpty()) item { Text("O carrinho está vazio.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(itens, key = { it.id }) { p ->
                        val q = carrinho[p.id] ?: 0
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            ImagemProduto(p.imagem, p.icone, p.id, p.categoria, 48.dp)
                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(p.nome)
                                Text(eur(p.preco * q), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                            }
                            Quantidade(q, { carrinho[p.id] = minOf(99, q + 1) }, { tirar(carrinho, p.id) })
                        }
                    }
                    if (itens.isNotEmpty() && temGratis) item {
                        Column(Modifier.fillMaxWidth().background(Cartao, RoundedCornerShape(14.dp)).padding(14.dp)) {
                            Text(
                                if (sub >= c.gratis) "Entrega grátis!" else "Faltam ${eur(c.gratis - sub)} para a entrega ser grátis",
                                color = if (sub >= c.gratis) Verde else Tinta, fontSize = 14.sp
                            )
                            LinearProgressIndicator(
                                progress = { (sub / c.gratis).toFloat().coerceIn(0f, 1f) },
                                color = Amarelo, trackColor = Linha2,
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(8.dp)
                            )
                        }
                    }
                }
                2 -> {
                    item { Text("Onde entregamos?", fontSize = 26.sp, fontWeight = FontWeight.Black) }
                    item {
                        Button(onClick = { pedirGps() }, enabled = !aLocalizar, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                            Text(if (destino?.porGps == true) "Atualizar a localização" else "Usar a minha localização", fontWeight = FontWeight.Bold)
                        }
                        Text(
                            "O preço da entrega é calculado pela distância. Usa a localização ou escreve a morada.",
                            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp)
                        )
                        val info = infoLocal
                        if (info != null) {
                            Text(
                                info.first, fontSize = 14.sp,
                                modifier = Modifier.padding(top = 8.dp).fillMaxWidth()
                                    .border(1.5.dp, if (info.second) Verde else Coral, RoundedCornerShape(14.dp))
                                    .background(Cartao, RoundedCornerShape(14.dp)).padding(12.dp)
                            )
                        }
                    }
                    item {
                        Campo("Nome", nome) { nome = it }
                        Campo("Telemóvel", tel, KeyboardType.Phone) { tel = it }
                        Campo("Rua e localidade", morada, linhas = 2) { morada = it }
                        Campo("N.º da porta e andar", porta) { porta = it }
                        Campo("Indicações para o estafeta (opcional)", obs) { obs = it }
                        Campo("NIF para a fatura (opcional)", nif, KeyboardType.Number) { nif = it.take(11) }
                    }
                }
                else -> {
                    item { Text("Pagamento à porta", fontSize = 26.sp, fontWeight = FontWeight.Black) }
                    items(PAGAMENTOS) { (op, desc) ->
                        Row(
                            Modifier.fillMaxWidth()
                                .border(1.5.dp, if (pag == op) Coral else Linha2, RoundedCornerShape(14.dp))
                                .background(if (pag == op) Color(0xFF2A1A24) else Cartao, RoundedCornerShape(14.dp))
                                .clickable { pag = op }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(20.dp).border(if (pag == op) 6.dp else 2.dp, if (pag == op) Coral else Mudo, CircleShape))
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(op)
                                Text(desc, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    item {
                        Seccao("Resumo")
                        Linha("Produtos (${artigos(carrinho)})", eur(sub))
                        Linha("Entrega" + (destino?.let { " · " + kmTxt(it.km) } ?: ""), if (taxa > 0) eur(taxa) else "Grátis")
                        Linha("Total", eur(total), grande = true)
                        Text("Preços finais com IVA incluído. Pagas na entrega.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                        val marcar = { v: Boolean ->
                            maior = v
                            maiorEm = if (v) java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss", java.util.Locale("pt", "PT")).format(java.util.Date()) else ""
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(top = 12.dp).background(Cartao, RoundedCornerShape(14.dp)).clickable { marcar(!maior) }.padding(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = maior, onCheckedChange = { marcar(it) })
                            Text("Tenho 18 anos ou mais e mostro o documento de identificação na entrega.")
                        }
                        Vendedor()
                    }
                }
            }
        }

        Column(Modifier.fillMaxWidth().background(Color(0xFF1A1322)).padding(16.dp)) {
            if (nota != null) Text(nota, color = Amarelo, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
            val e = erro
            if (passo == 3 && e != null) Text(e, color = MaterialTheme.colorScheme.error, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
            Button(
                onClick = {
                    when (passo) {
                        1 -> irPara(2)
                        2 -> continuarEntrega()
                        else -> enviar()
                    }
                },
                enabled = podeAvancar,
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) { Text(textoBotao, fontSize = 17.sp, fontWeight = FontWeight.Black) }
        }
    }
}

// ---------- identificação do vendedor (obrigatória antes de encomendar) ----------

private const val SITE = "https://jaai.pt"

@Composable
private fun Vendedor() {
    val ctx = LocalContext.current
    fun abrir(url: String) = runCatching {
        ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
    }
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp).border(1.dp, Linha2, RoundedCornerShape(14.dp))
            .background(Cartao, RoundedCornerShape(14.dp)).padding(12.dp)
    ) {
        Text(
            "Vendedor: Sergio Emanuel Lobo Neto Ferreira (Já Aí) · NIF 261041762 · São Estêvão de Briteiros, Guimarães · geral@jaai.pt",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { abrir("$SITE/termos.html") }) { Text("Termos de venda", fontSize = 13.sp) }
            TextButton(onClick = { abrir("$SITE/privacidade.html") }) { Text("Privacidade", fontSize = 13.sp) }
            TextButton(onClick = { abrir("https://www.livroreclamacoes.pt/Inicio/") }) { Text("Reclamações", fontSize = 13.sp) }
        }
    }
}

private fun nifValido(n: String): Boolean {
    if (n.length != 9 || !n.all { it.isDigit() }) return false
    var s = 0
    for (i in 0 until 8) s += (n[i] - '0') * (9 - i)
    val r = s % 11
    return (if (r < 2) 0 else 11 - r) == n[8] - '0'
}

// ---------- encomenda recebida ----------

@Composable
private fun Feito(numero: String, total: Double, contacto: String, onVoltar: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(76.dp).background(Verde, CircleShape), contentAlignment = Alignment.Center) {
            Text("✓", color = Escuro, fontSize = 38.sp, fontWeight = FontWeight.Black)
        }
        Text("Encomenda recebida", fontSize = 26.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 16.dp))
        Text("N.º $numero", fontSize = 42.sp, fontWeight = FontWeight.Black, color = Amarelo, modifier = Modifier.padding(vertical = 10.dp))
        Text("Total a pagar na entrega: ${eur(total)}", fontSize = 18.sp)
        Text(
            "Vamos ligar-te para confirmar. Dúvidas? Liga $contacto.",
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp)
        )
        Button(onClick = onVoltar, modifier = Modifier.padding(top = 28.dp).height(52.dp)) { Text("Fazer nova encomenda") }
    }
}
