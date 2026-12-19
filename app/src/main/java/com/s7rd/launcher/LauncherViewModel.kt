package com.s7rd.launcher

import android.app.Application
import android.content.Context
import android.content.pm.LauncherApps
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

const val MAX_DOCK = 5
private const val MAX_RECENTS = 8

class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    val repo = AppRepository(app)
    private val prefs = app.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    private val hiddenKeys = MutableStateFlow(readList(KEY_HIDDEN).toSet())
    /** Apps shown in the drawer (hidden apps removed). */
    val apps: StateFlow<List<AppEntry>> = combine(_apps, hiddenKeys) { a, h -> a.filter { it.key !in h } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val hiddenApps: StateFlow<List<AppEntry>> = combine(_apps, hiddenKeys) { a, h -> a.filter { it.key in h } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val lockedKeys = MutableStateFlow(readList(KEY_LOCKED).toSet())
    val lockedApps: StateFlow<List<AppEntry>> = combine(_apps, lockedKeys) { a, l -> a.filter { it.key in l } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    fun isLocked(app: AppEntry) = app.key in lockedKeys.value
    fun setLocked(app: AppEntry, locked: Boolean) {
        val next = if (locked) lockedKeys.value + app.key else lockedKeys.value - app.key
        writeList(KEY_LOCKED, next.toList()); lockedKeys.value = next
    }

    // ---- Folders on the home screen
    private val folderRaw = MutableStateFlow(readFolders())
    val folders: StateFlow<List<Pair<Folder, List<AppEntry>>>> = combine(_apps, folderRaw) { apps, fs ->
        val byKey = apps.associateBy { it.key }
        fs.map { f -> f to f.keys.mapNotNull { byKey[it] } }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    fun folderList() = folderRaw.value

    fun addToFolder(app: AppEntry, folderId: String?, newName: String? = null) {
        val fs = folderRaw.value.map { it.copy(keys = it.keys - app.key) }.toMutableList()
        if (folderId == null) fs += Folder(System.currentTimeMillis().toString(36), newName?.ifBlank { null } ?: "Folder", listOf(app.key))
        else fs.replaceAll { if (it.id == folderId) it.copy(keys = it.keys + app.key) else it }
        saveFolders(fs.filter { it.keys.isNotEmpty() })
    }
    fun removeFromFolder(folderId: String, app: AppEntry) =
        saveFolders(folderRaw.value.map { if (it.id == folderId) it.copy(keys = it.keys - app.key) else it }.filter { it.keys.isNotEmpty() })
    fun renameFolder(folderId: String, name: String) =
        saveFolders(folderRaw.value.map { if (it.id == folderId) it.copy(name = name.ifBlank { it.name }) else it })
    fun deleteFolder(folderId: String) = saveFolders(folderRaw.value.filter { it.id != folderId })
    private fun readFolders() = readList(KEY_FOLDERS).mapNotNull { line ->
        line.split('|', limit = 3).takeIf { it.size == 3 }?.let { Folder(it[0], it[1], it[2].split(',').filter(String::isNotBlank)) }
    }
    private fun saveFolders(fs: List<Folder>) {
        writeList(KEY_FOLDERS, fs.map { "${it.id}|${it.name.replace("|", " ")}|${it.keys.joinToString(",")}" }); folderRaw.value = fs
    }

    // ---- Profiles (saved setups) and backup
    private val profPrefs = app.getSharedPreferences("profiles", Context.MODE_PRIVATE)
    private val _profiles = MutableStateFlow(profPrefs.all.keys.sorted())
    val profiles: StateFlow<List<String>> = _profiles.asStateFlow()

    /** Everything that makes up the look and layout, as JSON. */
    fun exportJson(): String {
        val o = org.json.JSONObject()
        prefs.all.forEach { (k, v) -> when (v) {
            is Boolean, is Int, is Long, is Float, is String -> o.put(k, org.json.JSONObject().put("t", v::class.simpleName).put("v", v))
        } }
        return org.json.JSONObject().put("app", "s7rd-launcher").put("v", 1).put("prefs", o).toString()
    }

    fun importJson(json: String): Boolean = runCatching {
        val root = org.json.JSONObject(json); require(root.optString("app") == "s7rd-launcher")
        val o = root.getJSONObject("prefs"); val e = prefs.edit()
        o.keys().forEach { k ->
            val x = o.getJSONObject(k)
            when (x.getString("t")) {
                "Boolean" -> e.putBoolean(k, x.getBoolean("v")); "Int" -> e.putInt(k, x.getInt("v"))
                "Long" -> e.putLong(k, x.getLong("v")); "Float" -> e.putFloat(k, x.getDouble("v").toFloat())
                else -> e.putString(k, x.getString("v"))
            }
        }
        e.commit(); reloadFromPrefs(); true
    }.getOrDefault(false)

    fun saveProfile(name: String) { profPrefs.edit().putString(name.trim(), exportJson()).apply(); _profiles.value = (profPrefs.all.keys + name.trim()).sorted() }
    fun applyTheme(t: ThemePreset) {
        updateSettings(t.apply)
        t.wallpaper?.let { w -> viewModelScope.launch(Dispatchers.IO) { runCatching { Actions.applyWallpaper(getApplication(), w, android.app.WallpaperManager.FLAG_SYSTEM or android.app.WallpaperManager.FLAG_LOCK) } } }
    }

    fun applyProfile(name: String) = profPrefs.getString(name, null)?.let { importJson(it) } ?: false
    fun deleteProfile(name: String) { profPrefs.edit().remove(name).apply(); _profiles.value = _profiles.value - name }

    private fun reloadFromPrefs() {
        _settings.value = Settings.load(prefs)
        dockKeys.value = readList(KEY_DOCK); homeKeys.value = readList(KEY_HOME); recentKeys.value = readList(KEY_RECENTS)
        _todos.value = readTodos(); hiddenKeys.value = readList(KEY_HIDDEN).toSet(); lockedKeys.value = readList(KEY_LOCKED).toSet()
        folderRaw.value = readFolders()
    }

    fun setHidden(app: AppEntry, hidden: Boolean) {
        val next = if (hidden) hiddenKeys.value + app.key else hiddenKeys.value - app.key
        writeList(KEY_HIDDEN, next.toList()); hiddenKeys.value = next
    }

    private val _settings = MutableStateFlow(Settings.load(prefs))
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private val dockKeys = MutableStateFlow(readList(KEY_DOCK))
    /** How often each app was opened from S7R-d, for "Most used" sorting. */
    val counts = MutableStateFlow(readList(KEY_COUNTS).mapNotNull { l -> l.split('|', limit = 2).takeIf { it.size == 2 }?.let { it[1] to (it[0].toIntOrNull() ?: 0) } }.toMap())
    private val homeKeys = MutableStateFlow(readList(KEY_HOME))
    private val recentKeys = MutableStateFlow(readList(KEY_RECENTS))

    val dock = resolve(dockKeys)
    val home = resolve(homeKeys)
    /** Home grid cells in order; null = an empty space the user left (icons can sit anywhere). */
    val homeSlots: StateFlow<List<AppEntry?>> = combine(_apps, homeKeys) { apps, ks ->
        val byKey = apps.associateBy { it.key }
        ks.map { if (it == GAP) null else byKey[it] }.dropLastWhile { it == null }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val recents = resolve(recentKeys)

    private val _todos = MutableStateFlow(readTodos())
    val todos: StateFlow<List<Todo>> = _todos.asStateFlow()

    private val _accounts = MutableStateFlow(readList(KEY_ACCOUNTS).mapNotNull {
        it.split('|', limit = 2).takeIf { p -> p.size == 2 }?.let { p -> LinkedAccount(p[0], p[1]) }
    })
    val accounts: StateFlow<List<LinkedAccount>> = _accounts.asStateFlow()

    private val callback: LauncherApps.Callback = repo.registerCallback { refresh() }

    init {
        refresh()
        PcLink.onAccentFromPc = { hex ->
            val a = nearestAccent(hex)
            if (a != null && _settings.value.syncPcTheme && a != _settings.value.accent) {
                _settings.value = _settings.value.copy(accent = a).also { it.save(prefs) }
            }
        }
    }

    private fun resolve(keys: StateFlow<List<String>>) = combine(_apps, keys) { apps, ks ->
        val byKey = apps.associateBy { it.key }
        ks.mapNotNull { byKey[it] }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private var refreshJob: kotlinx.coroutines.Job? = null
    private var lastLoad = 0L

    /** Returning to home: only reload icons if they're old. Installs/updates are caught by the package callback. */
    fun refreshIfStale() { if (_apps.value.isEmpty() || System.currentTimeMillis() - lastLoad > 10 * 60_000) refresh() }

    fun refresh() {
        refreshJob?.cancel()
        lastLoad = System.currentTimeMillis()
        refreshJob = viewModelScope.launch(Dispatchers.Default) {
            val pack = _settings.value.externalPack.takeIf { _settings.value.iconPack == IconPack.External }
            val loaded = runCatching { repo.loadApps(pack, _settings.value.isLite(getApplication())) }.getOrDefault(_apps.value)
            _apps.value = loaded
            if (!prefs.contains(KEY_DOCK) && loaded.isNotEmpty()) seedDock(loaded)
        }
    }

    /** Screens the UI should open (e.g. "dialer", "messages") when a system phone/SMS icon is tapped. */
    val openTool = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 4)

    private fun ownScreenFor(pkg: String): String? {
        if (!settings.value.ownPhoneApps) return null
        val ctx: android.content.Context = getApplication()
        val dialer = runCatching { ctx.getSystemService(android.telecom.TelecomManager::class.java).defaultDialerPackage }.getOrNull()
        val sms = runCatching { android.provider.Telephony.Sms.getDefaultSmsPackage(ctx) }.getOrNull()
        return when (pkg) { dialer -> "dialer"; sms -> "messages"; else -> null }
    }

    fun launch(app: AppEntry): Boolean {
        ownScreenFor(app.component.packageName)?.let { openTool.tryEmit(it); return true }
        val (bounds, opts) = LaunchFx.take(if (settings.value.isLite(getApplication())) OpenAnim.Off else settings.value.openAnim)
        val ok = runCatching { repo.launch(app, bounds, opts) }.recoverCatching { repo.launch(app) }.isSuccess
        if (ok) {
            val c = counts.value.toMutableMap(); c[app.key] = (c[app.key] ?: 0) + 1
            counts.value = c; writeList(KEY_COUNTS, c.map { "${it.value}|${it.key}" })
            val next = (listOf(app.key) + recentKeys.value.filter { it != app.key }).take(MAX_RECENTS)
            writeList(KEY_RECENTS, next); recentKeys.value = next
            ActivityLog.add(getApplication(), app.key)
        }
        return ok
    }

    fun updateSettings(f: (Settings) -> Settings) {
        val old = _settings.value
        val s = f(old); s.save(prefs); _settings.value = s
        if (s.accent != old.accent && s.syncPcTheme) PcLink.cmd("accent", "color" to s.accent.hex())
        if (s.iconPack != old.iconPack || s.externalPack != old.externalPack || s.liteMode != old.liteMode) refresh()
    }

    fun inDock(app: AppEntry) = app.key in dockKeys.value
    fun onHome(app: AppEntry) = app.key in homeKeys.value
    fun dockFull() = dockKeys.value.size >= _settings.value.dockCount

    fun toggleDock(app: AppEntry) = toggle(KEY_DOCK, dockKeys, app, _settings.value.dockCount)
    fun toggleHome(app: AppEntry) {
        val l = homeKeys.value.toMutableList()
        val i = l.indexOf(app.key)
        if (i >= 0) l[i] = GAP
        else if (l.count { it != GAP } < 40) { val g = l.indexOf(GAP); if (g >= 0) l[g] = app.key else l += app.key }
        val next = l.dropLastWhile { it == GAP }
        writeList(KEY_HOME, next); homeKeys.value = next
    }

    /** Free placement: put the icon in cell [from] into cell [to]; whatever was there swaps places. */
    fun moveSlot(from: Int, to: Int) {
        if (from == to || from < 0 || to < 0) return
        val l = homeKeys.value.toMutableList()
        while (l.size <= maxOf(from, to)) l += GAP
        val t = l[to]; l[to] = l[from]; l[from] = t
        val next = l.dropLastWhile { it == GAP }
        writeList(KEY_HOME, next); homeKeys.value = next
    }

    /** Drag-to-arrange: move a home icon to another position (any direction in the grid). */
    fun moveHome(from: Int, to: Int) {
        val l = homeKeys.value.toMutableList()
        if (from !in l.indices) return
        val k = l.removeAt(from); l.add(to.coerceIn(0, l.size), k)
        writeList(KEY_HOME, l); homeKeys.value = l
    }

    private fun toggle(key: String, flow: MutableStateFlow<List<String>>, app: AppEntry, max: Int) {
        val cur = flow.value
        val next = if (app.key in cur) cur - app.key else if (cur.size < max) cur + app.key else cur
        writeList(key, next); flow.value = next
    }

    // ---- To-do
    fun addTodo(text: String) { if (text.isNotBlank()) saveTodos(_todos.value + Todo(false, text.trim())) }
    fun toggleTodo(i: Int) = saveTodos(_todos.value.mapIndexed { j, t -> if (i == j) t.copy(done = !t.done) else t })
    fun removeTodo(i: Int) = saveTodos(_todos.value.filterIndexed { j, _ -> j != i })
    private fun saveTodos(list: List<Todo>) {
        writeList(KEY_TODOS, list.map { (if (it.done) "1|" else "0|") + it.text.replace('\n', ' ') })
        _todos.value = list
    }
    private fun readTodos() = readList(KEY_TODOS).map { Todo(it.startsWith("1|"), it.drop(2)) }

    // ---- Accounts
    fun addAccount(a: LinkedAccount) {
        if (a in _accounts.value) return
        val next = _accounts.value + a
        writeList(KEY_ACCOUNTS, next.map { "${it.type}|${it.name}" }); _accounts.value = next
    }
    fun removeAccount(a: LinkedAccount) {
        val next = _accounts.value - a
        writeList(KEY_ACCOUNTS, next.map { "${it.type}|${it.name}" }); _accounts.value = next
    }

    /** First run: phone, messages, browser, camera, settings in the dock. */
    private fun seedDock(apps: List<AppEntry>) {
        val hints = listOf("dialer", "messag", "chrome", "camera", "settings")
        val picks = hints.mapNotNull { h ->
            apps.firstOrNull { h in it.packageName.lowercase() || h in it.label.lowercase() }
        }.distinctBy { it.key }.take(MAX_DOCK)
        writeList(KEY_DOCK, picks.map { it.key }); dockKeys.value = picks.map { it.key }
    }

    private fun readList(k: String): List<String> =
        prefs.getString(k, null)?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
    private fun writeList(k: String, v: List<String>) = prefs.edit().putString(k, v.joinToString("\n")).apply()

    override fun onCleared() = repo.unregisterCallback(callback)

    private companion object {
        const val KEY_DOCK = "pinned"
        const val KEY_HOME = "home"
        const val GAP = "_"
        const val KEY_RECENTS = "recents"
        const val KEY_TODOS = "todos"
        const val KEY_ACCOUNTS = "accounts"
        const val KEY_HIDDEN = "hidden"
        const val KEY_LOCKED = "locked"
        const val KEY_FOLDERS = "folders"
        const val KEY_COUNTS = "counts"
    }
}
