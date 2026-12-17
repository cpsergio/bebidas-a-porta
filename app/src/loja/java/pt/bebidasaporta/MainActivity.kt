package pt.bebidasaporta

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.painterResource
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.work.WorkManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        criarCanal(this)
        setContent { Tema { AppLoja() } }
    }
}

private val ATIVAS = setOf("Nova", "Aceite", "A caminho")

@Composable
fun AppLoja() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("loja", Context.MODE_PRIVATE) }
    var token by remember { mutableStateOf(prefs.getString("token", "") ?: "") }
    val permissao = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) permissao.launch(Manifest.permission.POST_NOTIFICATIONS)
        if (token.isNotEmpty()) { agendar(ctx); VigiaService.iniciar(ctx) }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (token.isEmpty()) {
            Entrar { t ->
                prefs.edit().putString("token", t).apply()
                token = t
                agendar(ctx)
                VigiaService.iniciar(ctx)
            }
        } else {
            var aba by remember { mutableStateOf(0) }
            Column(Modifier.fillMaxSize()) {
                TabRow(selectedTabIndex = aba, containerColor = MaterialTheme.colorScheme.background, contentColor = Coral) {
                    listOf("Encomendas", "Produtos", "Entregas").forEachIndexed { i, t ->
                        Tab(selected = aba == i, onClick = { aba = i }, text = { Text(t, fontWeight = if (aba == i) FontWeight.Bold else FontWeight.Normal) })
                    }
                }
                Box(Modifier.weight(1f)) {
                    when (aba) {
                        0 -> Painel(token, prefs) {
                            prefs.edit().remove("token").apply()
                            token = ""
                            WorkManager.getInstance(ctx).cancelUniqueWork("verificar")
                            VigiaService.parar(ctx)
                        }
                        1 -> ProdutosEcra(token)
                        else -> EntregasEcra(token)
                    }
                }
            }
        }
    }
}

@Composable
private fun Entrar(onOk: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var codigo by remember { mutableStateOf("") }
    var erro by remember { mutableStateOf<String?>(null) }
    var aEntrar by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(72.dp).background(Coral, RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.simbolo), null, Modifier.size(64.dp))
        }
        Text("Já Aí · Loja", fontSize = 30.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 14.dp))
        Text("Escreve o código secreto da loja.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
        Campo("Código", codigo, KeyboardType.Password) { codigo = it }
        if (erro != null) Text(erro ?: "", color = MaterialTheme.colorScheme.error)
        Button(
            onClick = {
                scope.launch {
                    aEntrar = true
                    erro = null
                    try {
                        val o = JSONObject(Api.get("acao=encomendas&token=" + cod(codigo.trim())))
                        if (o.has("erro")) erro = "Código errado." else onOk(codigo.trim())
                    } catch (e: java.net.UnknownHostException) {
                        erro = "Sem internet no telemóvel."
                    } catch (e: java.net.SocketTimeoutException) {
                        erro = "O servidor demorou demasiado. Tenta de novo."
                    } catch (e: org.json.JSONException) {
                        erro = "Resposta inválida do servidor: " + (e.message ?: "").take(120)
                    } catch (e: Exception) {
                        erro = "Sem ligação ao servidor: " + (e.message ?: e.javaClass.simpleName)
                    }
                    aEntrar = false
                }
            },
            enabled = codigo.isNotBlank() && !aEntrar,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(52.dp)
        ) { Text(if (aEntrar) "A verificar…" else "Entrar") }
    }
}

@Composable
private fun Painel(token: String, prefs: SharedPreferences, onSair: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var lista by remember { mutableStateOf<List<Encomenda>>(emptyList()) }
    var erro by remember { mutableStateOf<String?>(null) }
    var filtro by remember { mutableStateOf("Ativas") }
    var carregado by remember { mutableStateOf(false) }

    suspend fun atualizar() {
        try {
            val novas = Encomenda.parseLista(Api.get("acao=encomendas&token=" + cod(token)))
            val ultimo = prefs.getInt("ultimo", 0)
            val chegadas = novas.filter { it.seq > ultimo && it.estado == "Nova" }
            if (carregado && chegadas.isNotEmpty()) {
                notificar(ctx, chegadas.size, chegadas.joinToString { "${it.numero} · ${eur(it.total)}" })
            }
            val max = novas.maxOfOrNull { it.seq } ?: 0
            if (max > ultimo) prefs.edit().putInt("ultimo", max).apply()
            lista = novas
            erro = null
            carregado = true
        } catch (e: Exception) {
            erro = "Sem ligação (" + (e.message ?: e.javaClass.simpleName).take(120) + "). A tentar de novo…"
        }
    }

    LaunchedEffect(token) {
        while (true) {
            atualizar()
            delay(20_000)
        }
    }

    val mostrar = if (filtro == "Ativas") lista.filter { it.estado in ATIVAS } else lista
    val novas = lista.count { it.estado == "Nova" }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Encomendas", fontSize = 30.sp, fontWeight = FontWeight.Black)
                    Text(
                        if (novas == 0) "Sem encomendas novas" else if (novas == 1) "1 encomenda nova" else "$novas encomendas novas",
                        color = if (novas > 0) Coral else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = { scope.launch { atualizar() } }) { Text("Atualizar") }
                TextButton(onClick = onSair) { Text("Sair") }
            }
            if (erro != null) Text(erro ?: "", color = Amarelo, fontSize = 14.sp)
            AvisoBateria()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                listOf("Ativas", "Todas").forEach { f -> FilterChip(selected = filtro == f, onClick = { filtro = f }, label = { Text(f) }) }
            }
        }
        if (carregado && mostrar.isEmpty()) {
            item {
                Text(
                    if (filtro == "Ativas") "Não há encomendas por tratar." else "Ainda não há encomendas.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 24.dp)
                )
            }
        }
        items(mostrar, key = { it.numero }) { e ->
            CartaoEncomenda(e) { novo ->
                scope.launch {
                    try {
                        val r = JSONObject(Api.post(JSONObject().put("acao", "estado").put("token", token).put("numero", e.numero).put("estado", novo)))
                        if (!r.optBoolean("ok")) erro = "Não foi possível mudar o estado."
                    } catch (ex: Exception) {
                        erro = "Sem ligação. O estado não mudou."
                    }
                    atualizar()
                }
            }
        }
    }
}

private fun corEstado(estado: String) = when (estado) {
    "Nova" -> Coral
    "Aceite" -> Amarelo
    "A caminho" -> Color(0xFF7CC4F0)
    "Entregue" -> Color(0xFF8BD39A)
    else -> Mudo
}

@Composable
private fun CartaoEncomenda(e: Encomenda, mudar: (String) -> Unit) {
    val ctx = LocalContext.current
    fun abrir(i: Intent) { runCatching { ctx.startActivity(i) } }
    val seguinte = when (e.estado) {
        "Nova" -> "Aceite" to "Aceitar"
        "Aceite" -> "A caminho" to "Saiu para entrega"
        "A caminho" -> "Entregue" to "Marcar como entregue"
        else -> null
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(e.numero, fontWeight = FontWeight.Black, fontSize = 20.sp, color = Amarelo)
                Text("  ${e.data}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(
                    e.estado, color = Escuro, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.background(corEstado(e.estado), RoundedCornerShape(99.dp)).padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(e.nome, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(e.morada)
            Text(e.zona + if (e.local.isNotBlank()) " · localização por GPS" else "", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Text(e.produtos.replace("; ", "\n"))
            Text("${eur(e.total)} · ${e.pagamento}", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 6.dp))
            if (e.obs.isNotBlank()) Text("Obs.: ${e.obs}", color = Amarelo)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                OutlinedButton(onClick = { abrir(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + e.telemovel))) }) { Text("Ligar") }
                if (e.local.isNotBlank()) {
                    OutlinedButton(onClick = {
                        val nav = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + e.local))
                        if (runCatching { ctx.startActivity(nav) }.isFailure) abrir(Intent(Intent.ACTION_VIEW, Uri.parse("geo:" + e.local + "?q=" + e.local)))
                    }) { Text("Navegar") }
                } else {
                    OutlinedButton(onClick = { abrir(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(e.morada)))) }) { Text("Mapa") }
                }
            }
            if (seguinte != null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Button(onClick = { mudar(seguinte.first) }, modifier = Modifier.weight(1f).height(50.dp)) { Text(seguinte.second) }
                    TextButton(onClick = { mudar("Cancelada") }) { Text("Cancelar", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
}

// Pede ao Android para não "adormecer" a app, para os avisos chegarem na hora.
@Composable
private fun AvisoBateria() {
    val ctx = LocalContext.current
    val pm = remember { ctx.getSystemService(PowerManager::class.java) }
    var livre by remember { mutableStateOf(pm.isIgnoringBatteryOptimizations(ctx.packageName)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(3000)
            livre = pm.isIgnoringBatteryOptimizations(ctx.packageName)
        }
    }
    if (livre) return
    Card(
        colors = CardDefaults.cardColors(containerColor = Amarelo),
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Text("Para receberes avisos com a app fechada", color = Escuro, fontWeight = FontWeight.Bold)
            Text("Permite que a app funcione em segundo plano sem restrições de bateria.", color = Escuro, fontSize = 14.sp)
            Button(
                onClick = {
                    runCatching {
                        ctx.startActivity(
                            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName))
                        )
                    }
                },
                modifier = Modifier.padding(top = 8.dp)
            ) { Text("Permitir") }
        }
    }
}
