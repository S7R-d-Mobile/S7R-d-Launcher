package com.s7rd.launcher

/** Matches installed apps to the S7R-d 3D icon art by package name / label keywords. */
object IconPackMap {
    private val rules: List<Pair<List<String>, Int>> = listOf(
        listOf("dialer", "phone", "incallui", "telecom") to R.drawable.s7_phone,
        listOf("contacts", "people") to R.drawable.s7_person,
        listOf("messag", "sms", "mms", "whatsapp", "telegram", "signal", "chat", "messenger", "discord", "slack", "teams", "viber", "wechat", "line") to R.drawable.s7_chat,
        listOf("gmail", "mail", "outlook", "email", "proton") to R.drawable.s7_mail,
        listOf("camera", "snap", "cam") to R.drawable.s7_camera,
        listOf("gallery", "photos", "album", "lightroom", "snapseed") to R.drawable.s7_image,
        listOf("youtube", "netflix", "video", "player", "vlc", "mxtech", "primevideo", "disney", "hotstar", "twitch", "tiktok", "musically") to R.drawable.s7_play,
        listOf("spotify", "music", "soundcloud", "deezer", "tidal", "shazam", "audio") to R.drawable.s7_music,
        listOf("podcast", "radio", "buds", "headphone", "wear", "galaxywearable") to R.drawable.s7_headphones,
        listOf("chrome", "browser", "firefox", "opera", "brave", "sbrowser", "duckduckgo", "edge", "vivaldi", "translate") to R.drawable.s7_globe,
        listOf("files", "documentsui", "myfiles", "filemanager", "explorer") to R.drawable.s7_folder,
        listOf("settings") to R.drawable.s7_gear,
        listOf("deskclock", "clock", "alarm", "timer") to R.drawable.s7_clock,
        listOf("calendar") to R.drawable.s7_calendar,
        listOf("calculator") to R.drawable.s7_calculator,
        listOf("maps", "waze", "navigation", "uber", "careem", "bolt.client") to R.drawable.s7_pin,
        listOf("vending", "store", "market", "galaxyapps", "appgallery", "shop", "amazon", "daraz", "aliexpress", "temu") to R.drawable.s7_store,
        listOf("keep", "notes", "memo", "onenote", "notion", "evernote", "todo", "tasks") to R.drawable.s7_notepad,
        listOf("drive", "onedrive", "dropbox", "cloud", "mega", "weather") to R.drawable.s7_cloud,
        listOf("download") to R.drawable.s7_download,
        listOf("recorder", "voice", "assistant", "gemini", "copilot", "claude", "chatgpt", "bard", "soundrecorder") to R.drawable.s7_mic,
        listOf("game", "play.games", "pubg", "freefire", "roblox", "minecraft", "steam", "xbox", "playstation", "clash") to R.drawable.s7_gamepad,
        listOf("health", "fit", "heart", "strava", "samsung.android.shealth") to R.drawable.s7_heart,
        listOf("security", "vpn", "antivirus", "authenticator", "shield", "lookout", "norton", "avast", "devicecare", "lool") to R.drawable.s7_shield,
        listOf("password", "bitwarden", "1password", "lastpass", "keepass", "keychain") to R.drawable.s7_key,
        listOf("termux", "terminal", "shell", "ssh") to R.drawable.s7_terminal,
        listOf("docs", "word", "office", "wps", "document") to R.drawable.s7_document,
        listOf("sheets", "excel", "spreadsheet") to R.drawable.s7_spreadsheet,
        listOf("slides", "powerpoint") to R.drawable.s7_presentation,
        listOf("pdf", "acrobat") to R.drawable.s7_pdf,
        listOf("books", "kindle", "reader", "audible", "news", "medium") to R.drawable.s7_books,
        listOf("wallet", "pay", "bank", "jazzcash", "easypaisa", "paypal", "revolut", "finance") to R.drawable.s7_tag,
        listOf("github", "code", "dev", "studio") to R.drawable.s7_code,
        listOf("smartthings", "home", "nest", "alexa") to R.drawable.s7_home,
        listOf("torch", "flashlight", "tips") to R.drawable.s7_bulb,
        listOf("compass") to R.drawable.s7_compass,
        listOf("lens", "scanner", "qr", "magnifier") to R.drawable.s7_eye,
        listOf("facebook", "instagram", "twitter", "threads", "snapchat", "linkedin", "reddit", "pinterest", "x.android") to R.drawable.s7_star,
        listOf("theme", "wallpaper", "paint", "canva", "picsart", "draw") to R.drawable.s7_palette,
        listOf("print") to R.drawable.s7_printer,
        listOf("battery", "power") to R.drawable.s7_battery,
        listOf("feedback", "bug") to R.drawable.s7_bug,
        listOf("sport", "score", "cricket", "fifa", "espn") to R.drawable.s7_trophy,
        listOf("wifi", "network", "speedtest") to R.drawable.s7_wifi,
        listOf("search", "googlequicksearchbox", "finder") to R.drawable.s7_search,
        listOf("analytics", "stats", "stocks", "binance", "trading") to R.drawable.s7_chart,
        listOf("backup", "sync", "smartswitch") to R.drawable.s7_sync,
        listOf("tool", "utility", "manager") to R.drawable.s7_wrench,
        listOf("laptop", "remote", "desktop", "phonelink", "linktowindows") to R.drawable.s7_laptop,
        listOf("launch", "rocket", "boost", "speed") to R.drawable.s7_rocket,
        listOf("bookmark", "pocket", "save") to R.drawable.s7_bookmark,
        listOf("notification", "bell", "alert") to R.drawable.s7_bell,
        listOf("edit", "pen", "write", "sketch") to R.drawable.s7_pencil,
        listOf("lock", "applock", "vault", "secure") to R.drawable.s7_lock,
        listOf("monitor", "screen", "cast", "tv") to R.drawable.s7_monitor_bolt,
        listOf("apk", "installer", "packageinstaller") to R.drawable.s7_f_apk,
    )
    private val cache = HashMap<String, Int?>()

    fun match(app: AppEntry): Int? = cache.getOrPut(app.key) {
        val pkg = app.packageName.lowercase()
        val label = app.label.lowercase()
        // Package-name match first (more precise), then label.
        rules.firstOrNull { (keys, _) -> keys.any { it in pkg } }?.second
            ?: rules.firstOrNull { (keys, _) -> keys.any { it in label } }?.second
    }
}
