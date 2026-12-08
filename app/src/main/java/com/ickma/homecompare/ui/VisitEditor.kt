package com.ickma.homecompare.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ickma.homecompare.data.Format
import com.ickma.homecompare.data.Home
import com.ickma.homecompare.data.HomeRepository
import com.ickma.homecompare.data.TourState
import com.ickma.homecompare.data.Visit
import com.ickma.homecompare.io.ExternalActions
import com.ickma.homecompare.io.VisitReminders
import com.ickma.homecompare.platform.PickerActivity
import com.pico.spatial.ui.design.DatePicker
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextField
import com.pico.spatial.ui.design.rememberDatePickerState
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

private val REMINDER_CHOICES: List<Int?> = listOf(null, 30, 60, 120, 24 * 60)

private fun reminderLabel(m: Int?): String =
    when (m) {
        null -> "No reminder"
        in 0 until 60 -> "$m min before"
        24 * 60 -> "1 day before"
        else -> "${m / 60} h before"
    }

/** Joins the picker date (UTC midnight, like Material date pickers) and a local time. */
fun visitMillis(pickerDateUtcMillis: Long, hour: Int, minute: Int, zone: ZoneId = ZoneId.systemDefault()): Long {
    val date = Instant.ofEpochMilli(pickerDateUtcMillis).atZone(ZoneOffset.UTC).toLocalDate()
    return LocalDateTime.of(date, LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()
}

private fun toPickerDate(millis: Long): Long {
    val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    return date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
}

/** Plan a visit: date, time, agent contact, reminder. */
@Composable
fun VisitEditor(home: Home) {
    val context = LocalContext.current
    val current = home.visit
    val startMillis =
        current?.atMillis
            ?: LocalDate.now().plusDays(1).atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val startTime = Instant.ofEpochMilli(startMillis).atZone(ZoneId.systemDefault()).toLocalTime()

    val dateState = rememberDatePickerState(initialSelectedDateMillis = toPickerDate(startMillis))
    var hour by remember(home.id, current) { mutableIntStateOf(startTime.hour) }
    var minute by remember(home.id, current) { mutableIntStateOf(startTime.minute - startTime.minute % 15) }
    var name by remember(home.id, current) { mutableStateOf(current?.contactName ?: "") }
    var phone by remember(home.id, current) { mutableStateOf(current?.phone ?: "") }
    var email by remember(home.id, current) { mutableStateOf(current?.email ?: "") }
    var note by remember(home.id, current) { mutableStateOf(current?.note ?: "") }
    var reminder by remember(home.id, current) { mutableStateOf<Int?>(if (current == null) 60 else current.reminderMinutesBefore) }

    // Typed text that is not saved yet. A 360 tour does not close this window while it is there.
    val unsaved =
        name != (current?.contactName ?: "") || phone != (current?.phone ?: "") ||
            email != (current?.email ?: "") || note != (current?.note ?: "")
    DisposableEffect(home.id, unsaved) {
        TourState.setUnsavedDraft(home.id, unsaved)
        onDispose { TourState.setUnsavedDraft(home.id, false) }
    }

    Section(if (current == null) "Plan a visit" else "Visit: ${Format.dateTime(current.atMillis)}") {
        Text(
            "Save the date and time that you agreed with the agent. Home Compare reminds you before the visit.",
            fontSize = 15.sp,
            color = Palette.muted,
        )
        DatePicker(onDateSelected = {}, state = dateState)
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FieldLabel("Time")
            PlainButton("−1 h", { hour = (hour + 23) % 24 })
            PlainButton("−15 min", {
                val m = hour * 60 + minute - 15
                val t = (m + 24 * 60) % (24 * 60)
                hour = t / 60
                minute = t % 60
            })
            Text(String.format("%02d:%02d", hour, minute), fontSize = 26.sp, fontWeight = FontWeight.Bold)
            PlainButton("+15 min", {
                val t = (hour * 60 + minute + 15) % (24 * 60)
                hour = t / 60
                minute = t % 60
            })
            PlainButton("+1 h", { hour = (hour + 1) % 24 })
        }
        // Scrolls sideways: in a narrow window the last chip was squeezed into a thin pill (0.2.0).
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FieldLabel("Reminder")
            REMINDER_CHOICES.forEach { m -> ChoiceButton(reminderLabel(m), reminder == m, { reminder = m }) }
        }
    }
    Section("Agent contact") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FieldLabel("Name")
            TextField(value = name, onValueChange = { name = it.take(100) }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Agent or landlord") })
            FieldLabel("Phone")
            TextField(value = phone, onValueChange = { phone = it.filter { c -> c.isDigit() || c in "+-() " }.take(30) }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("+1 555 0100") })
            FieldLabel("Email")
            TextField(value = email, onValueChange = { email = it.trim().take(120) }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("agent@example.com") })
            FieldLabel("Note")
            TextField(value = note, onValueChange = { note = it.take(300) }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Example: ring bell 3B, bring ID") })
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        PrimaryButton(if (current == null) "Save visit" else "Update visit", {
            val pickerDate = dateState.selectedDateMillis ?: toPickerDate(startMillis)
            val at = visitMillis(pickerDate, hour, minute)
            val visit = Visit(at, name.trim(), phone.trim(), email.trim(), note.trim(), reminder)
            HomeRepository.setVisit(home.id, visit)
            val now = System.currentTimeMillis()
            when {
                at < now -> ExternalActions.toast(context, "Visit saved. This time is in the past.")
                VisitReminders.reminderTooLate(home.copy(visit = visit), now) ->
                    ExternalActions.toast(context, "Visit saved. The reminder time is already past, so no reminder will come.")
                reminder != null && !VisitReminders.canNotify(context) ->
                    PickerActivity.start(context, PickerActivity.ACTION_NOTIFICATIONS)
                else -> ExternalActions.toast(context, "Visit saved: ${Format.dateTime(at)}")
            }
        })
        if (current != null) DangerButton("Remove visit", { HomeRepository.setVisit(home.id, null) })
    }
    if (current != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlainButton("Add to calendar", { ExternalActions.addToCalendar(context, home) })
            if (current.phone.isNotBlank()) PlainButton("Call", { ExternalActions.dial(context, current.phone) })
            if (current.email.isNotBlank()) PlainButton("Email", { ExternalActions.email(context, current.email, "Visit: ${home.title}") })
        }
    }
}

