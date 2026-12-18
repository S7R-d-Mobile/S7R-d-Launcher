package com.s7rd.launcher

import android.content.Context
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager

data class Contact(val name: String, val number: String, val digits: String, val t9: String, val starred: Boolean = false)

object Contacts {
    private val T9 = mapOf('a' to '2','b' to '2','c' to '2','d' to '3','e' to '3','f' to '3','g' to '4','h' to '4','i' to '4',
        'j' to '5','k' to '5','l' to '5','m' to '6','n' to '6','o' to '6','p' to '7','q' to '7','r' to '7','s' to '7',
        't' to '8','u' to '8','v' to '8','w' to '9','x' to '9','y' to '9','z' to '9')

    fun t9(name: String) = name.lowercase().map { T9[it] ?: if (it.isDigit()) it else ' ' }.joinToString("")

    @Volatile private var cache: Pair<Long, List<Contact>>? = null

    /** Cached for a minute so search / voice never re-read the whole address book per keystroke. */
    fun load(ctx: Context): List<Contact> {
        cache?.let { (t, l) -> if (System.currentTimeMillis() - t < 60_000) return l }
        return loadFresh(ctx).also { cache = System.currentTimeMillis() to it }
    }

    private fun loadFresh(ctx: Context): List<Contact> = runCatching {
        val out = mutableListOf<Contact>()
        ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.STARRED),
            null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0) ?: continue; val num = c.getString(1) ?: continue
                out += Contact(name, num, num.filter { it.isDigit() || it == '+' }, t9(name), c.getInt(2) == 1)
            }
        }
        out.distinctBy { it.name + it.digits.takeLast(9) }
    }.getOrDefault(emptyList())

    /** Contacts whose number contains the typed digits, or whose name matches them on the keypad (T9). */
    fun match(all: List<Contact>, typed: String, limit: Int = 6): List<Contact> {
        val d = typed.filter { it.isDigit() }
        if (d.isEmpty()) return emptyList()
        return all.filter { c -> d in c.digits || c.t9.split(' ').any { it.startsWith(d) } || c.t9.replace(" ", "").startsWith(d) }.take(limit)
    }

    fun search(all: List<Contact>, q: String, limit: Int = 6): List<Contact> {
        if (q.isBlank()) return emptyList()
        return all.filter { it.name.contains(q, true) || (q.any(Char::isDigit) && q.filter(Char::isDigit) in it.digits) }.take(limit)
    }

    /** +923001234567 style number for WhatsApp links, using the SIM / network country. */
    fun e164(ctx: Context, number: String): String {
        val iso = ctx.getSystemService(TelephonyManager::class.java)?.let { it.simCountryIso.ifEmpty { it.networkCountryIso } }?.uppercase().orEmpty().ifEmpty { "PK" }
        return PhoneNumberUtils.formatNumberToE164(number, iso) ?: number.filter { it.isDigit() || it == '+' }
    }

    /** Numbers you dialled or messaged from S7R-d (kept only on this phone). */
    fun recent(ctx: Context): List<String> = ctx.getSharedPreferences("pads", Context.MODE_PRIVATE).getString("recent", "")!!.split('|').filter { it.isNotBlank() }
    fun addRecent(ctx: Context, n: String) {
        val d = n.filter { it.isDigit() || it == '+' }; if (d.isEmpty()) return
        val l = (listOf(d) + recent(ctx).filter { it != d }).take(20)
        ctx.getSharedPreferences("pads", Context.MODE_PRIVATE).edit().putString("recent", l.joinToString("|")).apply()
    }
    fun nameFor(all: List<Contact>, n: String): String? { val t = n.filter(Char::isDigit).takeLast(9); return if (t.length < 6) null else all.firstOrNull { it.digits.endsWith(t) }?.name }
}
