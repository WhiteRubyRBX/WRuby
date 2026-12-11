package app.whiteruby.wruby

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WRubyTheme { WRubyHome() } }
    }
}

@Composable
private fun WRubyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            background = Color(0xFF10131A),
            surface = Color(0xFF191F29),
            primary = Color(0xFFB5EAD7),
            secondary = Color(0xFFAED6F0)
        ),
        content = content
    )
}

@Composable
private fun WRubyHome() {
    val background = Brush.linearGradient(
        listOf(Color(0xFF10131A), Color(0xFF202A38), Color(0xFF171923))
    )
    Surface(modifier = Modifier.fillMaxSize(), color = Color.Transparent) {
        Column(
            modifier = Modifier.fillMaxSize().background(background).padding(horizontal = 22.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("WRuby", color = Color(0xFFF4F5F8), fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("Sua música, em qualquer lugar.", color = Color(0xFFADB8C8), fontSize = 13.sp)
                }
                Icon(Icons.Rounded.Search, contentDescription = "Pesquisar", tint = Color(0xFFE9F1F8))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SourceChip("YouTube Music")
                SourceChip("Spotify")
            }
            GlassPanel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Color(0xFFB5EAD7))
                    Column(modifier = Modifier.padding(start = 12.dp)) {
                        Text("Seu próximo som começa aqui", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text("Conecte uma fonte para descobrir músicas.", color = Color(0xFFADB8C8), fontSize = 12.sp)
                    }
                }
            }
            Text("Sua biblioteca", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LibraryTile("Favoritos", Icons.Rounded.FavoriteBorder, Modifier.weight(1f))
                LibraryTile("Playlists", Icons.Rounded.MusicNote, Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                "WRuby é online. Nenhum arquivo de música local será indexado ou reproduzido.",
                color = Color(0xFF8995A6), fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun SourceChip(label: String) {
    Box(
        modifier = Modifier.clip(RoundedCornerShape(50))
            .background(Color(0x332E4053)).padding(horizontal = 14.dp, vertical = 9.dp)
    ) { Text(label, color = Color(0xFFDCEAF5), fontSize = 12.sp) }
}

@Composable
private fun GlassPanel(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Color(0x553B4A5C)).padding(18.dp)
    ) { content() }
}

@Composable
private fun LibraryTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    GlassPanel(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, contentDescription = null, tint = Color(0xFFB5EAD7))
            Text(label, color = Color.White, fontWeight = FontWeight.Medium)
        }
    }
}
