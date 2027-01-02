package ovh.battistella.sillon.ui.screens.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ovh.battistella.sillon.R
import ovh.battistella.sillon.data.settings.HiddenArtists
import ovh.battistella.sillon.ui.components.Artwork
import ovh.battistella.sillon.ui.components.Load
import ovh.battistella.sillon.ui.components.LoadContent
import ovh.battistella.sillon.ui.components.Message
import ovh.battistella.sillon.ui.components.ScrolledTitle
import ovh.battistella.sillon.ui.components.TileGridSkeleton
import ovh.battistella.sillon.ui.components.Wear
import ovh.battistella.sillon.ui.kit.Button
import ovh.battistella.sillon.ui.kit.DropdownMenu
import ovh.battistella.sillon.ui.kit.DropdownMenuItem
import ovh.battistella.sillon.ui.kit.IconButton
import ovh.battistella.sillon.ui.kit.Lucide
import ovh.battistella.sillon.ui.kit.Spinner
import ovh.battistella.sillon.ui.share.CardRules
import ovh.battistella.sillon.ui.share.ShareCardSheet
import ovh.battistella.sillon.ui.share.ShareSource

@Composable
fun ArtistScreen(
    onAlbum: (String) -> Unit,
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    viewModel: ArtistViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val startingRadio by viewModel.startingRadio.collectAsStateWithLifecycle()
    val wear by viewModel.wear.collectAsStateWithLifecycle()
    val hiddenArtists by viewModel.hiddenArtists.collectAsStateWithLifecycle()
    var shareSource by remember { mutableStateOf<ShareSource?>(null) }
    ArtistPage(
        state = state,
        hidden = (state as? Load.Ready)?.value?.let { HiddenArtists.matches(it.name, hiddenArtists) } == true,
        startingRadio = startingRadio,
        onAlbum = onAlbum,
        onBack = onBack,
        onRetry = viewModel::load,
        onRadio = viewModel::playRadio,
        onHidden = viewModel::setHidden,
        onShareCard = { artist ->
            shareSource = ShareSource(
                kind = ShareSource.Kind.ARTIST,
                key = viewModel.key,
                title = artist.name,
                year = CardRules.yearSpan(artist.years),
                artworkUri = artist.artworkUrl,
            )
        },
        contentPadding = contentPadding,
        wear = { Wear.of(wear, it) },
    )
    shareSource?.let { ShareCardSheet(it, onDismiss = { shareSource = null }) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistPage(
    state: Load<ArtistUi>,
    hidden: Boolean,
    startingRadio: Boolean,
    onAlbum: (String) -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onRadio: () -> Unit,
    onHidden: (String, Boolean) -> Unit,
    onShareCard: (ArtistUi) -> Unit,
    contentPadding: PaddingValues,
    wear: (String) -> Wear? = { null },
) {
    val grid = rememberLazyGridState()
    val pastHeader by remember { derivedStateOf { grid.firstVisibleItemIndex > 0 } }
    val artist = (state as? Load.Ready)?.value
    Scaffold(
        topBar = {
            TopAppBar(
                title = { ScrolledTitle(artist?.name.orEmpty(), shown = pastHeader) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Lucide.ArrowLeft, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (artist != null) {
                        ShareCardAction { onShareCard(artist) }
                        if (artist.name.isNotBlank()) ArtistMenu(hidden, onHidden = { onHidden(artist.name, it) })
                    }
                },
            )
        },
    ) { padding ->
        LoadContent(state, onRetry = onRetry, modifier = Modifier.padding(padding), loading = { TileGridSkeleton(it) }) { ui ->
            if (ui.albums.isEmpty()) {
                Message(stringResource(R.string.library_empty), Modifier.padding(padding))
            } else {
                TileGrid(
                    tiles = ui.albums,
                    onClick = onAlbum,
                    modifier = Modifier.padding(top = padding.calculateTopPadding()),
                    contentPadding = contentPadding,
                    header = { ArtistHeader(ui, startingRadio, onRadio) },
                    wear = wear,
                    state = grid,
                )
            }
        }
    }
}

@Composable
private fun ArtistHeader(artist: ArtistUi, startingRadio: Boolean, onRadio: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Artwork(artist.artworkUrl, Modifier.size(168.dp), cornerRadius = 999.dp)
        Text(
            artist.name,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp).semantics { heading() },
        )
        Text(
            listOfNotNull(
                pluralStringResource(R.plurals.search_genre_albums, artist.albums.size, artist.albums.size),
                CardRules.yearSpan(artist.years),
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onRadio, enabled = !startingRadio) {
            if (startingRadio) Spinner(Modifier.size(20.dp)) else Icon(Lucide.Radio, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.artist_radio))
        }
    }
}

@Composable
private fun ArtistMenu(hidden: Boolean, onHidden: (Boolean) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Lucide.EllipsisVertical, stringResource(R.string.action_more))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                stringResource(if (hidden) R.string.artist_unhide else R.string.artist_hide),
                icon = if (hidden) Lucide.Eye else Lucide.EyeOff,
                onClick = {
                    open = false
                    onHidden(!hidden)
                },
            )
        }
    }
}
