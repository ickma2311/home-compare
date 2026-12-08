package com.ickma.homecompare.data

import android.content.Context
import android.util.Log
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The one source of app data. All windows and the room run in one process and observe [data], so
 * a change in one window shows in all windows at once. Each change is saved to
 * `files/home_compare.json` on a background thread (latest state wins, written to a temp file and
 * then renamed).
 */
object HomeRepository {
    private const val TAG = "HomeCompare/Repo"
    const val DATA_FILE = "home_compare.json"
    const val PANORAMA_DIR = "panoramas"

    private val _data = MutableStateFlow(AppData())
    val data: StateFlow<AppData> = _data.asStateFlow()

    /** Goes up by 1 when all data is replaced (backup load). Text fields use it to drop old input. */
    private val _generation = MutableStateFlow(0)
    val generation: StateFlow<Int> = _generation.asStateFlow()

    /**
     * Set when the saved data file could not be read at start. The app then shows demo data and
     * does not write over the file until the user changes something. A copy stays in [badCopy].
     */
    private val _loadProblem = MutableStateFlow<String?>(null)
    val loadProblem: StateFlow<String?> = _loadProblem.asStateFlow()

    /** Scope for work that must finish even when a window or activity closes. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var filesDir: File? = null
    private var appContext: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val saveRequests = Channel<Unit>(Channel.CONFLATED)

    /** Listeners for side effects (visit reminders). Called on the thread of the change. */
    var onVisitChanged: ((Context, Home) -> Unit)? = null
    var onHomeDeleted: ((Context, String) -> Unit)? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        val dir = context.filesDir
        filesDir = dir
        File(dir, PANORAMA_DIR).mkdirs()
        val file = File(dir, DATA_FILE)
        var saveNow = true
        _data.value =
            if (file.exists()) {
                try {
                    JsonCodec.decode(file.readText())
                } catch (e: Exception) {
                    // Keep every bad file (with a time stamp) so that no data is lost.
                    val copy = File(dir, "$DATA_FILE.bad-${System.currentTimeMillis()}")
                    runCatching { file.copyTo(copy, overwrite = false) }
                    Log.e(TAG, "Cannot read $DATA_FILE, kept a copy as ${copy.name}", e)
                    _loadProblem.value =
                        "Your saved homes could not be read (${e.message ?: "unknown error"}). " +
                            "The app shows demo homes. A copy of the old file is kept. Load a backup to restore your homes."
                    saveNow = false
                    DemoData.create(System.currentTimeMillis())
                }
            } else {
                // First start of this version. Keep the notes of version 0.1.0, if any.
                val legacy = context.getSharedPreferences(LegacyNotes.PREFS, Context.MODE_PRIVATE)
                LegacyNotes.merge(DemoData.create(System.currentTimeMillis()), legacy.getString(LegacyNotes.KEY, null))
            }
        scope.launch {
            for (ignored in saveRequests) writeNow()
        }
        if (saveNow) {
            requestSave()
            // Only when the data is real: after a read failure the old data still needs its photos.
            scope.launch { deleteUnusedPhotos() }
        }
    }

    /** Removes photo files that no room uses (for example after an import that stopped half way). */
    private fun deleteUnusedPhotos() {
        val dir = File(filesDir ?: return, PANORAMA_DIR)
        val used = _data.value.homes.flatMap { h -> h.rooms.mapNotNull { panoramaFile(it.panorama)?.name } }.toSet()
        val cutoff = System.currentTimeMillis() - 10 * 60_000L // Do not touch a file that an import writes now.
        dir.listFiles()?.filter { it.isFile && it.name !in used && it.lastModified() < cutoff }?.forEach {
            Log.i(TAG, "Deleting unused photo ${it.name}")
            it.delete()
        }
    }

    fun clearLoadProblem() {
        _loadProblem.value = null
    }

    /** The photo file of a `file:` reference. Null for assets and for any path outside the photo folder. */
    fun panoramaFile(ref: String): File? {
        if (!ref.startsWith("file:") || !JsonCodec.isSafePanorama(ref)) return null
        val dir = filesDir ?: return null
        val photoDir = File(dir, PANORAMA_DIR).canonicalFile
        val file = File(dir, ref.removePrefix("file:")).canonicalFile
        return if (file.parentFile == photoDir) file else null
    }

    fun newPanoramaRef(): Pair<String, File> {
        val name = "${UUID.randomUUID()}.jpg"
        val dir = File(filesDir ?: error("Repository not ready"), PANORAMA_DIR).apply { mkdirs() }
        return "file:$PANORAMA_DIR/$name" to File(dir, name)
    }

    private fun requestSave() {
        saveRequests.trySend(Unit)
    }

    private fun writeNow() {
        val dir = filesDir ?: return
        val text = JsonCodec.encode(_data.value)
        val tmp = File(dir, "$DATA_FILE.tmp")
        runCatching {
                // Write, flush to disk, then rename: a crash leaves either the old or the new file.
                java.io.FileOutputStream(tmp).use { out ->
                    out.write(text.toByteArray(Charsets.UTF_8))
                    out.fd.sync()
                }
                if (!tmp.renameTo(File(dir, DATA_FILE))) error("Cannot rename ${tmp.name}")
            }
            .onFailure { Log.e(TAG, "Save failed", it) }
    }

    private fun now() = System.currentTimeMillis()

    private fun newId(prefix: String) = "$prefix-${UUID.randomUUID().toString().take(8)}"

    private fun change(transform: (AppData) -> AppData) {
        _data.update(transform)
        requestSave()
    }

    private fun editHome(id: String, transform: (Home) -> Home) = change { d ->
        d.copy(homes = d.homes.map { if (it.id == id) transform(it).copy(updatedAt = now()) else it })
    }

    // Homes

    /** Makes a new empty home and returns its id. */
    fun addHome(): String {
        val id = newId("home")
        val t = now()
        change { d -> d.copy(homes = listOf(Home(id = id, title = "New home", createdAt = t, updatedAt = t)) + d.homes) }
        return id
    }

    fun updateHome(id: String, transform: (Home) -> Home) = editHome(id, transform)

    fun deleteHome(id: String) {
        val home = _data.value.home(id) ?: return
        change { d -> d.copy(homes = d.homes.filterNot { it.id == id }) }
        home.rooms.forEach { deletePanoramaIfUnused(it.panorama) }
        appContext?.let { ctx -> onHomeDeleted?.invoke(ctx, id) }
    }

    fun deleteDemoHomes() {
        _data.value.homes.filter { it.isDemo }.forEach { deleteHome(it.id) }
    }

    fun toggleFavorite(id: String) = editHome(id) { it.copy(favorite = !it.favorite) }

    fun setStatus(id: String, status: HomeStatus) = editHome(id) { it.copy(status = status) }

    fun setRating(id: String, rating: Int) = editHome(id) { it.copy(rating = rating.coerceIn(0, 5)) }

    fun setNotes(id: String, text: String) = editHome(id) { it.copy(notes = text) }

    fun setChecked(id: String, itemId: String, checked: Boolean) = editHome(id) {
        it.copy(checkedItemIds = if (checked) it.checkedItemIds + itemId else it.checkedItemIds - itemId)
    }

    // Rooms

    fun addRoom(homeId: String, name: String, panoramaRef: String): String {
        val roomId = newId("room")
        editHome(homeId) { it.copy(rooms = it.rooms + Room(id = roomId, name = name, panorama = panoramaRef)) }
        return roomId
    }

    fun renameRoom(homeId: String, roomId: String, name: String) = editHome(homeId) { h ->
        h.copy(rooms = h.rooms.map { if (it.id == roomId) it.copy(name = name) else it })
    }

    fun turnRoom(homeId: String, roomId: String, deltaDeg: Float) = editHome(homeId) { h ->
        h.copy(rooms = h.rooms.map { if (it.id == roomId) it.copy(yawOffsetDeg = normalizeYaw(it.yawOffsetDeg + deltaDeg)) else it })
    }

    fun moveRoom(homeId: String, roomId: String, up: Boolean) = editHome(homeId) { h ->
        val i = h.rooms.indexOfFirst { it.id == roomId }
        val j = if (up) i - 1 else i + 1
        if (i < 0 || j !in h.rooms.indices) h
        else h.copy(rooms = h.rooms.toMutableList().also { val r = it[i]; it[i] = it[j]; it[j] = r })
    }

    fun deleteRoom(homeId: String, roomId: String) {
        val room = _data.value.home(homeId)?.rooms?.firstOrNull { it.id == roomId } ?: return
        editHome(homeId) { h ->
            h.copy(rooms = h.rooms.filterNot { it.id == roomId }, pins = h.pins.filterNot { it.roomId == roomId })
        }
        deletePanoramaIfUnused(room.panorama)
    }

    private fun deletePanoramaIfUnused(ref: String) {
        val stillUsed = _data.value.homes.any { h -> h.rooms.any { it.panorama == ref } }
        if (!stillUsed) panoramaFile(ref)?.delete()
    }

    // Pins

    fun addPin(homeId: String, roomId: String, yawDeg: Float, pitchDeg: Float): String {
        val pinId = newId("pin")
        editHome(homeId) {
            it.copy(pins = it.pins + Pin(pinId, roomId, normalizeYaw(yawDeg), pitchDeg.coerceIn(-80f, 80f), ""))
        }
        return pinId
    }

    fun updatePin(homeId: String, pinId: String, transform: (Pin) -> Pin) = editHome(homeId) { h ->
        h.copy(
            pins =
                h.pins.map {
                    if (it.id == pinId) transform(it).let { p -> p.copy(yawDeg = normalizeYaw(p.yawDeg), pitchDeg = p.pitchDeg.coerceIn(-80f, 80f)) }
                    else it
                }
        )
    }

    fun deletePin(homeId: String, pinId: String) = editHome(homeId) { h -> h.copy(pins = h.pins.filterNot { it.id == pinId }) }

    // Visits

    fun setVisit(homeId: String, visit: Visit?) {
        editHome(homeId) { it.copy(visit = visit) }
        val ctx = appContext ?: return
        _data.value.home(homeId)?.let { onVisitChanged?.invoke(ctx, it) }
    }

    // Checklist and settings

    fun addChecklistItem(text: String) = change { d ->
        d.copy(checklist = d.checklist + ChecklistItem(newId("c"), text.trim()))
    }

    fun renameChecklistItem(itemId: String, text: String) = change { d ->
        d.copy(checklist = d.checklist.map { if (it.id == itemId) it.copy(text = text) else it })
    }

    fun deleteChecklistItem(itemId: String) = change { d ->
        d.copy(
            checklist = d.checklist.filterNot { it.id == itemId },
            homes = d.homes.map { it.copy(checkedItemIds = it.checkedItemIds - itemId) },
        )
    }

    fun moveChecklistItem(itemId: String, up: Boolean) = change { d ->
        val i = d.checklist.indexOfFirst { it.id == itemId }
        val j = if (up) i - 1 else i + 1
        if (i < 0 || j !in d.checklist.indices) d
        else d.copy(checklist = d.checklist.toMutableList().also { val x = it[i]; it[i] = it[j]; it[j] = x })
    }

    fun setSettings(settings: Settings) = change { it.copy(settings = settings) }

    /** Replaces all data (backup import). Old photo files that the new data does not use are deleted. */
    fun replaceAll(newData: AppData) {
        val old = _data.value
        change { newData }
        _generation.update { it + 1 }
        _loadProblem.value = null
        val used = newData.homes.flatMap { h -> h.rooms.map { it.panorama } }.toSet()
        old.homes.flatMap { h -> h.rooms.map { it.panorama } }.filterNot { it in used }.forEach { panoramaFile(it)?.delete() }
        val ctx = appContext ?: return
        old.homes.forEach { onHomeDeleted?.invoke(ctx, it.id) }
        newData.homes.forEach { onVisitChanged?.invoke(ctx, it) }
    }

    fun normalizeYaw(deg: Float): Float = Direction.normalizeYaw(deg)
}
