package ovh.battistella.sillon.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import ovh.battistella.sillon.R

/** The outline of a page that loads, where its content will be, so nothing jumps when it arrives. */
@Composable
private fun Bone(modifier: Modifier, shape: Shape = MaterialTheme.shapes.extraSmall) {
    Box(modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceVariant))
}

@Composable
private fun Modifier.loading(): Modifier {
    val label = stringResource(R.string.loading)
    return fillMaxSize().clipToBounds().clearAndSetSemantics { contentDescription = label }
}

@Composable
fun TileGridSkeleton(modifier: Modifier = Modifier, round: Boolean = false) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 140.dp),
        modifier = modifier.loading().padding(horizontal = 8.dp, vertical = 8.dp),
        userScrollEnabled = false,
    ) {
        items(12) {
            Column(Modifier.padding(8.dp), horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start) {
                Bone(Modifier.fillMaxWidth().aspectRatio(1f), if (round) CircleShape else MaterialTheme.shapes.small)
                Bone(Modifier.padding(top = 12.dp, bottom = 4.dp).fillMaxWidth(0.7f).height(12.dp))
            }
        }
    }
}

@Composable
fun TrackListSkeleton(modifier: Modifier = Modifier) {
    Column(modifier.loading(), horizontalAlignment = Alignment.CenterHorizontally) {
        Bone(Modifier.padding(top = 8.dp).size(240.dp), MaterialTheme.shapes.large)
        Bone(Modifier.padding(top = 18.dp).width(180.dp).height(18.dp))
        Bone(Modifier.padding(top = 14.dp).width(120.dp).height(12.dp))
        Row(Modifier.padding(top = 30.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(2) { Bone(Modifier.width(108.dp).height(44.dp), MaterialTheme.shapes.small) }
        }
        repeat(6) { row ->
            Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 54.dp, end = 54.dp), contentAlignment = Alignment.CenterStart) {
                Bone(Modifier.fillMaxWidth(if (row % 2 == 0) 0.7f else 0.5f).height(12.dp))
            }
        }
    }
}
