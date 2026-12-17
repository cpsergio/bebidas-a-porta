package pt.bebidasaporta

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil.compose.SubcomposeAsyncImage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Coral = Color(0xFFFF5B4A)
val Amarelo = Color(0xFFF2C14E)
val Fundo = Color(0xFF16111D)
val Cartao = Color(0xFF211A2B)
val Tinta = Color(0xFFF4EFE7)
val Mudo = Color(0xFFB3A9BF)
val Escuro = Color(0xFF1A0F0D)

@Composable
fun Tema(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Coral, onPrimary = Escuro,
            secondary = Amarelo, onSecondary = Escuro,
            background = Fundo, onBackground = Tinta,
            surface = Fundo, onSurface = Tinta,
            surfaceVariant = Cartao, onSurfaceVariant = Mudo,
            outline = Color(0xFF4A3D5A)
        ),
        content = content
    )
}

@Composable
fun Seccao(t: String) {
    Text(t, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
}

@Composable
fun Campo(rotulo: String, valor: String, tipo: KeyboardType = KeyboardType.Text, linhas: Int = 1, mudar: (String) -> Unit) {
    OutlinedTextField(
        value = valor,
        onValueChange = mudar,
        label = { Text(rotulo) },
        singleLine = linhas == 1,
        minLines = linhas,
        keyboardOptions = KeyboardOptions(keyboardType = tipo),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    )
}

@Composable
fun Linha(a: String, b: String, grande: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(a, fontSize = if (grande) 22.sp else 16.sp, fontWeight = if (grande) FontWeight.Bold else FontWeight.Normal)
        Text(b, fontSize = if (grande) 22.sp else 16.sp, fontWeight = if (grande) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
fun Quantidade(q: Int, mais: () -> Unit, menos: () -> Unit) {
    if (q == 0) {
        Button(onClick = mais) { Text("Adicionar") }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = menos) { Text("−", fontSize = 18.sp) }
            Text("$q", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 10.dp))
            OutlinedButton(onClick = mais) { Text("+", fontSize = 18.sp) }
        }
    }
}


// ---------- imagens dos produtos ----------

val FORMAS = listOf("garrafa", "lata", "pack", "saco", "copo")
val NOMES_FORMAS = mapOf("garrafa" to "Garrafa", "lata" to "Lata", "pack" to "Pack", "saco" to "Saco", "copo" to "Copo")
val CORES_ICONE = listOf("#e0433d", "#3f7be0", "#2ea35a", "#8c1d36", "#d7c25a", "#e8d48a", "#9fd3e6", "#d28a32", "#f2c14e", "#7cc4f0")
private val FUNDOS = listOf(0xFF3B1F2B, 0xFF1F2B3B, 0xFF1F3B2B, 0xFF3B2A1F, 0xFF2B1F3B, 0xFF3B331F)

fun corHex(hex: String): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Coral)

private fun hashId(id: String) = id.sumOf { it.code }

/** Devolve (forma, cor) do ícone: o escolhido na loja ou um por defeito pela categoria. */
fun iconeDe(icone: String, id: String, categoria: String): Pair<String, String> {
    val m = Regex("^([a-z]+)\\|(#[0-9a-fA-F]{6})$").find(icone)
    if (m != null && m.groupValues[1] in FORMAS) return m.groupValues[1] to m.groupValues[2]
    val forma = when {
        categoria.contains("cerveja", true) -> "pack"
        categoria.contains("sem", true) -> "lata"
        categoria.contains("extra", true) -> "saco"
        else -> "garrafa"
    }
    return forma to CORES_ICONE[hashId(id) % CORES_ICONE.size]
}

@Composable
fun DesenhoIcone(forma: String, cor: Color, modifier: Modifier = Modifier) {
    val claro = Color(0xFFF6F1EA)
    Canvas(modifier) {
        val u = minOf(size.width, size.height) / 100f
        val ox = (size.width - 100 * u) / 2
        val oy = (size.height - 100 * u) / 2
        fun r(x: Float, y: Float, w: Float, h: Float, c: Color, raio: Float = 0f) =
            drawRoundRect(c, Offset(ox + x * u, oy + y * u), Size(w * u, h * u), CornerRadius(raio * u))
        fun poli(c: Color, vararg pts: Float) {
            val p = Path()
            p.moveTo(ox + pts[0] * u, oy + pts[1] * u)
            var i = 2
            while (i < pts.size) { p.lineTo(ox + pts[i] * u, oy + pts[i + 1] * u); i += 2 }
            p.close(); drawPath(p, c)
        }
        when (forma) {
            "lata" -> { r(34f, 18f, 32f, 70f, cor, 7f); r(36f, 13f, 28f, 7f, Color(0xFFCFC6DA), 3f); r(34f, 42f, 32f, 16f, Color.White.copy(alpha = .85f)) }
            "pack" -> {
                listOf(16f, 39f, 62f).forEach { x -> r(x, 24f, 21f, 58f, cor, 6f); r(x + 6, 14f, 9f, 12f, cor, 2f) }
                r(10f, 54f, 80f, 30f, claro, 6f)
            }
            "saco" -> { poli(cor, 28f, 16f, 72f, 16f, 79f, 88f, 21f, 88f); r(28f, 11f, 44f, 9f, claro, 3f); drawCircle(Color.White.copy(alpha = .7f), 13 * u, Offset(ox + 50 * u, oy + 52 * u)) }
            "copo" -> { poli(cor, 30f, 18f, 70f, 18f, 64f, 84f, 36f, 84f); poli(claro.copy(alpha = .85f), 30f, 18f, 70f, 18f, 68.5f, 34f, 31.5f, 34f); r(34f, 84f, 32f, 5f, cor, 2f) }
            else -> { r(44f, 5f, 12f, 22f, cor, 3f); r(38f, 24f, 24f, 24f, cor, 10f); r(31f, 40f, 38f, 52f, cor, 9f); r(33f, 56f, 34f, 20f, claro.copy(alpha = .92f), 2f) }
        }
    }
}

/** Miniatura do produto: fotografia, se houver; senão o ícone. */
@Composable
fun ImagemProduto(imagem: String, icone: String, id: String, categoria: String, tamanho: Dp) {
    val (forma, cor) = iconeDe(icone, id, categoria)
    Box(
        Modifier.size(tamanho).clip(RoundedCornerShape(14.dp)).background(Color(FUNDOS[hashId(id) % FUNDOS.size])),
        contentAlignment = Alignment.Center
    ) {
        if (imagem.startsWith("https://")) {
            SubcomposeAsyncImage(
                model = imagem, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                error = { DesenhoIcone(forma, corHex(cor), Modifier.fillMaxSize().padding(tamanho * 0.12f)) },
                loading = { DesenhoIcone(forma, corHex(cor), Modifier.fillMaxSize().padding(tamanho * 0.12f)) }
            )
        } else {
            DesenhoIcone(forma, corHex(cor), Modifier.fillMaxSize().padding(tamanho * 0.12f))
        }
    }
}
