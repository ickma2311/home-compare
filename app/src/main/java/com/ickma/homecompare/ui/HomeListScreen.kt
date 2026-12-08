package com.ickma.homecompare.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import android.util.Log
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ickma.homecompare.data.AppData
import com.ickma.homecompare.data.Format
import com.ickma.homecompare.data.Home
import com.ickma.homecompare.data.HomeFilter
import com.ickma.homecompare.data.HomeQuery
import com.ickma.homecompare.data.HomeRepository
import com.ickma.homecompare.data.HomeStatus
import com.ickma.homecompare.data.PriceKind
import com.ickma.homecompare.data.SortKey
import com.ickma.homecompare.data.TourState
import com.pico.spatial.ui.design.SearchField
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextField
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import kotlinx.coroutines.launch

private const val TAG = "HomeCompare/List"

/** Main window: all homes with search, filter, sort and favorites. */
@Composable
fun HomeListScreen(modifier: Modifier = Modifier) {
    val data by HomeRepository.data.collectAsStateWithLifecycle()
    val inRoom by TourState.inRoom.collectAsStateWithLifecycle()
    val target by TourState.target.collectAsStateWithLifecycle()
    val nav = LocalSpatialNavigator.current
    val scope = rememberCoroutineScope()

    // During a 360 tour the home list is minimized, so it does not cover the room. It comes back
    // when the user leaves the room, or taps "Home list" on the room panel.
    LaunchedEffect(nav) {
        // True from the first try to minimize. The result of the call is not used for the
        // restore: a restore of a window that shows is harmless.
        var minimizeTried = false
        fun minimize() {
            if (!HomeRepository.data.value.settings.minimizeListInTour) return
            minimizeTried = true
            val ok = runCatching { nav.minimizeWindowContainer() }.getOrDefault(false)
            Log.i(TAG, "Home list minimize for the tour: $ok")
        }
        fun restore(why: String) {
            minimizeTried = false
            val ok = runCatching { nav.restoreWindowContainer() }.getOrDefault(false)
            Log.i(TAG, "Home list restore ($why): $ok")
        }
        launch { TourState.listRequests.collect { restore("asked by the room panel") } }
        // A new tour from the list or a window while the user is in a room: hide the list again.
        launch { TourState.tourStarts.collect { if (TourState.inRoom.value) minimize() } }
        TourState.inRoom.collect { nowInRoom ->
            if (nowInRoom) minimize() else if (minimizeTried) restore("after the tour")
        }
    }

    var filter by remember { mutableStateOf(HomeFilter()) }
    var sort by remember { mutableStateOf(SortKey.RECENT) }
    var ascending by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    var maxPriceText by remember { mutableStateOf("") }

    val shown = remember(data, filter, sort, ascending) { HomeQuery.apply(data.homes, data.checklist, filter, sort, ascending) }

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Home Compare", fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Text(
                    "${data.homes.size} homes · ${data.homes.count { it.favorite }} favorites · " +
                        "${data.homes.count { it.visit != null && it.visit.atMillis > System.currentTimeMillis() }} visits planned",
                    fontSize = 16.sp,
                    color = Palette.muted,
                )
            }
            if (inRoom) PlainButton("Leave room", { scope.launch { Nav.leaveRoom() } })
            PlainButton("Compare", { Nav.openCompare(nav) }, enabled = data.homes.size >= 2)
            PlainButton("Settings", { Nav.openSettings(nav) })
            PrimaryButton("+ Add home", { Nav.openHome(nav, HomeRepository.addHome()) })
        }
        Spacer(Modifier.height(16.dp))
        val loadProblem by HomeRepository.loadProblem.collectAsStateWithLifecycle()
        loadProblem?.let { problem ->
            Row(
                Modifier.fillMaxWidth().background(Color(0x40F87171), RoundedCornerShape(16.dp)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(problem, fontSize = 16.sp, modifier = Modifier.weight(1f))
                PlainButton("Settings", { Nav.openSettings(nav) })
                PlainButton("Hide", { HomeRepository.clearLoadProblem() })
            }
            Spacer(Modifier.height(12.dp))
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SearchField(
                value = filter.text,
                onValueChange = { filter = filter.copy(text = it) },
                onSearch = {},
                modifier = Modifier.weight(1f),
                placeholder = { Text("Search name, address, notes") },
            )
            ChoiceButton("★ Favorites", filter.favoritesOnly, { filter = filter.copy(favoritesOnly = !filter.favoritesOnly) })
            ChoiceButton(if (showFilters) "Filters ▲" else "Filters ▼", filter.isActive && !showFilters, { showFilters = !showFilters })
        }

        if (showFilters) {
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier.fillMaxWidth().background(Palette.card, RoundedCornerShape(16.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FieldLabel("Status")
                    HomeStatus.entries.forEach { st ->
                        ChoiceButton(st.label, st in filter.statuses, {
                            filter = filter.copy(statuses = if (st in filter.statuses) filter.statuses - st else filter.statuses + st)
                        })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FieldLabel("Type")
                    ChoiceButton("All", filter.priceKind == null, { filter = filter.copy(priceKind = null) })
                    PriceKind.entries.forEach { k -> ChoiceButton(k.label, filter.priceKind == k, { filter = filter.copy(priceKind = k) }) }
                    Spacer(Modifier.width(16.dp))
                    FieldLabel("Beds at least")
                    listOf(null, 0, 1, 2, 3).forEach { b ->
                        ChoiceButton(b?.let { if (it == 0) "Studio" else "$it" } ?: "Any", filter.minBeds == b, { filter = filter.copy(minBeds = b) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FieldLabel("Max price (${data.settings.currencySymbol})")
                    TextField(
                        value = maxPriceText,
                        onValueChange = { t ->
                            maxPriceText = t.filter { it.isDigit() }.take(10)
                            filter = filter.copy(maxPrice = maxPriceText.toLongOrNull())
                        },
                        modifier = Modifier.width(200.dp),
                        placeholder = { Text("No limit") },
                    )
                    Spacer(Modifier.weight(1f))
                    PlainButton("Clear filters", {
                        filter = HomeFilter()
                        maxPriceText = ""
                    }, enabled = filter.isActive)
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldLabel("Sort")
            SortKey.entries.forEach { k ->
                ChoiceButton(k.label, sort == k, {
                    if (sort == k) ascending = !ascending
                    else {
                        sort = k
                        ascending = k == SortKey.PRICE || k == SortKey.PRICE_PER_SIZE || k == SortKey.VISIT
                    }
                })
            }
            Text(if (ascending) "↑" else "↓", fontSize = 22.sp)
        }
        Spacer(Modifier.height(14.dp))

        if (shown.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        if (data.homes.isEmpty()) "No homes yet. Add a home, then add 360 photos of its rooms."
                        else "No home matches the search and filters.",
                        fontSize = 20.sp,
                    )
                    if (data.homes.isEmpty()) PrimaryButton("+ Add home", { Nav.openHome(nav, HomeRepository.addHome()) })
                    else PlainButton("Clear search and filters", {
                        filter = HomeFilter()
                        maxPriceText = ""
                    })
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(380.dp),
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(shown, key = { it.id }) { home ->
                    HomeCard(
                        home = home,
                        data = data,
                        touring = inRoom && target?.homeId == home.id,
                        onOpen = { Nav.openHome(nav, home.id) },
                        onTour = { scope.launch { Nav.tour(nav, home.id, null) } },
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeCard(home: Home, data: AppData, touring: Boolean, onOpen: () -> Unit, onTour: () -> Unit) {
    val s = data.settings
    val (done, total) = HomeQuery.score(home, data.checklist)
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .background(if (touring) Palette.accentSoft else Palette.card, RoundedCornerShape(24.dp))
                .clickable(onClick = onOpen)
                .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                home.title,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            ChoiceButton(if (home.favorite) "★" else "☆", home.favorite, { HomeRepository.toggleFavorite(home.id) })
        }
        Text(Format.price(home, s), fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Text(Format.facts(home, s), fontSize = 16.sp, color = Palette.muted)
        if (home.address.isNotBlank()) Text(home.address, fontSize = 15.sp, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatusTag(home.status)
            Text("Checklist $done/$total", fontSize = 15.sp)
            Text(Format.stars(home.rating), fontSize = 15.sp, color = if (home.rating > 0) Palette.star else Palette.faint)
        }
        Text(
            when {
                home.visit != null -> "Visit: ${Format.dateTime(home.visit.atMillis)}"
                else -> "No visit planned"
            },
            fontSize = 15.sp,
            color = if (home.visit != null && home.visit.atMillis > System.currentTimeMillis()) Palette.good else Palette.faint,
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (home.rooms.isEmpty()) {
                Text("No 360 photos yet", fontSize = 15.sp, color = Palette.faint, modifier = Modifier.weight(1f))
            } else {
                PrimaryButton(if (touring) "Touring now" else "Tour ${home.rooms.size} room${if (home.rooms.size > 1) "s" else ""} in 360", onTour)
                Spacer(Modifier.weight(1f))
            }
            PlainButton("Open", onOpen)
        }
    }
}

@Composable
fun StatusTag(status: HomeStatus) {
    val color =
        when (status) {
            HomeStatus.TO_VISIT -> Palette.accent
            HomeStatus.VISITED -> Palette.warn
            HomeStatus.APPLIED -> Palette.good
            HomeStatus.NOT_FOR_ME -> Palette.danger
        }
    Text(
        status.label,
        fontSize = 14.sp,
        color = Color.White,
        modifier = Modifier.background(color.copy(alpha = 0.55f), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 2.dp),
    )
}
