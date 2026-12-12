package app.whiteruby.wruby

import android.os.Bundle
import android.content.SharedPreferences
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.whiteruby.wruby.data.Track
import app.whiteruby.wruby.data.UserPlaylist
import app.whiteruby.wruby.data.WRubyDatabase
import app.whiteruby.wruby.playback.PlaybackConnection
import app.whiteruby.wruby.providers.YouTubeDataApiCatalog
import app.whiteruby.wruby.providers.JamendoCatalogProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private enum class SearchSource { JAMENDO, YOUTUBE }

private enum class WRubyPage(val label: String, val icon: ImageVector) {
    HOME("Início", Icons.Rounded.Home),
    DISCOVER("Descobrir", Icons.Rounded.Explore),
    SEARCH("Buscar", Icons.Rounded.Search),
    LIBRARY("Biblioteca", Icons.Rounded.LibraryMusic),
    PROFILE("Perfil", Icons.Rounded.Person)
}

class MainActivity : ComponentActivity() {
    private lateinit var database: WRubyDatabase
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        database = WRubyDatabase(applicationContext)
        setContent {
            WRubyTheme {
                WRubyApp(database = database, preferences = getSharedPreferences("wruby-settings", MODE_PRIVATE))
            }
        }
    }

    override fun onDestroy() {
        database.close()
        super.onDestroy()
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
private fun WRubyApp(database: WRubyDatabase, preferences: SharedPreferences) {
    var page by remember { mutableStateOf(WRubyPage.HOME) }
    var playlists by remember { mutableStateOf(emptyList<UserPlaylist>()) }
    var favorites by remember { mutableStateOf(emptyList<Track>()) }
    var recent by remember { mutableStateOf(emptyList<Track>()) }
    var selectedPlaylist by remember { mutableStateOf<UserPlaylist?>(null) }
    var playlistTracks by remember { mutableStateOf(emptyList<Track>()) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var trackToAdd by remember { mutableStateOf<Track?>(null) }
    var playlistName by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf(preferences.getString("youtube_api_key", "").orEmpty()) }
    var apiKeySaved by remember { mutableStateOf(apiKey.isNotBlank()) }
    var jamendoClientId by remember { mutableStateOf(preferences.getString("jamendo_client_id", "").orEmpty()) }
    var jamendoSaved by remember { mutableStateOf(jamendoClientId.isNotBlank()) }
    var searchSource by remember { mutableStateOf(SearchSource.JAMENDO) }
    var nowPlaying by remember { mutableStateOf<Track?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var resolvingTrackId by remember { mutableStateOf<String?>(null) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var searchResults by remember { mutableStateOf(emptyList<Track>()) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var searching by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var authState by remember { mutableStateOf(WRubyAuthStore(context).hasSavedSession()) }
    var showWelcome by remember { mutableStateOf(!preferences.getBoolean("welcome_seen", false)) }
    val playback = remember(context) { PlaybackConnection(context) }
    DisposableEffect(playback) {
        onDispose { playback.release() }
    }

    fun startPlayback(track: Track) {
        if (track.source != app.whiteruby.wruby.data.CatalogSource.JAMENDO) {
            playbackError = "Esta faixa não possui uma fonte de áudio compatível."
            return
        }
        if (jamendoClientId.isBlank()) {
            playbackError = "Configure seu Jamendo Client ID em Perfil."
            return
        }
        scope.launch {
            resolvingTrackId = track.id
            playbackError = null
            try {
                val stream = withContext(Dispatchers.IO) {
                    JamendoCatalogProvider(jamendoClientId).resolveStream(track)
                }
                nowPlaying = track
                playback.play(
                    track = track,
                    stream = stream,
                    onError = { error ->
                        playbackError = error.message ?: "Falha ao iniciar a reprodução."
                        nowPlaying = null
                        isPlaying = false
                    },
                    onReady = {
                        scope.launch {
                            val updatedRecent = withContext(Dispatchers.IO) {
                                database.recordPlay(track.id, 0L, completed = false, skipped = false)
                                database.recentTracks(20)
                            }
                            recent = updatedRecent
                        }
                    },
                    onIsPlayingChanged = { playing -> isPlaying = playing }
                )
            } catch (error: Exception) {
                playbackError = error.message ?: "Não foi possível resolver o áudio."
                isPlaying = false
            } finally {
                resolvingTrackId = null
            }
        }
    }

    suspend fun refreshLibrary() {
        val result = withContext(Dispatchers.IO) {
            Triple(database.playlists(), database.favoriteTracks(), database.recentTracks(20))
        }
        playlists = result.first
        selectedPlaylist = selectedPlaylist?.let { selected -> result.first.firstOrNull { it.id == selected.id } }
        favorites = result.second
        recent = result.third
    }

    LaunchedEffect(page, selectedPlaylist?.id) {
        refreshLibrary()
        selectedPlaylist?.let { playlist ->
            playlistTracks = withContext(Dispatchers.IO) {
                database.playlistTracks(playlist.id)
            }
        }
    }

    if (!authState) {
        WRubyAuthGate(
            showWelcome = showWelcome,
            onWelcomeContinue = {
                preferences.edit().putBoolean("welcome_seen", true).apply()
                showWelcome = false
            },
            onAuthenticated = { authState = true }
        )
        return
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF10131A)) {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF171D27)) {
                    WRubyPage.entries.forEach { destination ->
                        NavigationBarItem(
                            selected = page == destination,
                            onClick = {
                                page = destination
                                selectedPlaylist = null
                            },
                            icon = {
                                Icon(destination.icon, contentDescription = destination.label)
                            },
                            label = { Text(destination.label) }
                        )
                    }
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF10131A), Color(0xFF202A38), Color(0xFF171923))
                        )
                    )
                    .padding(padding)
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (nowPlaying != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color(0xAA2B394A))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("TOCANDO AGORA", color = Color(0xFFB5EAD7), fontSize = 10.sp)
                                Text(nowPlaying?.title.orEmpty(), color = Color.White, fontWeight = FontWeight.SemiBold)
                                Text(nowPlaying?.artist.orEmpty(), color = Color(0xFFADB8C8), fontSize = 11.sp)
                            }
                            TextButton(onClick = {
                                if (isPlaying) playback.pause() else playback.resume()
                                isPlaying = !isPlaying
                            }) { Text(if (isPlaying) "Pausar" else "Retomar") }
                        }
                    }
                }
                playbackError?.let { Text(it, color = Color(0xFFFFB4AB), fontSize = 12.sp) }
                when (page) {
                    WRubyPage.HOME -> HomeScreen(
                        recent = recent,
                        onDiscover = { page = WRubyPage.DISCOVER },
                        onLibrary = { page = WRubyPage.LIBRARY },
                        onPlay = ::startPlayback
                    )
                    WRubyPage.DISCOVER -> DiscoverScreen()
                    WRubyPage.SEARCH -> SearchScreen(
                        query = searchQuery,
                        results = searchResults,
                        error = searchError,
                        loading = searching,
                        source = searchSource,
                        resolvingTrackId = resolvingTrackId,
                        onSourceChange = { searchSource = it; searchResults = emptyList(); searchError = null },
                        onQueryChange = { searchQuery = it },
                        onSearch = {
                            val missingCredential = when (searchSource) {
                                SearchSource.JAMENDO -> jamendoClientId.isBlank()
                                SearchSource.YOUTUBE -> apiKey.isBlank()
                            }
                            if (missingCredential) {
                                searchError = if (searchSource == SearchSource.JAMENDO)
                                    "Configure seu Jamendo Client ID em Perfil."
                                else "Configure a chave da YouTube Data API em Perfil."
                            } else {
                                scope.launch {
                                    searching = true
                                    searchError = null
                                    try {
                                        val tracks = withContext(Dispatchers.IO) {
                                            when (searchSource) {
                                                SearchSource.JAMENDO -> JamendoCatalogProvider(jamendoClientId).searchTracks(searchQuery, 25)
                                                SearchSource.YOUTUBE -> YouTubeDataApiCatalog(apiKey).searchTracks(searchQuery, 25)
                                            }
                                        }
                                        searchResults = tracks
                                        withContext(Dispatchers.IO) {
                                            tracks.forEach(database::saveTrack)
                                        }
                                        if (tracks.isEmpty()) searchError = "Nenhum resultado encontrado."
                                    } catch (error: Exception) {
                                        searchError = error.message ?: "Falha ao consultar o catálogo."
                                    } finally {
                                        searching = false
                                    }
                                }
                            }
                        },
                        onPlay = ::startPlayback,
                        onFavorite = { track ->
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    database.setFavorite(track.id, !database.isFavorite(track.id))
                                }
                                refreshLibrary()
                            }
                        },
                        onAddToPlaylist = { track ->
                            if (playlists.isEmpty()) {
                                searchError = "Crie uma playlist na Biblioteca antes de adicionar faixas."
                            } else {
                                trackToAdd = track
                            }
                        }
                    )
                    WRubyPage.LIBRARY -> LibraryScreen(
                        playlists = playlists,
                        favorites = favorites,
                        selectedPlaylist = selectedPlaylist,
                        playlistTracks = playlistTracks,
                        onCreatePlaylist = { showCreatePlaylist = true },
                        onSelectPlaylist = { selectedPlaylist = it },
                        onBack = { selectedPlaylist = null },
                        onPlay = ::startPlayback,
                        onRemoveTrack = { track ->
                            val playlist = selectedPlaylist ?: return@LibraryScreen
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    database.removeTrackFromPlaylist(playlist.id, track.id)
                                }
                                playlistTracks = withContext(Dispatchers.IO) {
                                    database.playlistTracks(playlist.id)
                                }
                                refreshLibrary()
                            }
                        },
                        onDeletePlaylist = { playlist ->
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    database.deletePlaylist(playlist.id)
                                }
                                selectedPlaylist = null
                                refreshLibrary()
                            }
                        }
                    )
                    WRubyPage.PROFILE -> ProfileScreen(
                        apiKey = apiKey,
                        saved = apiKeySaved,
                        onApiKeyChange = { apiKey = it; apiKeySaved = false },
                        onSaveApiKey = {
                            preferences.edit().putString("youtube_api_key", apiKey.trim()).apply()
                            apiKey = apiKey.trim()
                            apiKeySaved = apiKey.isNotBlank()
                        },
                        jamendoClientId = jamendoClientId,
                        jamendoSaved = jamendoSaved,
                        onJamendoClientIdChange = { jamendoClientId = it; jamendoSaved = false },
                        onSaveJamendoClientId = {
                            preferences.edit().putString("jamendo_client_id", jamendoClientId.trim()).apply()
                            jamendoClientId = jamendoClientId.trim()
                            jamendoSaved = jamendoClientId.isNotBlank()
                        }
                    )
                }
            }
        }
    }

    if (trackToAdd != null) {
        AlertDialog(
            onDismissRequest = { trackToAdd = null },
            title = { Text("Adicionar à playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    playlists.forEach { playlist ->
                        TextButton(
                            onClick = {
                                val track = trackToAdd ?: return@TextButton
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        database.addTrackToPlaylist(playlist.id, track.id)
                                    }
                                    trackToAdd = null
                                    refreshLibrary()
                                }
                            }
                        ) { Text(playlist.name) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { trackToAdd = null }) { Text("Cancelar") }
            }
        )
    }

    if (showCreatePlaylist) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            title = { Text("Nova playlist") },
            text = {
                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    label = { Text("Nome da playlist") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    enabled = playlistName.isNotBlank(),
                    onClick = {
                        val name = playlistName.trim()
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                database.createPlaylist(UUID.randomUUID().toString(), name)
                            }
                            playlistName = ""
                            showCreatePlaylist = false
                            refreshLibrary()
                        }
                    }
                ) { Text("Criar") }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylist = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun HomeScreen(
    recent: List<Track>,
    onDiscover: () -> Unit,
    onLibrary: () -> Unit,
    onPlay: (Track) -> Unit
) {
    Text("WRuby", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
    Text("Sua música, do seu jeito.", color = Color(0xFFADB8C8))
    InfoPanel(
        title = "Streaming online",
        description = "A reprodução está conectada ao Media3 usando streams fornecidos pelo catálogo Jamendo. O YouTube continua disponível para pesquisa de metadados e abertura no app/site oficial."
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = onDiscover) { Text("Descobrir") }
        Button(onClick = onLibrary) { Text("Sua biblioteca") }
    }
    Text("Tocadas recentemente", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    if (recent.isEmpty()) {
        EmptyState("Seu histórico aparecerá aqui depois da primeira reprodução.")
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(recent, key = { it.id }) { TrackRow(it, onPlay) }
        }
    }
}

@Composable
private fun DiscoverScreen() {
    ScreenTitle("Descobrir", "Explore artistas, álbuns, playlists e mixes.")
    InfoPanel(
        title = "Jamendo",
        description = "Catálogo oficial com faixas Creative Commons e URLs de streaming fornecidas pela própria API. Pesquise na aba Buscar, escolha Jamendo e toque uma faixa. Atribuição e licença ficam disponíveis em cada resultado."
    )
    InfoPanel(
        title = "Spotify",
        description = "A integração oficial será usada para autenticação, metadados e importação de playlists. O áudio protegido do Spotify não será reproduzido pelo WRuby."
    )
    InfoPanel(
        title = "Mixes",
        description = "O mecanismo local de recomendações já existe como base. Ele será alimentado pelo histórico e pelos metadados reais quando o catálogo estiver conectado."
    )
}

@Composable
private fun SearchScreen(
    query: String,
    results: List<Track>,
    error: String?,
    loading: Boolean,
    source: SearchSource,
    resolvingTrackId: String?,
    onSourceChange: (SearchSource) -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onPlay: (Track) -> Unit,
    onFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit
) {
    val uriHandler = LocalUriHandler.current
    ScreenTitle("Buscar", "Jamendo oferece faixas licenciadas e reprodução online; YouTube fornece metadados.")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { onSourceChange(SearchSource.JAMENDO) }) {
            Text(if (source == SearchSource.JAMENDO) "● Jamendo" else "Jamendo")
        }
        TextButton(onClick = { onSourceChange(SearchSource.YOUTUBE) }) {
            Text(if (source == SearchSource.YOUTUBE) "● YouTube" else "YouTube")
        }
    }
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text("Música ou artista") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) }
    )
    Button(onClick = onSearch, enabled = query.isNotBlank() && !loading) {
        Text(if (loading) "Buscando..." else "Buscar")
    }
    if (loading) CircularProgressIndicator()
    error?.let { Text(it, color = Color(0xFFFFB4AB), fontSize = 13.sp) }
    if (results.isEmpty() && !loading && error == null) {
        EmptyState(if (source == SearchSource.JAMENDO)
            "Configure seu Jamendo Client ID em Perfil para buscar e reproduzir músicas."
        else "Configure sua chave da YouTube Data API em Perfil para buscar metadados.")
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(results, key = { it.id }) { track ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) { TrackRow(track) }
                    Column(horizontalAlignment = Alignment.End) {
                        if (track.source == app.whiteruby.wruby.data.CatalogSource.JAMENDO) {
                            TextButton(
                                enabled = resolvingTrackId != track.id,
                                onClick = { onPlay(track) }
                            ) { Text(if (resolvingTrackId == track.id) "Carregando..." else "Tocar") }
                        } else {
                            TextButton(
                                onClick = {
                                    uriHandler.openUri("https://www.youtube.com/watch?v=${track.id.substringAfter(':')}")
                                }
                            ) { Text("Abrir no YouTube") }
                        }
                        TextButton(onClick = { onFavorite(track) }) { Text("Favoritar") }
                        TextButton(onClick = { onAddToPlaylist(track) }) { Text("Adicionar") }
                        if (track.sourceUrl != null) {
                            TextButton(onClick = { uriHandler.openUri(track.sourceUrl) }) { Text("Origem") }
                        }
                        if (track.licenseUrl != null) {
                            TextButton(onClick = { uriHandler.openUri(track.licenseUrl) }) { Text("Licença") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryScreen(
    playlists: List<UserPlaylist>,
    favorites: List<Track>,
    selectedPlaylist: UserPlaylist?,
    playlistTracks: List<Track>,
    onCreatePlaylist: () -> Unit,
    onSelectPlaylist: (UserPlaylist) -> Unit,
    onBack: () -> Unit,
    onPlay: (Track) -> Unit,
    onRemoveTrack: (Track) -> Unit,
    onDeletePlaylist: (UserPlaylist) -> Unit
) {
    if (selectedPlaylist != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Biblioteca") }
            Text(selectedPlaylist.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Text("${selectedPlaylist.trackCount} faixas", color = Color(0xFFADB8C8))
        if (playlistTracks.isEmpty()) {
            EmptyState("Esta playlist ainda não tem faixas. Importe uma playlist ou adicione músicas quando o catálogo estiver ativo.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(playlistTracks, key = { it.id }) { track ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) { TrackRow(track) }
                        if (track.source == app.whiteruby.wruby.data.CatalogSource.JAMENDO) {
                            TextButton(onClick = { onPlay(track) }) { Text("Tocar") }
                        }
                        TextButton(onClick = { onRemoveTrack(track) }) { Text("Remover") }
                    }
                }
            }
        }
        TextButton(onClick = { onDeletePlaylist(selectedPlaylist) }) { Text("Excluir playlist") }
        return
    }

    ScreenTitle("Biblioteca", "Playlists e favoritos ficam salvos neste dispositivo.")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = onCreatePlaylist) { Text("Nova playlist") }
    }
    Text("Playlists", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
    if (playlists.isEmpty()) {
        EmptyState("Você ainda não criou playlists.")
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(playlists, key = { it.id }) { playlist ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onSelectPlaylist(playlist) },
                    colors = CardDefaults.cardColors(containerColor = Color(0x553B4A5C))
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(playlist.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text("${playlist.trackCount} faixas", color = Color(0xFFADB8C8), fontSize = 12.sp)
                    }
                }
            }
        }
    }
    Text("Favoritos", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
    if (favorites.isEmpty()) {
        EmptyState("Suas músicas favoritas aparecerão aqui.")
    } else {
        favorites.take(5).forEach { TrackRow(it, onPlay) }
    }
}

@Composable
private fun ProfileScreen(
    apiKey: String,
    saved: Boolean,
    onApiKeyChange: (String) -> Unit,
    onSaveApiKey: () -> Unit,
    jamendoClientId: String,
    jamendoSaved: Boolean,
    onJamendoClientIdChange: (String) -> Unit,
    onSaveJamendoClientId: () -> Unit
) {
    ScreenTitle("Perfil", "Configurações do WRuby")
    InfoPanel(
        title = "Jamendo (catálogo reproduzível)",
        description = "Crie um Client ID gratuito no portal de desenvolvedores do Jamendo. O catálogo fornece faixas publicadas sob licenças Creative Commons; o WRuby mostra a origem e a licença de cada faixa."
    )
    OutlinedTextField(
        value = jamendoClientId,
        onValueChange = onJamendoClientIdChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text("Jamendo Client ID") }
    )
    Button(onClick = onSaveJamendoClientId, enabled = jamendoClientId.isNotBlank()) {
        Text(if (jamendoSaved) "Client ID salvo" else "Salvar Client ID")
    }
    InfoPanel(
        title = "YouTube Data API",
        description = "A chave habilita pesquisa e metadados oficiais. Ela não libera áudio. Restrinja a chave no Google Cloud ao app Android e à YouTube Data API v3."
    )
    OutlinedTextField(
        value = apiKey,
        onValueChange = onApiKeyChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text("Chave da API") }
    )
    Button(onClick = onSaveApiKey, enabled = apiKey.isNotBlank()) {
        Text(if (saved) "Chave salva" else "Salvar chave")
    }
    InfoPanel(
        title = "Spotify",
        description = "O leitor de playlists está preparado para receber um token OAuth. O fluxo Authorization Code com PKCE ainda precisa ser integrado."
    )
    InfoPanel(
        title = "Privacidade",
        description = "O aplicativo não indexa músicas locais, não armazena áudio e não salva URLs temporárias de streaming."
    )
    InfoPanel(
        title = "Versão",
        description = "WRuby 0.1.0 · Android · Reprodução via AndroidX Media3"
    )
}

@Composable
private fun ScreenTitle(title: String, subtitle: String) {
    Text(title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
    Text(subtitle, color = Color(0xFFADB8C8), fontSize = 13.sp)
}

@Composable
private fun TrackRow(track: Track, onPlay: ((Track) -> Unit)? = null) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0x553B4A5C))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, color = Color.White, fontWeight = FontWeight.Medium)
                Text(track.artist, color = Color(0xFFADB8C8), fontSize = 12.sp)
            }
            if (onPlay != null && track.source == app.whiteruby.wruby.data.CatalogSource.JAMENDO) {
                TextButton(onClick = { onPlay(track) }) { Text("Tocar") }
            }
        }
    }
}

@Composable
private fun InfoPanel(title: String, description: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0x553B4A5C))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(description, color = Color(0xFFADB8C8), fontSize = 13.sp)
        }
    }
}

@Composable
private fun EmptyState(message: String) {
    Text(message, color = Color(0xFF8995A6), fontSize = 13.sp)
}
