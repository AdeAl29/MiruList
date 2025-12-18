package com.ade.mirulist

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

// ==========================================
// 1. DATA LAYER (MODELS & API)
// ==========================================

// Model Data Utama (Digabung agar bisa handle Anime/Manga/Char)
data class ApiResponse(val data: List<AnimeItem>)

data class AnimeItem(
    val mal_id: Int,
    val title: String?,         // Anime/Manga
    val name: String?,          // Character
    val images: Images?,
    val synopsis: String?,      // Anime/Manga
    val about: String?,         // Character
    val score: Double?,         // Anime/Manga
    val type: String?,          // TV, Movie, Manga, etc
    val status: String?,        // Airing, Finished
    val episodes: Int?,         // Anime
    val chapters: Int?,         // Manga
    val genres: List<Genre>?    // Anime/Manga
) {
    // Helper Properties untuk mempermudah UI
    val displayName: String get() = title ?: name ?: "Unknown Title"
    val displayImage: String get() = images?.jpg?.large_image_url ?: images?.jpg?.image_url ?: ""
    val displayDescription: String get() = synopsis ?: about ?: "No description available."
    val displayScore: String get() = score?.toString() ?: "N/A"
    val displayType: String get() = type ?: "Unknown"
    val displayStatus: String get() = status ?: ""
    val displayCount: String get() {
        return when {
            episodes != null -> "$episodes Eps"
            chapters != null -> "$chapters Chp"
            else -> ""
        }
    }
    val genreString: String get() = genres?.joinToString(", ") { it.name } ?: ""
}

data class Images(val jpg: JpgImage?)
data class JpgImage(val image_url: String?, val large_image_url: String?)
data class Genre(val name: String)

// Interface Retrofit
interface JikanApi {
    @GET("anime")
    suspend fun searchAnime(@Query("q") query: String): ApiResponse

    @GET("manga")
    suspend fun searchManga(@Query("q") query: String): ApiResponse

    @GET("characters")
    suspend fun searchCharacters(@Query("q") query: String): ApiResponse
}

// Singleton Retrofit Client
object NetworkModule {
    private val retrofit = Retrofit.Builder()
        .baseUrl("https://api.jikan.moe/v4/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    val api: JikanApi = retrofit.create(JikanApi::class.java)
}

// ==========================================
// 2. UI LAYER (COMPOSE)
// ==========================================

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge() // Full screen edge-to-edge
        setContent {
            // Kita paksa Dark Theme agar tampilan lebih elegan untuk app Anime
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFBB86FC),
                    secondary = Color(0xFF03DAC5),
                    background = Color(0xFF121212),
                    surface = Color(0xFF1E1E1E)
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainApp()
                }
            }
        }
    }
}

// State untuk mengatur layar mana yang aktif (Home atau Detail)
sealed class ScreenState {
    object Home : ScreenState()
    data class Detail(val item: AnimeItem) : ScreenState()
}

@Composable
fun MainApp() {
    // State Navigasi
    var currentScreen by remember { mutableStateOf<ScreenState>(ScreenState.Home) }

    // Logic pindah layar
    when (val screen = currentScreen) {
        is ScreenState.Home -> {
            HomeScreen(
                onItemClick = { item -> currentScreen = ScreenState.Detail(item) }
            )
        }
        is ScreenState.Detail -> {
            // Handle tombol back fisik di HP
            BackHandler {
                currentScreen = ScreenState.Home
            }
            DetailScreen(
                item = screen.item,
                onBack = { currentScreen = ScreenState.Home }
            )
        }
    }
}

// ------------------------------------------
// SCREEN 1: HOME (PENCARIAN)
// ------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onItemClick: (AnimeItem) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Anime") }
    var items by remember { mutableStateOf<List<AnimeItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }

    fun searchData() {
        if (searchQuery.isBlank()) return
        isLoading = true
        scope.launch(Dispatchers.IO) {
            try {
                val response = when (selectedCategory) {
                    "Anime" -> NetworkModule.api.searchAnime(searchQuery)
                    "Manga" -> NetworkModule.api.searchManga(searchQuery)
                    else -> NetworkModule.api.searchCharacters(searchQuery)
                }
                withContext(Dispatchers.Main) {
                    items = response.data
                    isLoading = false
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    isLoading = false
                    Toast.makeText(context, "Error: Cek koneksi internet", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("MiruList", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { padding ->
        Column(modifier = Modifier
            .padding(padding)
            .padding(16.dp)) {

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Cari $selectedCategory...") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                trailingIcon = {
                    IconButton(onClick = { searchData() }) {
                        Icon(Icons.Default.Search, contentDescription = "Search")
                    }
                },
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                    onDone = { searchData() }
                )
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Filter Chips (Kategori)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Anime", "Manga", "Character").forEach { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { selectedCategory = category },
                        label = { Text(category) },
                        leadingIcon = if (selectedCategory == category) {
                            { Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Content List
            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(items) { item ->
                        AnimeGridItem(item, onItemClick)
                    }
                }
            }
        }
    }
}

@Composable
fun AnimeGridItem(item: AnimeItem, onClick: (AnimeItem) -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(260.dp)
            .clickable { onClick(item) },
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(6.dp)
    ) {
        Box {
            // Gambar Background
            AsyncImage(
                model = item.displayImage,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )

            // Gradient Overlay
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f)),
                            startY = 300f
                        )
                    )
            )

            // Info di Bawah Card
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
            ) {
                if(item.score != null) {
                    Badge(containerColor = MaterialTheme.colorScheme.primary) {
                        Text("★ ${item.displayScore}", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = item.displayName,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

// ------------------------------------------
// SCREEN 2: DETAIL (FULL INFO)
// ------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(item: AnimeItem, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        item.displayName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
        ) {
            // Gambar Header Besar
            Box(modifier = Modifier
                .fillMaxWidth()
                .height(350.dp)) {
                AsyncImage(
                    model = item.displayImage,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                // Gradient halus di bawah
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, MaterialTheme.colorScheme.background),
                                startY = 400f
                            )
                        )
                )
            }

            // Info Detail
            Column(modifier = Modifier.padding(16.dp)) {

                // Baris Info Singkat
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InfoBadge(label = item.displayType)
                    if(item.displayCount.isNotEmpty()) InfoBadge(label = item.displayCount)
                    if(item.score != null) InfoBadge(label = "★ ${item.displayScore}", color = MaterialTheme.colorScheme.primary)
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Status & Genre
                if (item.displayStatus.isNotEmpty()) {
                    Text("Status: ${item.displayStatus}", style = MaterialTheme.typography.labelLarge, color = Color.Gray)
                }
                Spacer(modifier = Modifier.height(4.dp))
                if (item.genreString.isNotEmpty()) {
                    Text("Genre: ${item.genreString}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                }

                Spacer(modifier = Modifier.height(24.dp))
                Divider(color = Color.Gray.copy(alpha = 0.3f))
                Spacer(modifier = Modifier.height(24.dp))

                // Sinopsis
                Text(
                    text = if(item.about != null) "About Character" else "Synopsis",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = item.displayDescription,
                    style = MaterialTheme.typography.bodyLarge,
                    lineHeight = 24.sp,
                    textAlign = TextAlign.Justify,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f)
                )

                Spacer(modifier = Modifier.height(50.dp))
            }
        }
    }
}

@Composable
fun InfoBadge(label: String, color: Color = MaterialTheme.colorScheme.surfaceVariant) {
    Surface(
        color = color,
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if(color == MaterialTheme.colorScheme.primary) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
