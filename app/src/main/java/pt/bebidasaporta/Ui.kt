package pt.bebidasaporta

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
