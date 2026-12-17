package pt.bebidasaporta

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.painterResource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Tema { AppCliente() } }
    }
}

private val PAGAMENTOS = listOf("MB WAY", "Multibanco (TPA)", "Dinheiro")

private fun subtotal(c: Catalogo, m: Map<String, Int>) = c.produtos.sumOf { (m[it.id] ?: 0) * it.preco }

private fun tirar(m: SnapshotStateMap<String, Int>, id: String) {
    val q = (m[id] ?: 0) - 1
    if (q <= 0) m.remove(id) else m[id] = q
}

@Composable
fun AppCliente() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("cliente", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var catalogo by remember { mutableStateOf<Catalogo?>(null) }
    var aviso by remember { mutableStateOf<String?>(null) }
    val carrinho = remember { mutableStateMapOf<String, Int>() }
    var ecra by remember { mutableStateOf("loja") }
    var numero by remember { mutableStateOf("") }
    var total by remember { mutableStateOf(0.0) }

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
                prefs.getString("catalogo", null)?.let { runCatching { Catalogo.parse(it) }.getOrNull() }
                    ?: Catalogo.exemplo()
            }
        }
    }

    LaunchedEffect(Unit) { carregar() }
    BackHandler(enabled = ecra != "loja") { ecra = "loja" }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val c = catalogo
        when {
            c == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            ecra == "feito" -> Feito(numero, total, c.contacto) { ecra = "loja" }
            ecra == "checkout" -> Checkout(c, carrinho, prefs, onVoltar = { ecra = "loja" }) { n, t ->
                numero = n; total = t; carrinho.clear(); ecra = "feito"
            }
            else -> Loja(c, carrinho, aviso, onRecarregar = { carregar() }) { ecra = "checkout" }
        }
    }
}

@Composable
private fun Loja(
    c: Catalogo,
    carrinho: SnapshotStateMap<String, Int>,
    aviso: String?,
    onRecarregar: () -> Unit,
    onVer: () -> Unit
) {
    val cats = remember(c) { listOf("Todos") + c.produtos.map { it.categoria }.distinct() }
    var cat by remember { mutableStateOf("Todos") }
    val lista = c.produtos.filter { cat == "Todos" || it.categoria == cat }
    val artigos = carrinho.values.sum()
    val sub = subtotal(c, carrinho)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (artigos > 0) {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (artigos == 1) "1 artigo" else "$artigos artigos", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(eur(sub), fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        }
                        Button(onClick = onVer, modifier = Modifier.height(52.dp)) { Text("Ver encomenda") }
                    }
                }
            }
        }
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = pad.calculateTopPadding() + 16.dp, bottom = pad.calculateBottomPadding() + 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column(
                    Modifier.fillMaxWidth()
                        .background(Coral, RoundedCornerShape(20.dp))
                        .padding(20.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(R.drawable.simbolo), null, Modifier.size(44.dp))
                        Text("Já Aí", color = Escuro, fontSize = 34.sp, fontWeight = FontWeight.Black)
                    }
                    Text(
                        if (c.horario.isNotBlank()) "Entregas noturnas · ${c.horario}" else "Entregas noturnas",
                        color = Escuro, fontSize = 16.sp
                    )
                    if (!c.aberto) {
                        Spacer(Modifier.height(8.dp))
                        Text("Estamos fechados de momento. Podes ver os produtos, mas não enviar encomendas.", color = Escuro, fontWeight = FontWeight.SemiBold)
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
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    cats.forEach { k -> FilterChip(selected = cat == k, onClick = { cat = k }, label = { Text(k) }) }
                }
            }
            items(lista, key = { it.id }) { p ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        ImagemProduto(p.imagem, p.icone, p.id, p.categoria, 72.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.nome, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            Text(p.categoria, color = Amarelo, fontSize = 13.sp)
                            Text(eur(p.preco), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        }
                        Quantidade(carrinho[p.id] ?: 0, { carrinho[p.id] = (carrinho[p.id] ?: 0) + 1 }, { tirar(carrinho, p.id) })
                    }
                }
            }
            item {
                Text(
                    "Venda de bebidas alcoólicas proibida a menores de 18 anos.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun Checkout(
    c: Catalogo,
    carrinho: SnapshotStateMap<String, Int>,
    prefs: SharedPreferences,
    onVoltar: () -> Unit,
    onFeito: (String, Double) -> Unit
) {
    val scope = rememberCoroutineScope()
    var zona by remember { mutableIntStateOf(prefs.getInt("zona", 0).coerceIn(0, (c.zonas.size - 1).coerceAtLeast(0))) }
    var nome by remember { mutableStateOf(prefs.getString("nome", "") ?: "") }
    var tel by remember { mutableStateOf(prefs.getString("tel", "") ?: "") }
    var morada by remember { mutableStateOf(prefs.getString("morada", "") ?: "") }
    var obs by remember { mutableStateOf("") }
    var pag by remember { mutableStateOf(prefs.getString("pag", PAGAMENTOS[0]) ?: PAGAMENTOS[0]) }
    var maior by remember { mutableStateOf(false) }
    var aEnviar by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    var pid by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(carrinho.toMap()) { pid = null } // carrinho mudou: é uma encomenda nova

    val itens = c.produtos.filter { (carrinho[it.id] ?: 0) > 0 }
    val sub = subtotal(c, carrinho)
    val z = c.zonas.getOrNull(zona)
    val taxa = if (itens.isEmpty() || z == null || sub >= c.gratis) 0.0 else z.taxa
    val total = sub + taxa
    val falta = c.minimo - sub
    val pode = c.aberto && itens.isNotEmpty() && falta <= 0.0 && z != null && maior &&
        nome.isNotBlank() && tel.isNotBlank() && morada.isNotBlank() && !aEnviar

    fun enviar() {
        val zz = z ?: return
        scope.launch {
            aEnviar = true
            erro = null
            try {
                val arr = JSONArray()
                itens.forEach { arr.put(JSONObject().put("id", it.id).put("qtd", carrinho[it.id] ?: 0)) }
                val o = JSONObject()
                    .put("acao", "nova").put("itens", arr).put("zona", zz.nome)
                    .put("nome", nome.trim()).put("telemovel", tel.trim()).put("morada", morada.trim())
                    .put("pagamento", pag).put("obs", obs.trim()).put("maior18", true)
                val id = pid ?: UUID.randomUUID().toString().also { pid = it }
                o.put("pid", id)
                val r = try {
                    JSONObject(Api.post(o))
                } catch (e: Exception) {
                    // a resposta não chegou: pergunta ao servidor se a encomenda ficou registada
                    var achou: JSONObject? = null
                    for (i in 0 until 6) {
                        delay(3000)
                        val c = runCatching { JSONObject(Api.get("acao=pedido&pid=" + cod(id))) }.getOrNull()
                        if (c != null && c.optBoolean("ok") && c.has("numero")) { achou = c; break }
                    }
                    achou ?: throw e
                }
                if (r.optBoolean("ok")) {
                    prefs.edit().putString("nome", nome.trim()).putString("tel", tel.trim())
                        .putString("morada", morada.trim()).putString("pag", pag).putInt("zona", zona).apply()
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

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item {
            TextButton(onClick = onVoltar) { Text("‹ Voltar aos produtos") }
            Text("A tua encomenda", fontSize = 28.sp, fontWeight = FontWeight.Black)
            if (itens.isEmpty()) Text("Ainda não escolheste produtos.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(itens, key = { it.id }) { p ->
            val q = carrinho[p.id] ?: 0
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(p.nome)
                    Text(eur(p.preco * q), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                }
                Quantidade(q, { carrinho[p.id] = q + 1 }, { tirar(carrinho, p.id) })
            }
        }
        item { Seccao("Zona de entrega") }
        itemsIndexed(c.zonas) { i, zz ->
            Row(
                Modifier.fillMaxWidth().selectable(selected = zona == i, onClick = { zona = i }).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = zona == i, onClick = { zona = i })
                Column {
                    Text(zz.nome)
                    Text("${eur(zz.taxa)} · ${zz.tempo}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
            }
        }
        item {
            Seccao("Os teus dados")
            Campo("Nome", nome) { nome = it }
            Campo("Telemóvel", tel, KeyboardType.Phone) { tel = it }
            Campo("Morada completa", morada, linhas = 2) { morada = it }
            Campo("Observações (opcional)", obs) { obs = it }
            Seccao("Pagamento na entrega")
        }
        items(PAGAMENTOS) { o ->
            Row(
                Modifier.fillMaxWidth().selectable(selected = pag == o, onClick = { pag = o }).padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = pag == o, onClick = { pag = o })
                Text(o)
            }
        }
        item {
            Seccao("Resumo")
            Linha("Produtos", eur(sub))
            Linha("Entrega", if (itens.isEmpty()) "—" else if (taxa == 0.0) "Grátis" else eur(taxa))
            Linha("Total", eur(total), grande = true)
            val nota = when {
                !c.aberto -> "A loja está fechada de momento."
                itens.isNotEmpty() && falta > 0.0 -> "Pedido mínimo de ${eur(c.minimo)}. Faltam ${eur(falta)}."
                itens.isNotEmpty() && taxa > 0.0 && c.gratis < 999999 -> "Faltam ${eur(c.gratis - sub)} para a entrega ser grátis."
                else -> null
            }
            if (nota != null) Text(nota, color = Amarelo, modifier = Modifier.padding(top = 6.dp))

            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp).clickable { maior = !maior },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = maior, onCheckedChange = { maior = it })
                Text("Tenho 18 anos ou mais e mostro o documento de identificação na entrega.")
            }
            if (erro != null) Text(erro ?: "", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
            Button(
                onClick = { enviar() }, enabled = pode,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(56.dp)
            ) {
                Text(if (aEnviar) "A enviar…" else "Confirmar encomenda · ${eur(total)}", fontSize = 17.sp)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Feito(numero: String, total: Double, contacto: String, onVoltar: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Encomenda recebida", fontSize = 26.sp, fontWeight = FontWeight.Black)
        Text("N.º $numero", fontSize = 40.sp, fontWeight = FontWeight.Black, color = Amarelo, modifier = Modifier.padding(vertical = 12.dp))
        Text("Total a pagar na entrega: ${eur(total)}", fontSize = 18.sp)
        Text(
            "Vamos ligar-te para confirmar. Dúvidas: $contacto",
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp)
        )
        Button(onClick = onVoltar, modifier = Modifier.padding(top = 28.dp).height(52.dp)) { Text("Voltar à loja") }
    }
}
