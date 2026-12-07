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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ickma.homecompare.data.DEFAULT_CHECKLIST
import com.ickma.homecompare.data.HomeCatalog
import com.ickma.homecompare.data.NotesStore
import com.pico.spatial.ui.design.Checkbox
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextArea

/** Notes window for one home: free text and a checklist. Saved on the device at each change. */
@Composable
fun NotesWindow(homeId: String?, modifier: Modifier = Modifier) {
    val home = HomeCatalog.find(homeId) ?: HomeCatalog.homes.first()
    val all by NotesStore.notes.collectAsStateWithLifecycle()
    val notes = all[home.id]
    var text by remember(home.id) { mutableStateOf(NotesStore.notesFor(home.id).text) }

    Column(modifier = modifier.fillMaxSize().padding(32.dp)) {
        Text("Notes", fontSize = 18.sp)
        Text(home.title, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Text("${home.priceLabel} · ${home.sizeLabel}", fontSize = 18.sp)
        Spacer(Modifier.height(20.dp))

        Text("Checklist", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        DEFAULT_CHECKLIST.forEach { item ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = notes?.checks?.get(item) == true,
                    onCheckedChange = { NotesStore.setCheck(home.id, item, it) },
                )
                Spacer(Modifier.width(12.dp))
                Text(item, fontSize = 18.sp)
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("My notes", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        TextArea(
            value = text,
            onValueChange = {
                text = it
                NotesStore.setText(home.id, it)
            },
            modifier = Modifier.fillMaxWidth().height(220.dp),
            placeholder = { Text("Example: small window in the bedroom, no outlet near the desk") },
        )
        Spacer(Modifier.height(8.dp))
        Text("Saved on this device.", fontSize = 14.sp)
    }
}
