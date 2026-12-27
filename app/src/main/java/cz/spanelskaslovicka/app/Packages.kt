package cz.spanelskaslovicka.app

import android.util.JsonReader
import android.util.JsonToken
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URI
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.zip.ZipInputStream

internal object Packages {
    private const val LIMIT = 4 * 1024 * 1024
    private val sourceId = Regex("pack_([a-z]{2,3})_[a-z][a-z0-9_]{0,47}")
    private val entryId = Regex("[A-Za-z0-9_-]{1,96}")
    private val unsafe = Regex("[\\p{Cc}\\u202A-\\u202E\\u2066-\\u2069]")

    private fun InputStream.bounded(max: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16384)
        while (true) {
            val n = read(buffer)
            if (n < 0) return out.toByteArray()
            require(out.size() + n <= max)
            out.write(buffer,0,n)
        }
    }

    // One ordinary file, no extraction. ZipInputStream alone accepts missing or
    // conflicting central directories, so verify both headers and the trailer.
    private fun payload(input: InputStream): ByteArray {
        val bytes = input.bounded(LIMIT + 65536)
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        fun u16(i: Int) = b.getShort(i).toInt() and 65535
        val end = bytes.size - 22
        val size = 69 // lowercase SHA-256 + ".json"
        val cd = end - 46 - size
        require(cd >= 30 + size && b.getInt(end) == 0x06054b50 && b.getInt(end+4) == 0)
        require(u16(end+8)==1 && u16(end+10)==1 && b.getInt(end+12)==46+size &&
            b.getInt(end+16)==cd && u16(end+20)==0)
        require(b.getInt(cd)==0x02014b50 && b.getInt(0)==0x04034b50)
        require(u16(26)==size && u16(28)==0 && u16(cd+28)==size && b.getInt(cd+30)==0 &&
            u16(cd+34)==0 && b.getInt(cd+42)==0 && (u16(cd+40) and 0xf000) in listOf(0,0x8000))
        val flags = u16(6)
        require((flags and 0x808)==flags && u16(8) in listOf(0,8))
        require(bytes.copyOfRange(4,14).contentEquals(bytes.copyOfRange(cd+6,cd+16)))
        require(bytes.copyOfRange(30,30+size).contentEquals(bytes.copyOfRange(cd+46,end)))
        val compressed = b.getInt(cd+20)
        val plain = b.getInt(cd+24)
        require(plain in 1..LIMIT && compressed in 1..cd)
        val trailer = 30 + size + compressed
        if ((flags and 8) == 0) {
            require(trailer==cd && bytes.copyOfRange(14,26).contentEquals(bytes.copyOfRange(cd+16,cd+28)))
        } else {
            require(trailer+16==cd && b.getInt(trailer)==0x08074b50 &&
                bytes.copyOfRange(trailer+4,cd).contentEquals(bytes.copyOfRange(cd+16,cd+28)))
        }
        return ZipInputStream(bytes.inputStream()).use { zip ->
            val file = requireNotNull(zip.nextEntry)
            val json = zip.bounded(plain)
            require(json.size == plain && file.compressedSize == compressed.toLong() &&
                file.name == json.inputStream().sha256() + ".json" && zip.nextEntry == null)
            json
        }
    }

    // Strict Android reader, no recursive org.json parsing of untrusted archives.
    private fun parse(bytes: ByteArray): JSONObject {
        val r = JsonReader(bytes.decodeToString(throwOnInvalidSequence = true).reader())
        var remaining = 120000
        fun value(depth: Int): Any {
            require(depth <= 10 && --remaining >= 0)
            return when (r.peek()) {
                JsonToken.BEGIN_OBJECT -> JSONObject().apply {
                    r.beginObject()
                    while (r.hasNext()) {
                        val key = r.nextName()
                        require(key.length <= 48 && !has(key))
                        put(key,value(depth+1))
                    }
                    r.endObject()
                }
                JsonToken.BEGIN_ARRAY -> JSONArray().apply {
                    r.beginArray()
                    while (r.hasNext()) put(value(depth+1))
                    r.endArray()
                }
                JsonToken.STRING -> r.nextString()
                JsonToken.NUMBER -> r.nextString().toInt()
                else -> error("Neplatná hodnota")
            }
        }
        val root = value(0) as JSONObject
        require(r.peek()==JsonToken.END_DOCUMENT && root.length()==2 && root.get("format")==1)
        return root
    }

    private fun text(v: Any, limit: Int = 1024): String {
        require(v is String && v.length <= limit && v.isNotBlank() && !unsafe.containsMatchIn(v))
        require(v.encodeToByteArray(throwOnInvalidSequence = true).isNotEmpty())
        return v
    }

    private fun JSONObject.list(key: String, max: Int): JSONArray =
        getJSONArray(key).also { require(it.length() in 1..max) }

    private fun validateSource(s: JSONObject): String {
        require(s.length()==9 && s.get("schema_version")==1 && (s.get("version") as Int)>0)
        val key = s.get("package_id") as String
        val id = requireNotNull(sourceId.matchEntire(key)).groupValues[1]
        val lang = s.getJSONObject("language")
        require(lang.length()==5 && lang.get("id")==id && id!="cs" &&
            lang.get("theme") in listOf("azulejo","plain"))
        text(lang.get("name"),64)
        text(lang.get("sample"))
        val voices = lang.list("voices",16)
        val seen = hashSetOf<String>()
        for (i in 0 until voices.length()) {
            val tag = text(voices.get(i),35)
            val locale = Locale.forLanguageTag(tag)
            require(locale.language==id && locale.toLanguageTag()==tag && seen.add(tag))
        }
        if (id=="es") {
            require(lang.getString("name")=="Španělština" && lang.getString("theme")=="azulejo" &&
                voices.length()==2 && voices.getString(0)=="es-ES" && voices.getString(1)=="es-MX")
        }
        val pair = s.getJSONArray("language_pair")
        require(pair.length()==2 && pair.get(0)==id && pair.get(1)=="cs")
        text(s.get("name"),96)
        val license = s.getJSONObject("license")
        require(license.length()==3)
        text(license.get("name"),128)
        text(license.get("author"),4096)
        val uri = URI(text(license.get("url")))
        require(uri.scheme=="https" && uri.host!=null && uri.userInfo==null)
        val kind = s.get("kind")
        require(kind in listOf("book","dictionary","phrases"))
        val groups = s.list("lessons",if (kind=="book") 500 else 1)
        val lessons = hashSetOf<Int>()
        val ids = hashSetOf<String>()
        val pairs = hashSetOf<Pair<String,String>>()
        for (i in 0 until groups.length()) {
            val group = groups.getJSONObject(i)
            val lesson = group.get("id") as Int
            require(group.length()==2 && lesson>0 && lessons.add(lesson))
            val items = group.list("entries",15000)
            for (j in 0 until items.length()) {
                val e = items.getJSONObject(j)
                val entry = e.get("id") as String
                require(e.length()==3 && entryId.matches(entry) && ids.add(entry) && ids.size<=15000)
                val prompt = Session.match(text(e.get("text")))
                val answers = e.list("cs",32)
                require(prompt.isNotBlank())
                for (k in 0 until answers.length()) {
                    val answer = Session.match(text(answers.get(k)))
                    require(answer.isNotBlank() && pairs.add(prompt to answer))
                }
            }
        }
        Book(key,s,-1).validateOptions()
        return key
    }

    // Data only. No SQL, arbitrary file names or executable content in a dictionary update.
    internal fun lex(profile: JSONObject, base: List<Term>, hash: String, archive: Set<String>, reduction: Set<String>): Lex {
        if (!profile.has("lex")) return Lex(base,archive=archive,reduction=reduction)
        val data=profile.getJSONObject("lex")
        if (data.get("base")!=hash) throw Rejected("Doplněk je určen pro jinou základní databázi.")
        require(data.length()==6 && (data.get("version") as Int)>0)
        text(data.get("source"),256)
        text(data.get("license"),4096)
        val corrections=data.getJSONArray("changes")
        val bands=data.getJSONArray("bands")
        require(corrections.length()<=256 && bands.length()<=20000 &&
            corrections.length()+bands.length()>0 && data.toString().toByteArray().size<=LIMIT)
        val changes=linkedMapOf<Pair<String,String>,String>()
        for (i in 0 until corrections.length()) {
            val row=corrections.getJSONArray(i)
            require(row.length()==3)
            val key=text(row.get(0),128) to text(row.get(1),128)
            val value=text(row.get(2),128)
            require(Session.match(value).isNotBlank() && value!=key.second && changes.put(key,value)==null)
        }
        val frequency=hashMapOf<String,Int>()
        for (i in 0 until bands.length()) {
            val row=bands.getJSONArray(i)
            require(row.length()==2 && frequency.put(text(row.get(0),128),row.get(1) as Int)==null)
        }
        return try { Lex(base,changes,frequency,archive,reduction) }
        catch (_: IllegalArgumentException) {
            throw Rejected("Nesouhlasí hesla, opravy nebo pásma. Vrstva musí pokrýt alespoň 90 % aktivních hesel.")
        }
    }

    fun validate(profile: JSONObject): Map<String,JSONObject> {
        if (!profile.has("packages")) return emptyMap()
        val catalog = profile.getJSONArray("packages")
        require(catalog.toString().toByteArray().size <= 2 * LIMIT)
        val result = linkedMapOf<String,JSONObject>()
        val languages = mutableMapOf<String,List<String>>()
        for (i in 0 until catalog.length()) {
            val source = catalog.getJSONObject(i)
            val key = validateSource(source)
            require(result.put(key,source)==null)
            val lang = source.getJSONObject("language")
            val metadata = listOf("name","sample","voices","theme").map { lang.get(it).toString() }
            if (languages.getOrPut(lang.getString("id")) { metadata } != metadata)
                throw Rejected("Zdroje téhož jazyka mají rozdílné nastavení jazyka nebo hlasů.")
        }
        return result
    }

    class Rejected(message: String): IllegalArgumentException(message)

    fun coverage(layer: JSONObject?, lex: Lex): String {
        val total = lex.terms.mapTo(hashSetOf()) { it.es }.size
        val count = lex.frequency.size
        val rows = layer?.getJSONArray("bands")?.length() ?: 0
        val status = if (rows==0) "nenainstalována" else "aktivní"
        val version = if (layer==null) "" else " · doplněk v"+layer.getInt("version")
        val percent = String.format(Locale.forLanguageTag("cs"),"%.2f",100.0*count/total.coerceAtLeast(1))
        return "Frekvenční vrstva: $status$version\nZáznamů: $rows · pokrytí $count z $total ($percent %)"
    }

    private fun newer(version: Int, installed: Int) {
        require(version>0)
        if (version==installed) throw Rejected("Verze $version už je nainstalovaná.")
        if (version<installed) throw Rejected("Starší verze $version nemůže nahradit verzi $installed.")
    }

    fun importZip(profile: JSONObject, input: InputStream): JSONObject {
        val bytes = try { payload(input) }
            catch (_: java.util.zip.ZipException) { throw Rejected("Poškozený ZIP nebo nesouhlasí CRC.") }
            catch (_: IllegalArgumentException) { throw Rejected("Neplatný ZIP, velikost nebo kontrolní součet SHA-256.") }
        val root = try { parse(bytes) }
            catch (_: Exception) { throw Rejected("Neplatný JSON nebo nepodporovaná verze formátu.") }
        if (root.has("lex")) {
            val layer=root.getJSONObject("lex")
            newer(layer.get("version") as Int,profile.optJSONObject("lex")?.getInt("version") ?: 0)
            return JSONObject(profile.toString()).put("lex",layer)
        }
        val incoming = root.list("sources",64)
        val updated = JSONObject(profile.toString())
        val merged = linkedMapOf<String,JSONObject>()
        val existing = updated.optJSONArray("packages") ?: JSONArray()
        for (i in 0 until existing.length()) {
            val s = existing.getJSONObject(i)
            merged[s.getString("package_id")] = s
        }
        val seen = hashSetOf<String>()
        for (i in 0 until incoming.length()) {
            val s = incoming.getJSONObject(i)
            val key = s.get("package_id") as String
            if (!seen.add(key)) throw Rejected("Opakovaný identifikátor zdroje.")
            merged[key]?.let { old ->
                if (old.get("kind")!=s.get("kind")) throw Rejected("Nelze změnit druh existujícího zdroje.")
                newer(s.get("version") as Int,old.getInt("version"))
            }
            merged[key] = s
        }
        updated.put("packages",JSONArray(merged.values.toList()))
        validate(updated)
        for (source in merged.values) {
            val language = source.getJSONObject("language")
            val key = "voice:" + language.getString("id")
            val voices = language.getJSONArray("voices")
            if (updated.has(key) && (0 until voices.length()).none { updated.get(key)==voices.get(it) })
                updated.remove(key)
        }
        return updated
    }
}
