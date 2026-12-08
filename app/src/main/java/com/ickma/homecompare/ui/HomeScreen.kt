package com.ickma.homecompare.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ickma.homecompare.data.AppData
import com.ickma.homecompare.data.DemoData
import com.ickma.homecompare.data.Format
import com.ickma.homecompare.data.Home
import com.ickma.homecompare.data.HomeQuery
import com.ickma.homecompare.data.HomeRepository
import com.ickma.homecompare.data.HomeStatus
import com.ickma.homecompare.data.PriceKind
import com.ickma.homecompare.io.ExternalActions
import com.ickma.homecompare.io.ShareSheet
import com.ickma.homecompare.platform.PickerActivity
import com.pico.spatial.ui.design.Checkbox
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextArea
import com.pico.spatial.ui.design.TextField
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import kotlinx.coroutines.launch

private enum class HomeTab(val label: String) {
    DETAILS("Details"),
    ROOMS("360 rooms"),
    CHECK("Checklist & notes"),
    VISIT("Visit"),
}

/** Window for one home. Changes save at once. */
@Composable
fun HomeScreen(homeId: String?, modifier: Modifier = Modifier) {
    val data by HomeRepository.data.collectAsStateWithLifecycle()
    val nav = LocalSpatialNavigator.current
    val home = data.home(homeId)
    var tab by remember(homeId) { mutableStateOf(HomeTab.DETAILS) }

    Column(modifier = modifier.fillMaxSize().padding(28.dp)) {
        if (home == null) {
            Text("This home was deleted.", fontSize = 22.sp)
            Spacer(Modifier.height(12.dp))
            PlainButton("Close window", { homeId?.let { Nav.closeHome(nav, it) } })
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(home.title.ifBlank { "Untitled home" }, fontSize = 30.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text("${Format.price(home, data.settings)} · ${Format.facts(home, data.settings)}", fontSize = 16.sp, color = Palette.muted)
            }
            ChoiceButton(if (home.favorite) "★ Favorite" else "☆ Favorite", home.favorite, { HomeRepository.toggleFavorite(home.id) })
        }
        Spacer(Modifier.height(12.dp))
        SegmentRow(HomeTab.entries, tab, { it.label }, { tab = it })
        Spacer(Modifier.height(12.dp))
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (tab) {
                HomeTab.DETAILS -> DetailsTab(home, data)
                HomeTab.ROOMS -> RoomsTab(home)
                HomeTab.CHECK -> ChecklistTab(home, data)
                HomeTab.VISIT -> VisitTab(home)
            }
        }
    }
}

@Composable
private fun TextInput(label: String, initial: String, key: Any, placeholder: String = "", digits: Boolean = false, decimal: Boolean = false, onChange: (String) -> Unit) {
    // After a backup load the stored value is new: drop what the field holds.
    val generation by HomeRepository.generation.collectAsStateWithLifecycle()
    var text by remember(key, generation) { mutableStateOf(initial) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FieldLabel(label)
        TextField(
            value = text,
            onValueChange = { raw ->
                val t =
                    when {
                        digits -> raw.filter { it.isDigit() }.take(12)
                        decimal -> raw.filter { it.isDigit() || it == '.' }.let { s -> val i = s.indexOf('.'); if (i < 0) s else s.substring(0, i + 1) + s.substring(i + 1).replace(".", "") }.take(12)
                        else -> raw.take(500)
                    }
                text = t
                onChange(t)
            },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(placeholder) },
        )
    }
}

@Composable
private fun DetailsTab(home: Home, data: AppData) {
    val context = LocalContext.current
    val nav = LocalSpatialNavigator.current
    var confirmDelete by remember(home.id) { mutableStateOf(false) }
    val unit = data.settings.areaUnit.label

    Section("Basics") {
        TextInput("Name", home.title, home.id to "title", "Example: 2-bed on Pine Street") { v -> HomeRepository.updateHome(home.id) { it.copy(title = v) } }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldLabel("Type")
            PriceKind.entries.forEach { k -> ChoiceButton(k.label, home.priceKind == k, { HomeRepository.updateHome(home.id) { it.copy(priceKind = k) } }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                TextInput(if (home.priceKind == PriceKind.RENT) "Rent per month (${data.settings.currencySymbol})" else "Price (${data.settings.currencySymbol})", home.price?.toString() ?: "", home.id to "price", "Number", digits = true) { v ->
                    HomeRepository.updateHome(home.id) { it.copy(price = v.toLongOrNull()) }
                }
            }
            Column(Modifier.weight(1f)) {
                TextInput("Size ($unit)", home.size?.let { Format.trim(it) } ?: "", home.id to "size", "Number", decimal = true) { v ->
                    HomeRepository.updateHome(home.id) { it.copy(size = v.toDoubleOrNull()) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                TextInput("Bedrooms (0 = studio)", home.beds?.toString() ?: "", home.id to "beds", "Number", digits = true) { v ->
                    HomeRepository.updateHome(home.id) { it.copy(beds = v.toIntOrNull()?.coerceAtMost(50)) }
                }
            }
            Column(Modifier.weight(1f)) {
                TextInput("Bathrooms", home.baths?.let { Format.trim(it) } ?: "", home.id to "baths", "Number", decimal = true) { v ->
                    HomeRepository.updateHome(home.id) { it.copy(baths = v.toDoubleOrNull()) }
                }
            }
        }
        Text("Price per size: ${Format.pricePerSize(home, data.settings)}", fontSize = 15.sp, color = Palette.muted)
    }
    Section("Where and source") {
        TextInput("Address", home.address, home.id to "address", "Street, city") { v -> HomeRepository.updateHome(home.id) { it.copy(address = v) } }
        TextInput("Listing link", home.listingUrl, home.id to "url", "https://…") { v -> HomeRepository.updateHome(home.id) { it.copy(listingUrl = v) } }
        if (home.listingUrl.isNotBlank()) PlainButton("Open listing", { ExternalActions.openUrl(context, home.listingUrl) })
        TextInput("Short description", home.summary, home.id to "summary", "What is special about this home") { v -> HomeRepository.updateHome(home.id) { it.copy(summary = v) } }
    }
    Section("Status") {
        SegmentRow(HomeStatus.entries, home.status, { it.label }, { HomeRepository.setStatus(home.id, it) })
    }
    Section("Delete") {
        if (!confirmDelete) DangerButton("Delete this home", { confirmDelete = true })
        else
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Delete \"${home.title}\" and its photos?", fontSize = 16.sp)
                DangerButton("Yes, delete", {
                    HomeRepository.deleteHome(home.id)
                    Nav.closeHome(nav, home.id)
                })
                PlainButton("Cancel", { confirmDelete = false })
            }
    }
}

@Composable
private fun RoomsTab(home: Home) {
    val context = LocalContext.current
    val nav = LocalSpatialNavigator.current
    val scope = rememberCoroutineScope()
    var newRoomName by remember(home.id) { mutableStateOf("") }

    Section("Add a 360 photo") {
        Text(
            "Use a 360 photo (2 times as wide as high) from a 360 camera or a phone app. Each photo is one room.",
            fontSize = 15.sp,
            color = Palette.muted,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextField(
                value = newRoomName,
                onValueChange = { newRoomName = it.take(60) },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Room name, for example Kitchen") },
            )
            PrimaryButton("Choose photo", {
                PickerActivity.start(context, PickerActivity.ACTION_IMPORT_PANORAMA, home.id, newRoomName.trim())
                newRoomName = ""
            })
        }
    }
    if (home.rooms.isEmpty()) {
        Text("No rooms yet.", fontSize = 16.sp, color = Palette.faint)
    }
    home.rooms.forEachIndexed { i, room ->
        Section("Room ${i + 1}") {
            TextInput("Name", room.name, room.id, "Room name") { v -> HomeRepository.renameRoom(home.id, room.id, v) }
            val roomPins = home.pins.filter { it.roomId == room.id }
            val pins = roomPins.size
            Text("$pins pin${if (pins == 1) "" else "s"} in this room" + (DemoData.credits[room.panorama]?.let { " · Photo: $it" } ?: ""), fontSize = 14.sp, color = Palette.faint)
            roomPins.forEachIndexed { n, pin ->
                var confirmPin by remember(pin.id) { mutableStateOf(false) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        TextInput("Pin ${n + 1}", pin.text, pin.id, "What is here?") { v -> HomeRepository.updatePin(home.id, pin.id) { it.copy(text = v) } }
                    }
                    if (!confirmPin) {
                        PlainButton("Delete pin", { confirmPin = true })
                    } else {
                        DangerButton("Delete", { HomeRepository.deletePin(home.id, pin.id) })
                        PlainButton("Cancel", { confirmPin = false })
                    }
                }
            }
            var confirmDelete by remember(room.id) { mutableStateOf(false) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PrimaryButton("Tour", { scope.launch { Nav.tour(nav, home.id, room.id) } })
                PlainButton("Turn ⟲", { HomeRepository.turnRoom(home.id, room.id, -30f) })
                PlainButton("Turn ⟳", { HomeRepository.turnRoom(home.id, room.id, 30f) })
                PlainButton("▲", { HomeRepository.moveRoom(home.id, room.id, up = true) }, enabled = i > 0)
                PlainButton("▼", { HomeRepository.moveRoom(home.id, room.id, up = false) }, enabled = i < home.rooms.size - 1)
                Spacer(Modifier.weight(1f))
                if (!confirmDelete) PlainButton("Delete room", { confirmDelete = true })
            }
            if (confirmDelete) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Delete ${room.name}, its photo and its $pins pins?", fontSize = 16.sp, color = Palette.warn, modifier = Modifier.weight(1f))
                    DangerButton("Delete", {
                        confirmDelete = false
                        HomeRepository.deleteRoom(home.id, room.id)
                    })
                    PlainButton("Cancel", { confirmDelete = false })
                }
            }
        }
    }
}

@Composable
private fun ChecklistTab(home: Home, data: AppData) {
    val context = LocalContext.current
    val nav = LocalSpatialNavigator.current
    val (done, total) = HomeQuery.score(home, data.checklist)
    val generation by HomeRepository.generation.collectAsStateWithLifecycle()
    var notes by remember(home.id, generation) { mutableStateOf(home.notes) }

    Section("My rating") {
        StarRating(home.rating, { HomeRepository.setRating(home.id, it) })
    }
    Section("Checklist: $done of $total") {
        if (data.checklist.isEmpty()) Text("The checklist is empty. Add items in Settings.", fontSize = 15.sp, color = Palette.faint)
        data.checklist.forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = item.id in home.checkedItemIds, onCheckedChange = { HomeRepository.setChecked(home.id, item.id, it) })
                Spacer(Modifier.width(12.dp))
                Text(item.text, fontSize = 18.sp)
            }
        }
        PlainButton("Edit checklist items", { Nav.openSettings(nav) })
    }
    Section("My notes") {
        TextArea(
            value = notes,
            onValueChange = {
                notes = it.take(5000)
                HomeRepository.setNotes(home.id, notes)
            },
            modifier = Modifier.fillMaxWidth().height(200.dp),
            placeholder = { Text("Example: small window in the bedroom, no outlet near the desk") },
        )
        val pins = home.pins.filter { it.text.isNotBlank() }
        if (pins.isNotEmpty()) {
            FieldLabel("Pins in the rooms")
            pins.forEach { p ->
                val room = home.rooms.firstOrNull { it.id == p.roomId }?.name ?: "Room"
                Text("• $room: ${p.text}", fontSize = 16.sp)
            }
        }
    }
    PlainButton("Share summary", { ShareSheet.shareHome(context, home, data) })
}

@Composable
private fun VisitTab(home: Home) {
    VisitEditor(home)
}
