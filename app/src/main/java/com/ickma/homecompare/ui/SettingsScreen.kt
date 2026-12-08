package com.ickma.homecompare.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ickma.homecompare.data.AreaUnit
import com.ickma.homecompare.data.ChecklistItem
import com.ickma.homecompare.data.DemoData
import com.ickma.homecompare.data.HomeRepository
import com.ickma.homecompare.io.ShareSheet
import com.ickma.homecompare.platform.PickerActivity
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextField

private val CURRENCIES = listOf("$", "€", "£", "¥", "₹")

/** Settings window: checklist items, units, backup and credits. */
@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    val data by HomeRepository.data.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text("Settings", fontSize = 32.sp, fontWeight = FontWeight.Bold)

        Section("Checklist items") {
            Text("Each home gets these items. Tick them in the home window.", fontSize = 15.sp, color = Palette.muted)
            data.checklist.forEachIndexed { index, item ->
                ChecklistRow(item, first = index == 0, last = index == data.checklist.lastIndex)
            }
            var newItem by remember { mutableStateOf("") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextField(
                    value = newItem,
                    onValueChange = { newItem = it.take(80) },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("New item, for example Bike storage") },
                )
                PrimaryButton(
                    "Add",
                    {
                        HomeRepository.addChecklistItem(newItem.trim())
                        newItem = ""
                    },
                    enabled = newItem.isNotBlank() && data.checklist.size < 30,
                )
            }
        }

        Section("Units") {
            FieldLabel("Size unit")
            SegmentRow(AreaUnit.entries, data.settings.areaUnit, { it.label }, {
                HomeRepository.setSettings(data.settings.copy(areaUnit = it))
            })
            Text("The app does not convert sizes that you already typed.", fontSize = 14.sp, color = Palette.faint)
            FieldLabel("Currency")
            SegmentRow(CURRENCIES, data.settings.currencySymbol, { it }, {
                HomeRepository.setSettings(data.settings.copy(currencySymbol = it))
            })
        }

        Section("Backup") {
            Text(
                "A backup is one .zip file with all homes, notes, visits and 360 photos. " +
                    "Keep it in a safe place, or move it to a new device.",
                fontSize = 15.sp,
                color = Palette.muted,
            )
            var confirmImport by remember { mutableStateOf(false) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("Save backup", { PickerActivity.start(context, PickerActivity.ACTION_EXPORT_BACKUP) })
                PlainButton("Load backup", { confirmImport = true })
                PlainButton("Share all as text", { ShareSheet.shareAll(context, data.homes, data) }, enabled = data.homes.isNotEmpty())
            }
            if (confirmImport) {
                Text(
                    "A loaded backup replaces all homes on this device. Save a backup first if you need the current data.",
                    fontSize = 15.sp,
                    color = Palette.warn,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DangerButton("Replace my data", {
                        confirmImport = false
                        PickerActivity.start(context, PickerActivity.ACTION_IMPORT_BACKUP)
                    })
                    PlainButton("Cancel", { confirmImport = false })
                }
            }
        }

        val demoCount = data.homes.count { it.isDemo }
        if (demoCount > 0) {
            Section("Demo homes") {
                Text("$demoCount demo homes show how the app works. Remove them when you add your own homes.", fontSize = 15.sp, color = Palette.muted)
                var confirm by remember { mutableStateOf(false) }
                if (!confirm) {
                    PlainButton("Remove demo homes", { confirm = true })
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DangerButton("Remove $demoCount demo homes", {
                            confirm = false
                            HomeRepository.deleteDemoHomes()
                        })
                        PlainButton("Cancel", { confirm = false })
                    }
                }
            }
        }

        Section("About") {
            Text("Home Compare keeps all data on this device. It sends nothing to a server.", fontSize = 15.sp, color = Palette.muted)
            Text("Demo 360 photos:", fontSize = 15.sp, color = Palette.muted)
            DemoData.credits.values.forEach { Text("· $it", fontSize = 14.sp, color = Palette.faint) }
        }
    }
}

@Composable
private fun ChecklistRow(item: ChecklistItem, first: Boolean, last: Boolean) {
    val generation by HomeRepository.generation.collectAsStateWithLifecycle()
    var text by remember(item.id, generation) { mutableStateOf(item.text) }
    var confirmDelete by remember(item.id) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        TextField(
            value = text,
            onValueChange = {
                text = it.take(80)
                if (text.isNotBlank()) HomeRepository.renameChecklistItem(item.id, text.trim())
            },
            modifier = Modifier.weight(1f),
        )
        PlainButton("▲", { HomeRepository.moveChecklistItem(item.id, up = true) }, Modifier.width(56.dp), enabled = !first)
        PlainButton("▼", { HomeRepository.moveChecklistItem(item.id, up = false) }, Modifier.width(56.dp), enabled = !last)
        if (!confirmDelete) {
            PlainButton("Delete", { confirmDelete = true })
        } else {
            DangerButton("Sure?", { HomeRepository.deleteChecklistItem(item.id) })
        }
    }
}
