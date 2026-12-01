package com.aura.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

// ---------- עיצוב תאריכים ומחירים בעברית ----------

val HE: Locale = Locale.forLanguageTag("he-IL")

private val fDate = DateTimeFormatter.ofPattern("d MMMM yyyy", HE)
private val fDayMonth = DateTimeFormatter.ofPattern("d MMMM", HE)
private val fWeekday = DateTimeFormatter.ofPattern("EEEE", HE)
private val fMonthYear = DateTimeFormatter.ofPattern("LLLL yyyy", HE)
private val fTime = DateTimeFormatter.ofPattern("HH:mm", HE)

fun fmtDate(d: LocalDate): String = d.format(fDate)
fun fmtDayMonth(d: LocalDate): String = d.format(fDayMonth)
fun fmtWeekday(d: LocalDate): String = d.format(fWeekday)
fun fmtMonthYear(m: YearMonth): String = m.format(fMonthYear)
fun fmtTime(t: LocalTime): String = t.format(fTime)
private val fNumeric = DateTimeFormatter.ofPattern("d/M", HE)
private val fNumericYear = DateTimeFormatter.ofPattern("d/M/yy", HE)

/** "3 בספטמבר", ועם שנה אם זו לא השנה הנוכחית. */
fun fmtDateShort(d: LocalDate): String = if (d.year == LocalDate.now().year) fmtDayMonth(d) else fmtDate(d)

/** "3/9", ועם שנה אם זו לא השנה הנוכחית. */
fun fmtNumeric(d: LocalDate): String =
    if (d.year == LocalDate.now().year) d.format(fNumeric) else d.format(fNumericYear)

fun unpaidCountText(n: Int): String = when (n) {
    1 -> "1 פגישה שלא שולמה"
    else -> "$n פגישות שלא שולמו"
}
fun fmtMoney(n: Int): String = NumberFormat.getIntegerInstance(Locale.US).format(n) + " ₪"

fun beforeLabel(min: Int): String = when (min) {
    30 -> "30 דקות לפני"
    60 -> "שעה לפני"
    180 -> "3 שעות לפני"
    1440 -> "יום לפני"
    else -> "$min דקות לפני"
}

// ---------- מודלים ----------


fun defaultPayers(): List<Payer> = listOf(
    Payer("p_parents", "הורים"),
    Payer("p_yanov", "סבא וסבתא ינוב"),
    Payer("p_ginz", "סבא גינזבורג"),
    Payer("p_me", "אני")
)

// ---------- שמירה לקובץ ----------

object Repo {
    private const val FILE = "aura_data.json"

    data class Snapshot(
        val payers: List<Payer>,
        val sessions: List<Session>,
        val defaultPrice: Int,
        val manualDebts: List<ManualDebt> = emptyList(),
        val notes: List<Note> = emptyList()
    )

    fun load(ctx: Context): Snapshot {
        val f = File(ctx.filesDir, FILE)
        if (!f.exists()) return Snapshot(defaultPayers(), emptyList(), 450)
        return try {
            val o = JSONObject(f.readText())
            val ps = o.getJSONArray("payers")
            val payers = (0 until ps.length()).map { i ->
                val p = ps.getJSONObject(i)
                Payer(p.getString("id"), p.getString("name"))
            }
            val ss = o.getJSONArray("sessions")
            val sessions = (0 until ss.length()).map { i ->
                val j = ss.getJSONObject(i)
                val paid = j.optBoolean("paid", false)
                fun str(key: String): String? = if (!j.has(key) || j.isNull(key)) null else j.getString(key)
                // מיגרציה מגרסאות קודמות (שדה payerId): אם שולם – זה מי ששילם; אם לא – אין "שולם על ידי".
                val paidBy = if (paid) (str("paidById") ?: str("payerId")) else null
                Session(
                    id = j.getString("id"),
                    date = LocalDate.parse(j.getString("date")),
                    time = LocalTime.parse(j.getString("time")),
                    price = j.getInt("price"),
                    paid = paid,
                    paidDate = if (j.isNull("paidDate")) null else LocalDate.parse(j.getString("paidDate")),
                    paidById = paidBy,
                    notes = j.optString("notes", ""),
                    remindBeforeMin = if (j.isNull("remindBeforeMin")) null else j.getInt("remindBeforeMin"),
                    remindPay = j.optBoolean("remindPay", false),
                    customRemindAt = if (j.isNull("customRemindAt")) null else j.getLong("customRemindAt")
                )
            }
            val md = o.optJSONArray("manualDebts") ?: JSONArray()
            val manual = (0 until md.length()).map { i ->
                val j = md.getJSONObject(i)
                ManualDebt(
                    id = j.getString("id"),
                    to = j.optString("to", ""),
                    amount = j.getInt("amount"),
                    reason = j.optString("reason", ""),
                    paid = j.optBoolean("paid", false),
                    createdDate = LocalDate.parse(j.getString("createdDate")),
                    paidDate = if (!j.has("paidDate") || j.isNull("paidDate")) null else LocalDate.parse(j.getString("paidDate"))
                )
            }
            val nj = o.optJSONArray("notes") ?: JSONArray()
            val notes = (0 until nj.length()).map { i ->
                val j = nj.getJSONObject(i)
                Note(j.getString("id"), j.optString("title", ""), j.optString("text", ""), j.optBoolean("pinned", false), j.optLong("updated", 0L))
            }
            Snapshot(payers, sessions, o.optInt("defaultPrice", 450), manual, notes)
        } catch (e: Exception) {
            // קובץ פגום: שומרים עותק גיבוי ולא מוחקים אותו
            f.renameTo(File(ctx.filesDir, "$FILE.bak"))
            Snapshot(defaultPayers(), emptyList(), 450)
        }
    }

    fun save(ctx: Context, s: Snapshot) {
        val payers = JSONArray()
        s.payers.forEach { p ->
            payers.put(JSONObject().put("id", p.id).put("name", p.name))
        }
        val sessions = JSONArray()
        s.sessions.forEach { x ->
            val j = JSONObject()
            j.put("id", x.id)
            j.put("date", x.date.toString())
            j.put("time", x.time.toString())
            j.put("price", x.price)
            j.put("paid", x.paid)
            j.put("paidDate", x.paidDate?.toString() ?: JSONObject.NULL)
            j.put("paidById", x.paidById ?: JSONObject.NULL)
            j.put("notes", x.notes)
            j.put("remindBeforeMin", x.remindBeforeMin ?: JSONObject.NULL)
            j.put("remindPay", x.remindPay)
            j.put("customRemindAt", x.customRemindAt ?: JSONObject.NULL)
            sessions.put(j)
        }
        val md = JSONArray()
        s.manualDebts.forEach { x ->
            md.put(
                JSONObject()
                    .put("id", x.id).put("to", x.to).put("amount", x.amount).put("reason", x.reason)
                    .put("paid", x.paid).put("createdDate", x.createdDate.toString())
                    .put("paidDate", x.paidDate?.toString() ?: JSONObject.NULL)
            )
        }
        val nj = JSONArray()
        s.notes.forEach { n ->
            nj.put(JSONObject().put("id", n.id).put("title", n.title).put("text", n.text).put("pinned", n.pinned).put("updated", n.updated))
        }
        val o = JSONObject()
        o.put("notes", nj)
        o.put("manualDebts", md)
        o.put("defaultPrice", s.defaultPrice)
        o.put("payers", payers)
        o.put("sessions", sessions)
        val tmp = File(ctx.filesDir, "$FILE.tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(File(ctx.filesDir, FILE))
    }
}

// ---------- מצב האפליקציה ----------

class AuraStore(private val app: Context) {
    var payers by mutableStateOf(listOf<Payer>())
        private set
    var sessions by mutableStateOf(listOf<Session>())
        private set
    var defaultPrice by mutableStateOf(450)
        private set

    var manualDebts by mutableStateOf(listOf<ManualDebt>())
        private set

    var notes by mutableStateOf(listOf<Note>())
        private set

    private val prefs = app.getSharedPreferences("aura_prefs", Context.MODE_PRIVATE)
    var weeklyEnabled by mutableStateOf(prefs.getBoolean("weeklyEnabled", true))
        private set
    private var dismissed by mutableStateOf(prefs.getStringSet("weeklyDismissed", emptySet()) ?: emptySet())

    fun updateWeeklyEnabled(v: Boolean) {
        weeklyEnabled = v
        prefs.edit().putBoolean("weeklyEnabled", v).apply()
    }

    /** הצעה לפגישה אוטומטית ביום חמישי 11:00 – מופיעה רק אם עוד לא אושרה/נדחתה ואין כבר פגישה באותו יום. */
    fun weeklySuggestion(): LocalDateTime? {
        if (!weeklyEnabled) return null
        val c = nextThursdayAt11(LocalDateTime.now())
        if (c.toString() in dismissed) return null
        if (sessions.any { it.date == c.toLocalDate() }) return null
        return c
    }

    fun acceptSuggestion(c: LocalDateTime) {
        if (sessions.any { it.date == c.toLocalDate() }) return
        upsertSession(Session(UUID.randomUUID().toString(), c.toLocalDate(), c.toLocalTime(), defaultPrice))
    }

    fun skipSuggestion(c: LocalDateTime) {
        val n = (dismissed + c.toString()).toList().takeLast(30).toSet()
        dismissed = n
        prefs.edit().putStringSet("weeklyDismissed", n).apply()
    }

    init {
        val s = Repo.load(app)
        manualDebts = s.manualDebts
        notes = s.notes
        payers = s.payers
        sessions = s.sessions
        defaultPrice = s.defaultPrice
    }

    private fun persist() {
        Repo.save(app, Repo.Snapshot(payers, sessions, defaultPrice, manualDebts, notes))
    }

    fun payerName(id: String): String = payers.firstOrNull { it.id == id }?.name ?: "—"

    fun session(id: String): Session? = sessions.firstOrNull { it.id == id }

    /** האדם שהכי לאחרונה שילם – ברירת מחדל נוחה בבחירת "שולם על ידי". */
    fun lastPaidById(): String {
        val last = sessions.filter { it.paid && it.paidById != null }.maxByOrNull { it.dateTime }
        return last?.paidById ?: payers.firstOrNull()?.id ?: ""
    }

    // --- פגישות ---

    fun upsertSession(s: Session) {
        val exists = sessions.any { it.id == s.id }
        sessions = if (exists) sessions.map { if (it.id == s.id) s else it } else sessions + s
        persist()
        Reminders.schedule(app, s)
    }

    fun deleteSession(id: String) {
        sessions = sessions.filter { it.id != id }
        persist()
        Reminders.cancel(app, id)
    }

    /** סימון פגישה כשולמה על ידי אדם מסוים. */
    fun markPaid(id: String, byId: String, date: LocalDate = LocalDate.now()) = markPaidMany(listOf(id), byId, date)

    /** החזרת פגישה ל"לא שולם" (נמחק "שולם על ידי"). */
    fun markUnpaid(id: String) {
        val updated = Ledger.markUnpaid(sessions, id)
        sessions = updated
        persist()
        updated.firstOrNull { it.id == id }?.let { Reminders.schedule(app, it) }
    }

    /** שינוי מי ששילם / תאריך התשלום בפגישה ששולמה. */
    fun updatePaidInfo(id: String, byId: String, date: LocalDate) {
        val s = session(id) ?: return
        if (!s.paid) return
        upsertSession(s.copy(paidById = byId, paidDate = date))
    }

    /** אדם אחד משלם בפועל על כמה פגישות: כל אחת נשארת פגישה נפרדת עם אותו מחיר. */
    fun markPaidMany(ids: Collection<String>, byId: String, date: LocalDate = LocalDate.now()) {
        if (ids.isEmpty()) return
        val idSet = ids.toSet()
        val updated = Ledger.markPaid(sessions, idSet, byId, date)
        sessions = updated
        persist()
        updated.filter { it.id in idSet }.forEach { Reminders.schedule(app, it) }
    }

    /** הוספת כמה פגישות בבת אחת (פגישות קודמות). */
    fun addSessions(list: List<Session>) {
        if (list.isEmpty()) return
        sessions = sessions + list
        persist()
        list.forEach { Reminders.schedule(app, it) }
    }

    // --- חובות ידניים ---

    fun addManualDebt(to: String, amount: Int, reason: String) {
        if (amount <= 0) return
        manualDebts = manualDebts + ManualDebt(
            UUID.randomUUID().toString(), to.trim().ifEmpty { "המטפל" }, amount, reason.trim(), false, LocalDate.now()
        )
        persist()
    }

    fun setManualDebtPaid(id: String, paid: Boolean) {
        manualDebts = manualDebts.map {
            if (it.id == id) it.copy(paid = paid, paidDate = if (paid) LocalDate.now() else null) else it
        }
        persist()
    }

    fun deleteManualDebt(id: String) {
        manualDebts = manualDebts.filter { it.id != id }
        persist()
    }

    fun manualOpenSum(): Int = Ledger.manualOpenSum(manualDebts)

    /** סך חובות פתוחים: פגישות + חובות ידניים. */
    fun openTotal(): Int = Ledger.openTotal(sessions, manualDebts, LocalDateTime.now())

    fun sessionNumbers(): Map<String, Int> = Ledger.sessionNumbers(sessions)

    // --- פתקים ---

    fun saveNote(id: String?, title: String, text: String, pinned: Boolean) {
        if (title.isBlank() && text.isBlank()) return
        val now = System.currentTimeMillis()
        notes = if (id != null && notes.any { it.id == id }) {
            notes.map { if (it.id == id) it.copy(title = title.trim(), text = text.trim(), pinned = pinned, updated = now) else it }
        } else {
            notes + Note(UUID.randomUUID().toString(), title.trim(), text.trim(), pinned, now)
        }
        persist()
    }

    fun deleteNote(id: String) {
        notes = notes.filter { it.id != id }
        persist()
    }

    // --- משלמים ---

    fun addPayer(name: String) {
        val n = name.trim()
        if (n.isEmpty()) return
        payers = payers + Payer(UUID.randomUUID().toString(), n)
        persist()
    }

    fun renamePayer(id: String, name: String) {
        val n = name.trim()
        if (n.isEmpty()) return
        payers = payers.map { if (it.id == id) it.copy(name = n) else it }
        persist()
    }

    /** מחיקה אפשרית רק למשלם ללא פגישות. */
    fun deletePayer(id: String): Boolean {
        if (sessions.any { it.paidById == id }) return false
        payers = payers.filter { it.id != id }
        persist()
        return true
    }

    fun updateDefaultPrice(p: Int) {
        defaultPrice = p
        persist()
    }

    // --- חישובים ---

    fun isDue(s: Session, now: LocalDateTime = LocalDateTime.now()): Boolean = Ledger.isDue(s, now)

    fun statusOf(s: Session): PayStatus = Ledger.status(s, LocalDateTime.now())

    /** פגישות שכבר התקיימו ולא שולמו, מהחדשה לישנה. */
    fun dueSessions(): List<Session> = Ledger.dueSessions(sessions, LocalDateTime.now())

    fun unpaidSum(): Int = Ledger.unpaidSum(sessions, LocalDateTime.now())

    /** מאזן אדם לפי חלוקה שווה בין כל האנשים. */
    fun balanceOf(personId: String): Balance =
        Ledger.balance(sessions, payers.map { it.id }, personId, defaultPrice, LocalDateTime.now())

    fun nextSession(): Session? {
        val now = LocalDateTime.now()
        return sessions.filter { it.dateTime.isAfter(now) }.minByOrNull { it.dateTime }
    }

    fun upcomingCount(): Int {
        val now = LocalDateTime.now()
        return sessions.count { it.dateTime.isAfter(now) }
    }

    fun recentSessions(n: Int): List<Session> {
        val now = LocalDateTime.now()
        return sessions
            .filter { !it.dateTime.isAfter(now) }
            .sortedByDescending { it.dateTime }
            .take(n)
    }

    fun statsOf(personId: String): PayerStats =
        Ledger.stats(sessions, payers.map { it.id }, personId, defaultPrice, LocalDateTime.now())
}
