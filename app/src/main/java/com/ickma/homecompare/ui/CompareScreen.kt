package com.ickma.homecompare.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ickma.homecompare.data.AppData
import com.ickma.homecompare.data.Format
import com.ickma.homecompare.data.Home
import com.ickma.homecompare.data.HomeQuery
import com.ickma.homecompare.data.HomeQuery.Better
import com.ickma.homecompare.data.HomeRepository
import com.ickma.homecompare.data.HomeStatus
import com.ickma.homecompare.io.ShareSheet
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import kotlinx.coroutines.launch

private val LABEL_WIDTH = 220.dp
private val COLUMN_WIDTH = 240.dp

/** Which homes the compare table shows. */
private enum class CompareSet(val label: String) {
    ALL("All homes"),
    FAVORITES("Favorites"),
    ACTIVE("Not ruled out"),
}

/** One row of the table: a label, the text per home, and the homes with the best value. */
private class CompareRow(val label: String, val text: (Home) -> String, val best: Set<String> = emptySet())

/** Compare window: one column per home, one row per fact. The best value in a row is green. */
@Composable
fun CompareScreen(modifier: Modifier = Modifier) {
    val data by HomeRepository.data.collectAsStateWithLifecycle()
    val nav = LocalSpatialNavigator.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var set by remember { mutableStateOf(CompareSet.ALL) }

    val homes =
        when (set) {
            CompareSet.ALL -> data.homes
            CompareSet.FAVORITES -> data.homes.filter { it.favorite }
            CompareSet.ACTIVE -> data.homes.filter { it.status != HomeStatus.NOT_FOR_ME }
        }.sortedByDescending { it.updatedAt }
    val rows = remember(data, homes) { compareRows(data, homes) }

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Compare homes", fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text("Green shows the best value in a row.", fontSize = 16.sp, color = Palette.muted)
            }
            SegmentRow(CompareSet.entries, set, { it.label }, { set = it })
            PlainButton("Share", { ShareSheet.shareAll(context, homes, data) }, enabled = homes.isNotEmpty())
        }

        if (homes.isEmpty()) {
            Text(
                if (set == CompareSet.FAVORITES) "No favorites yet. Tap ☆ on a home to add it." else "No homes to compare.",
                fontSize = 20.sp,
                color = Palette.muted,
            )
            return@Column
        }

        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.horizontalScroll(rememberScrollState())) {
                // Header row: one cell per home.
                Row(Modifier.height(IntrinsicSize.Min)) {
                    Box(Modifier.width(LABEL_WIDTH))
                    homes.forEach { home ->
                        Column(
                            Modifier.width(COLUMN_WIDTH).fillMaxHeight().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
                        ) {
                            Text(
                                (if (home.favorite) "★ " else "") + home.title,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                PlainButton("Open", { Nav.openHome(nav, home.id) })
                                if (home.rooms.isNotEmpty()) {
                                    PlainButton("Tour", { scope.launch { Nav.tour(nav, home.id, null) } })
                                }
                            }
                        }
                    }
                }
                // One row per fact. Cells in a row share one height.
                rows.forEachIndexed { i, row ->
                    Row(Modifier.height(IntrinsicSize.Min).background(stripe(i))) {
                        LabelCell(row.label)
                        homes.forEach { home -> ValueCell(row.text(home), home.id in row.best) }
                    }
                }
            }
        }
    }
}

private fun compareRows(data: AppData, homes: List<Home>): List<CompareRow> {
    val s = data.settings
    val now = System.currentTimeMillis()
    val rows =
        mutableListOf(
            CompareRow("Price", { Format.price(it, s) }, bestPrice(homes)),
            CompareRow(
                "Price / ${s.areaUnit.label}",
                { Format.pricePerSize(it, s) },
                bestSameKind(homes, Better.LOWER) { HomeQuery.pricePerSize(it) },
            ),
            CompareRow("Size", { Format.size(it, s) }, HomeQuery.bestIds(homes, Better.HIGHER) { it.size }),
            CompareRow("Bedrooms", { Format.beds(it) }, HomeQuery.bestIds(homes, Better.HIGHER) { it.beds?.toDouble() }),
            CompareRow("Bathrooms", { it.baths?.let(Format::trim) ?: "–" }, HomeQuery.bestIds(homes, Better.HIGHER) { it.baths }),
            CompareRow("Address", { it.address.ifBlank { "–" } }),
            CompareRow("Status", { it.status.label }),
            CompareRow("My rating", { Format.stars(it.rating) }, HomeQuery.bestIds(homes, Better.HIGHER) { h -> h.rating.takeIf { it > 0 }?.toDouble() }),
            CompareRow(
                "Checklist",
                { h -> HomeQuery.score(h, data.checklist).let { "${it.first} of ${it.second}" } },
                HomeQuery.bestIds(homes, Better.HIGHER) { HomeQuery.score(it, data.checklist).first.toDouble() },
            ),
        )
    data.checklist.forEach { item ->
        rows += CompareRow("· ${item.text}", { if (item.id in it.checkedItemIds) "✓ Yes" else "✗ No" })
    }
    rows += CompareRow("360 rooms", { h -> if (h.rooms.isEmpty()) "None" else h.rooms.joinToString(", ") { it.name } })
    rows += CompareRow("Pins in rooms", { it.pins.size.toString() })
    rows +=
        CompareRow("Visit", { h ->
            when {
                h.visit == null -> "Not planned"
                h.visit.atMillis < now -> "Was ${Format.dateTime(h.visit.atMillis)}"
                else -> Format.dateTime(h.visit.atMillis)
            }
        })
    rows += CompareRow("Notes", { it.notes.ifBlank { "–" }.take(140) })
    return rows
}

/** Rent and buy prices do not compare. Mark the best price only when all homes with a price have the same kind. */
private fun bestPrice(homes: List<Home>): Set<String> = bestSameKind(homes, Better.LOWER) { it.price?.toDouble() }

private fun bestSameKind(homes: List<Home>, better: Better, value: (Home) -> Double?): Set<String> {
    val kinds = homes.filter { value(it) != null }.map { it.priceKind }.toSet()
    return if (kinds.size == 1) HomeQuery.bestIds(homes, better, value) else emptySet()
}

@Composable
private fun LabelCell(text: String) {
    Box(
        Modifier.width(LABEL_WIDTH).fillMaxHeight().heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text, fontSize = 16.sp, color = Palette.muted, maxLines = 2)
    }
}

@Composable
private fun ValueCell(text: String, best: Boolean) {
    Box(
        Modifier.width(COLUMN_WIDTH).fillMaxHeight().heightIn(min = 52.dp).padding(6.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.fillMaxWidth()
                .background(if (best) Color(0x3334D399) else Color.Transparent, RoundedCornerShape(10.dp))
                .padding(6.dp)
        ) {
            Text(
                text,
                fontSize = 16.sp,
                color = if (best) Palette.good else Color.White,
                fontWeight = if (best) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 3,
            )
        }
    }
}

private fun stripe(index: Int): Color = if (index % 2 == 0) Color(0x14FFFFFF) else Color.Transparent
