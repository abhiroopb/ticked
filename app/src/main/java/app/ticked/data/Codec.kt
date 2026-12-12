package app.ticked.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * The one JSON shape the app saves to its own file and writes as a backup. A backup is the same document, so export and
 * import are a copy of the app's state. Reading is lenient (missing fields take defaults, missing ids are made up) and
 * refuses only a file that is not a Ticked backup at all.
 */
object Codec {
    const val FORMAT = "ticked-backup"
    const val VERSION = 1

    class NotABackup(message: String) : Exception(message)

    fun encode(data: AppData): String = JSONObject().apply {
        put("format", FORMAT)
        put("version", VERSION)
        put("lists", JSONArray().apply { data.lists.forEach { put(listJson(it)) } })
        put("runs", JSONArray().apply { data.runs.forEach { put(runJson(it)) } })
        put("history", JSONArray().apply { data.history.forEach { put(historyJson(it)) } })
    }.toString(2)

    /** Android's org.json turns a JSON null into the text "null"; treat it as missing instead. */
    private fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key)

    fun decode(text: String, newId: () -> String = ::randomId): AppData {
        val root = try {
            JSONObject(text)
        } catch (e: Exception) {
            throw NotABackup("This file is not a Ticked backup.")
        }
        if (root.str("format") != FORMAT || root.optJSONArray("lists") == null) throw NotABackup("This file is not a Ticked backup.")
        if (root.optInt("version", 1) > VERSION) throw NotABackup("This backup is from a newer version of Ticked.")
        val seen = HashSet<String>()
        fun uid(raw: String?): String {
            var id = raw?.takeIf { it.isNotBlank() } ?: newId()
            while (!seen.add(id)) id = newId()
            return id
        }
        val rawLists = root.optJSONArray("lists")
        var emergencySeen = false
        val lists = rawLists.objects().map { l ->
            Checklist(
                id = uid(l.str("id")),
                name = l.str("name").ifBlank { "Untitled list" },
                icon = l.str("icon").ifBlank { "checklist" },
                color = l.optInt("color", 0).mod(ListColorCount),
                // Only one list can be the emergency list; later ones become normal lists.
                style = if (l.str("style") == "emergency" && !emergencySeen) ListStyle.EMERGENCY.also { emergencySeen = true } else ListStyle.NORMAL,
                sections = l.optJSONArray("sections").objects().map { s ->
                    Section(
                        id = uid(s.str("id")),
                        title = s.str("title"),
                        items = s.optJSONArray("items").objects().mapNotNull { i ->
                            val text = i.str("text").trim()
                            if (text.isEmpty()) null else Item(uid(i.str("id")), text, i.str("note").trim())
                        },
                    )
                },
                hideCompleted = l.optBoolean("hideCompleted", false),
            )
        }
        if (lists.isEmpty() && rawLists!!.length() > 0) throw NotABackup("This backup has no lists Ticked can read.")
        val listIds = lists.mapTo(HashSet()) { it.id }
        val runs = root.optJSONArray("runs").objects().mapNotNull { r ->
            val listId = r.str("listId")
            if (listId !in listIds) return@mapNotNull null
            Run(
                id = uid(r.str("id")),
                listId = listId,
                name = r.str("name"),
                date = r.str("date").takeIf { it.isNotBlank() && it != "null" },
                startedAt = r.optLong("startedAt"),
                checked = r.optJSONArray("checked").strings().toSet(),
            )
        }.distinctBy { it.listId }
        val history = root.optJSONArray("history").objects().map { h ->
            HistoryEntry(
                id = uid(h.str("id")),
                listId = h.str("listId"),
                listName = h.str("listName"),
                icon = h.str("icon").ifBlank { "checklist" },
                name = h.str("name"),
                date = h.str("date").takeIf { it.isNotBlank() && it != "null" },
                startedAt = h.optLong("startedAt"),
                finishedAt = h.optLong("finishedAt"),
                done = h.optInt("done"),
                total = h.optInt("total"),
            )
        }.take(HistoryLimit)
        return AppData(lists, runs, history)
    }

    private fun listJson(l: Checklist) = JSONObject().apply {
        put("id", l.id); put("name", l.name); put("icon", l.icon); put("color", l.color)
        put("style", if (l.style == ListStyle.EMERGENCY) "emergency" else "normal")
        // Written only when on, so a backup with nothing hidden stays byte for byte what older versions wrote.
        if (l.hideCompleted) put("hideCompleted", true)
        put("sections", JSONArray().apply {
            l.sections.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id); put("title", s.title)
                    put("items", JSONArray().apply {
                        s.items.forEach { i ->
                            put(JSONObject().apply {
                                put("id", i.id); put("text", i.text)
                                if (i.note.isNotEmpty()) put("note", i.note)
                            })
                        }
                    })
                })
            }
        })
    }

    private fun runJson(r: Run) = JSONObject().apply {
        put("id", r.id); put("listId", r.listId); put("name", r.name)
        if (r.date != null) put("date", r.date)
        put("startedAt", r.startedAt)
        put("checked", JSONArray().apply { r.checked.sorted().forEach { put(it) } })
    }

    private fun historyJson(h: HistoryEntry) = JSONObject().apply {
        put("id", h.id); put("listId", h.listId); put("listName", h.listName); put("icon", h.icon)
        put("name", h.name); if (h.date != null) put("date", h.date)
        put("startedAt", h.startedAt); put("finishedAt", h.finishedAt); put("done", h.done); put("total", h.total)
    }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotEmpty() } }
}

fun randomId(): String = java.util.UUID.randomUUID().toString().replace("-", "").take(12)
