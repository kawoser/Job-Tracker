package com.jobtracker.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Matrix
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/** Applicant details used by the Teletalk auto-fill (port of the browser extension's storage). */
object ApplicantStore {
    const val FILE = "applicant_profiles.json"

    data class Img(val dataUrl: String, val name: String, val mime: String, val size: Int, val width: Int, val height: Int)
    data class Data(
        val profile: Map<String, String>,
        val photo: Img?,
        val signature: Img?,
        val custom: List<Pair<String, String>> = emptyList()
    )

    enum class Kind { TEXT, MULTILINE, DATE, TEL, EMAIL, SELECT, CHECK }

    /** One input of the applicant profile; keys and labels match the BD Job Autofill extension's profile form. */
    data class F(val key: String, val label: String, val kind: Kind = Kind.TEXT, val options: List<String> = emptyList(), val hint: String = "")

    private val yesNo = listOf("Yes", "No")
    private val resultType = listOf("GPA", "Division")

    /** Section title -> inputs. Same sections, order and fields as the extension's profile editor. */
    val sections: List<Pair<String, List<F>>> = listOf(
        "Basic Information" to listOf(
            F("name", "Profile Label (e.g. \"Me\", \"Sister\")"),
            F("fullName", "Full Name (English)"), F("nameBn", "Full Name (বাংলা)"),
            F("fatherName", "Father's Name (English)"), F("fatherBn", "Father's Name (বাংলা)"),
            F("motherName", "Mother's Name (English)"), F("motherBn", "Mother's Name (বাংলা)"),
            F("dateOfBirth", "Date of Birth", Kind.DATE),
            F("gender", "Gender", Kind.SELECT, listOf("Male", "Female", "Other")),
            F("nationality", "Nationality"), F("religion", "Religion"),
            F("maritalStatus", "Marital Status", Kind.SELECT, listOf("Single", "Married")),
            F("spouseName", "Spouse Name (if married)"),
            F("bloodGroup", "Blood Group", Kind.SELECT, listOf("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"))
        ),
        "Identification" to listOf(
            F("nidType", "NID Type", Kind.SELECT, listOf("NID", "Online NID Application Slip", "Not Available")),
            F("nidNo", "NID Number"), F("birthRegNo", "Birth Registration Number"), F("passportNo", "Passport Number (optional)")
        ),
        "Contact" to listOf(
            F("mobile", "Mobile Number", Kind.TEL), F("mobileConfirm", "Confirm Mobile Number", Kind.TEL), F("email", "Email", Kind.EMAIL)
        ),
        "Quota & Department" to listOf(
            F("quota", "Quota"), F("quotaDetails", "Quota Details"),
            F("depStatus", "Departmental Candidate Status", hint = "e.g. Govt. Employee, Other")
        ),
        "Present Address" to listOf(
            F("presentCareOf", "Care Of"), F("presentAddress", "Village / Road / House", Kind.MULTILINE),
            F("presentDistrict", "District"), F("presentUpazila", "Upazila"),
            F("presentPost", "Post Office"), F("presentPostcode", "Post Code")
        ),
        "Permanent Address" to listOf(
            F("sameAsPresent", "Same as present address", Kind.CHECK),
            F("permanentCareOf", "Care Of"), F("permanentAddress", "Village / Road / House", Kind.MULTILINE),
            F("permanentDistrict", "District"), F("permanentUpazila", "Upazila"),
            F("permanentPost", "Post Office"), F("permanentPostcode", "Post Code")
        ),
        "Father's Occupation" to listOf(F("fatherOccupation", "Occupation")),
        "SSC / Equivalent" to listOf(
            F("sscExam", "Exam"), F("sscRoll", "Roll Number"), F("sscGroup", "Group"),
            F("sscGroupOther", "Group (Other, if applicable)"), F("sscBoard", "Board"),
            F("sscBoardOther", "Board (Other, if applicable)"),
            F("sscResultType", "Result Type", Kind.SELECT, resultType), F("sscResult", "Result (GPA)"), F("sscYear", "Passing Year")
        ),
        "HSC / Equivalent" to listOf(
            F("hscExam", "Exam"), F("hscRoll", "Roll Number"), F("hscGroup", "Group"),
            F("hscGroupOther", "Group (Other, if applicable)"), F("hscBoard", "Board"),
            F("hscBoardOther", "Board (Other, if applicable)"),
            F("hscResultType", "Result Type", Kind.SELECT, resultType), F("hscResult", "Result (GPA)"), F("hscYear", "Passing Year")
        ),
        "Graduation / Equivalent Level" to listOf(
            F("graExam", "Examination"), F("graInstitute", "University / Institution"), F("graSubject", "Subject / Degree"),
            F("graResultType", "Result Type", hint = "e.g., CGPA(out of 4)"), F("graResult", "Result (GPA/CGPA)"),
            F("graYear", "Passing Year"), F("graDuration", "Course Duration", hint = "e.g., 04"),
            F("bachelor", "If Applicable (mark Graduation as completed on the application form)", hint = "e.g., Yes, or leave blank if not applicable")
        ),
        "Masters / Equivalent Level" to listOf(
            F("masExam", "Examination"), F("masInstitute", "University / Institution"), F("masSubject", "Subject / Degree"),
            F("masResultType", "Result Type", hint = "e.g., CGPA(out of 4)"), F("masResult", "Result (GPA/CGPA)"),
            F("masYear", "Passing Year"), F("masDuration", "Course Duration", hint = "e.g., 01"),
            F("master", "If Applicable (mark Masters as completed on the application form)", hint = "e.g., Yes, or leave blank if not applicable")
        ),
        "Other Qualifications & Experiences" to listOf(
            F("experienceComputer", "Do you have efficiencies and experience in Word Processing, Email on Computer, operating Fax machine, etc.?", Kind.SELECT, yesNo),
            F("experienceSatlipi", "Do you have minimum computer typing speed of 20 words in English and 20 words in Bangla per minute?", Kind.SELECT, yesNo)
        )
    )

    /** Keys saved by versions up to 2.4 -> the new field keys (a legacy value is only used when the new key is empty). */
    private val legacyKeys: Map<String, List<String>> = mapOf(
        "applicantName" to listOf("fullName"), "nationalId" to listOf("nidNo"), "birthRegistration" to listOf("birthRegNo"),
        "confirmMobile" to listOf("mobileConfirm"),
        "district" to listOf("presentDistrict", "permanentDistrict"), "upazila" to listOf("presentUpazila", "permanentUpazila"),
        "postOffice" to listOf("presentPost", "permanentPost"), "postCode" to listOf("presentPostcode", "permanentPostcode"),
        "sscGpa" to listOf("sscResult"), "hscGpa" to listOf("hscResult"),
        "university" to listOf("graInstitute"), "degree" to listOf("graExam"), "subject" to listOf("graSubject"),
        "cgpa" to listOf("graResult"), "degreeYear" to listOf("graYear")
    )

    private fun migrate(old: Map<String, String>): Map<String, String> {
        val m = old.toMutableMap()
        legacyKeys.forEach { (from, tos) ->
            val v = m[from].orEmpty()
            if (v.isNotBlank()) tos.forEach { to -> if (m[to].isNullOrBlank()) m[to] = v }
            m.remove(from)
        }
        if (m["sscResultType"].isNullOrBlank() && m["sscResult"]?.trim()?.toDoubleOrNull() != null) m["sscResultType"] = "GPA"
        if (m["hscResultType"].isNullOrBlank() && m["hscResult"]?.trim()?.toDoubleOrNull() != null) m["hscResultType"] = "GPA"
        return JvProfile.fromLegacy(m)
    }

    private const val LEGACY_FILE = "applicant_profile.json"

    /** One saved applicant. [id] is stable; the display name is the "Profile Label" field. */
    data class Rec(val id: String, val data: Data)
    data class All(val activeId: String?, val recs: List<Rec>)

    private val defaultData get() = Data(mapOf("nationality" to "Bangladeshi"), null, null)

    fun file(ctx: Context) = File(ctx.filesDir, FILE)

    fun newId() = "profile_${System.currentTimeMillis()}_${(100000..999999).random()}"

    fun displayName(d: Data): String =
        d.profile["name"].orEmpty().ifBlank { d.profile["applicant_name"].orEmpty() }.ifBlank { d.profile["fullName"].orEmpty() }.ifBlank { "Unnamed profile" }

    private fun readImg(o: JSONObject?): Img? {
        if (o == null) return null
        val d = o.optString("dataUrl")
        if (d.isBlank()) return null
        return Img(d, o.optString("name", "upload.jpg"), o.optString("mime", "image/jpeg"), o.optInt("size"), o.optInt("width"), o.optInt("height"))
    }

    private fun writeImg(i: Img) = JSONObject().apply {
        put("dataUrl", i.dataUrl); put("name", i.name); put("mime", i.mime)
        put("size", i.size); put("width", i.width); put("height", i.height)
    }

    private fun readCustom(a: org.json.JSONArray?): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        if (a != null) for (i in 0 until a.length()) {
            val c = a.optJSONObject(i) ?: continue
            val k = c.optString("key").trim()
            if (k.isNotEmpty()) out.add(k to c.optString("value"))
        }
        return out
    }

    /** Reads one stored record (also the single-profile file written by versions up to 2.4.1, which has no id). */
    private fun readRec(o: JSONObject): Rec {
        val p = o.optJSONObject("profile") ?: JSONObject()
        val map = mutableMapOf<String, String>()
        p.keys().forEach { k -> map[k] = p.optString(k) }
        val imgs = o.optJSONObject("images") ?: JSONObject()
        return Rec(
            o.optString("id").ifBlank { newId() },
            Data(migrate(map), readImg(imgs.optJSONObject("photo")), readImg(imgs.optJSONObject("signature")), readCustom(o.optJSONArray("customFields")))
        )
    }

    private fun writeRec(r: Rec) = JSONObject().also { o ->
        o.put("id", r.id)
        o.put("profile", JSONObject().also { p -> r.data.profile.forEach { (k, v) -> p.put(k, v) } })
        o.put("customFields", customJson(r.data))
        o.put("images", JSONObject().also { m ->
            r.data.photo?.let { m.put("photo", writeImg(it)) }
            r.data.signature?.let { m.put("signature", writeImg(it)) }
        })
    }

    fun loadAll(ctx: Context): All {
        try {
            val f = file(ctx)
            if (f.exists()) {
                val o = JSONObject(f.readText())
                val arr = o.optJSONArray("profiles") ?: org.json.JSONArray()
                val recs = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { readRec(it) } }
                val active = o.optString("activeId")
                return All(if (recs.any { it.id == active }) active else recs.firstOrNull()?.id, recs)
            }
            val legacy = File(ctx.filesDir, LEGACY_FILE)
            if (legacy.exists()) {
                val r = readRec(JSONObject(legacy.readText()))
                if (r.data.profile.values.any { it.isNotBlank() } || r.data.photo != null || r.data.signature != null) {
                    val named = if (r.data.profile["name"].isNullOrBlank())
                        r.data.copy(profile = r.data.profile + ("name" to r.data.profile["fullName"].orEmpty().ifBlank { "My profile" }))
                    else r.data
                    val all = All(r.id, listOf(Rec(r.id, named)))
                    saveAll(ctx, all)
                    return all
                }
            }
        } catch (e: Exception) {
        }
        return All(null, emptyList())
    }

    fun saveAll(ctx: Context, all: All) {
        val o = JSONObject()
        o.put("activeId", all.activeId ?: "")
        o.put("profiles", org.json.JSONArray().also { a -> all.recs.forEach { a.put(writeRec(it)) } })
        file(ctx).writeText(o.toString())
    }

    /** The active profile (what Auto-fill uses). */
    fun load(ctx: Context): Data {
        val all = loadAll(ctx)
        return all.recs.firstOrNull { it.id == all.activeId }?.data ?: defaultData
    }

    fun filledCount(d: Data) = JvProfile.filled(d.profile)

    private fun js(s: String) = s.replace("\u2028", "\\u2028").replace("\u2029", "\\u2029")

    private fun customJson(d: Data) = org.json.JSONArray().also { a ->
        d.custom.filter { it.first.isNotBlank() }.forEach { (k, v) -> a.put(JSONObject().put("key", k.trim()).put("value", v)) }
    }

    private val graKeys = listOf("graExam", "graInstitute", "graSubject", "graResultType", "graResult", "graYear", "graDuration", "bachelor")
    private val masKeys = listOf("masExam", "masInstitute", "masSubject", "masResultType", "masResult", "masYear", "masDuration", "master")

    /** Profile for the page script. Unticked Graduation / Masters sections are left out so those inputs stay untouched. */
    fun profileJson(d: Data, fillGra: Boolean = true, fillMas: Boolean = true): String = js(JSONObject().also { o ->
        d.profile.forEach { (k, v) ->
            if (!fillGra && k in graKeys) return@forEach
            if (!fillMas && k in masKeys) return@forEach
            if (k == "sameAsPresent") o.put(k, v == "true") else o.put(k, v)
        }
        o.put("customFields", customJson(d))
    }.toString())

    fun imagesJson(d: Data): String = js(JSONObject().also { m ->
        d.photo?.let { m.put("photo", writeImg(it)) }
        d.signature?.let { m.put("signature", writeImg(it)) }
    }.toString())

    // ---- Graduation / Masters switches (the extension popup's "fill" checkboxes)
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("applicant_prefs", Context.MODE_PRIVATE)
    fun fillGra(ctx: Context) = prefs(ctx).getBoolean("fillGra", true)
    fun fillMas(ctx: Context) = prefs(ctx).getBoolean("fillMas", true)
    fun setFillGra(ctx: Context, v: Boolean) { prefs(ctx).edit().putBoolean("fillGra", v).apply() }
    fun setFillMas(ctx: Context, v: Boolean) { prefs(ctx).edit().putBoolean("fillMas", v).apply() }

    // ---- search (name, Bangla name, parents, mobile digits, NID, email)
    private fun digits(v: String?): String = (v ?: "").filter { it in '0'..'9' }.replace(Regex("^880"), "0")

    fun matches(d: Data, query: String): Boolean {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return true
        val p = d.profile
        if (listOf("name", "applicant_name", "applicant_name_bn", "father_name", "mother_name", "nid_number", "email").any { p[it].orEmpty().lowercase().contains(q) }) return true
        val qd = digits(q)
        if (qd.length >= 2 && (digits(p["mobile"]).contains(qd))) return true
        return false
    }

    // ---- JSON export / import (same flat profile format as the extension, plus optional images)
    val allKeys: Set<String> by lazy { sections.flatMap { it.second.map { f -> f.key } }.toSet() + JvProfile.allKeys }

    fun flatJson(id: String, d: Data, withImages: Boolean = true): JSONObject = JSONObject().also { o ->
        o.put("id", id)
        d.profile.forEach { (k, v) -> if (k == "sameAsPresent") o.put(k, v == "true") else o.put(k, v) }
        o.put("customFields", customJson(d))
        if (withImages && (d.photo != null || d.signature != null)) {
            o.put("images", JSONObject().also { m ->
                d.photo?.let { m.put("photo", writeImg(it)) }
                d.signature?.let { m.put("signature", writeImg(it)) }
            })
        }
    }

    fun backupJson(all: All): String = JSONObject().also { o ->
        o.put("app", "BD Job Autofill")
        o.put("version", "1.5.0")
        o.put("exportedAt", java.time.Instant.now().toString())
        o.put("count", all.recs.size)
        o.put("profiles", org.json.JSONArray().also { a -> all.recs.forEach { a.put(flatJson(it.id, it.data)) } })
    }.toString(2)

    private fun fromFlat(o: JSONObject): Data {
        val map = mutableMapOf<String, String>()
        o.keys().forEach { k ->
            if (k !in allKeys) return@forEach
            val v = o.opt(k)
            map[k] = when {
                v == null || v == JSONObject.NULL -> ""
                v is Boolean -> if (v) "true" else ""
                else -> v.toString()
            }
        }
        if (map["name"].isNullOrBlank()) map["name"] = map["fullName"].orEmpty().ifBlank { "Imported Profile" }
        if (map["maritalStatus"].equals("unmarried", ignoreCase = true)) map["maritalStatus"] = "Single"
        val imgs = o.optJSONObject("images") ?: JSONObject()
        return Data(migrate(map), readImg(imgs.optJSONObject("photo")), readImg(imgs.optJSONObject("signature")), readCustom(o.optJSONArray("customFields")))
    }

    /** Accepts a single profile, an array of profiles, or a backup file with a "profiles" array. */
    fun parseImport(text: String): List<Data> {
        val t = text.trim()
        val items = mutableListOf<JSONObject>()
        if (t.startsWith("[")) {
            val a = org.json.JSONArray(t)
            for (i in 0 until a.length()) a.optJSONObject(i)?.let { items.add(it) }
        } else {
            val o = JSONObject(t)
            val a = o.optJSONArray("profiles")
            if (a != null) { for (i in 0 until a.length()) a.optJSONObject(i)?.let { items.add(it) } } else items.add(o)
        }
        if (items.isEmpty()) throw IllegalArgumentException("No profile records found in the JSON file.")
        return items.map { fromFlat(it) }
    }

    fun sample(): Data = legacySample().let { it.copy(profile = JvProfile.fromLegacy(it.profile)) }

    private fun legacySample(): Data = Data(
        mapOf(
            "name" to "Sample Applicant", "fullName" to "MD. ABDUR RAHIM", "nameBn" to "মোঃ আব্দুর রহিম",
            "fatherName" to "MD. ABDUL KARIM", "fatherBn" to "মোঃ আব্দুল করিম",
            "motherName" to "MST. RAHIMA BEGUM", "motherBn" to "মোছাঃ রহিমা বেগম",
            "dateOfBirth" to "1996-01-01", "gender" to "Male", "nationality" to "Bangladeshi", "religion" to "Islam",
            "maritalStatus" to "Single", "bloodGroup" to "B+", "nidType" to "NID", "nidNo" to "19961234567890123",
            "mobile" to "01700000000", "mobileConfirm" to "01700000000", "email" to "applicant.sample@example.com",
            "quota" to "Not Applicable", "depStatus" to "Not Applicable",
            "presentCareOf" to "MD. ABDUL KARIM", "presentAddress" to "House 12, Road 4, Sector 1",
            "presentDistrict" to "1", "presentUpazila" to "1", "presentPost" to "Uttara", "presentPostcode" to "1230",
            "permanentCareOf" to "MD. ABDUL KARIM", "permanentAddress" to "House 12, Road 4, Sector 1",
            "permanentDistrict" to "1", "permanentUpazila" to "1", "permanentPost" to "Uttara", "permanentPostcode" to "1230",
            "sameAsPresent" to "true", "fatherOccupation" to "Private Service",
            "sscExam" to "S.S.C", "sscRoll" to "100001", "sscGroup" to "Science", "sscBoard" to "Dhaka",
            "sscResultType" to "GPA(out of 5)", "sscResult" to "5.00", "sscYear" to "2012",
            "hscExam" to "H.S.C", "hscRoll" to "200001", "hscGroup" to "Science", "hscBoard" to "Dhaka",
            "hscResultType" to "GPA(out of 5)", "hscResult" to "5.00", "hscYear" to "2014",
            "graExam" to "Honors", "graInstitute" to "University of Dhaka", "graSubject" to "Computer Science",
            "graResultType" to "CGPA(out of 4)", "graResult" to "3.50", "graYear" to "2018", "graDuration" to "04",
            "bachelor" to "B.Sc (Honors) in Computer Science, University of Dhaka, 2018, CGPA 3.50",
            "experienceComputer" to "Yes", "experienceSatlipi" to "No"
        ),
        null, null,
        listOf("Height (Inches)" to "68", "Weight (KG)" to "65")
    )

    /**
     * Same targets as the extension: photo 300x300 JPG (<= 100 KB, cropped to fill),
     * signature 300x80 JPG (<= 60 KB, fitted on white). Throws with a readable message on failure.
     */
    fun processImage(ctx: Context, uri: Uri, photo: Boolean): Img {
        val w = 300
        val h = if (photo) 300 else 80
        val maxBytes = if (photo) 100 * 1024 else 60 * 1024
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > 2400 || bounds.outHeight / sample > 2400) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var src: Bitmap = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw IllegalStateException("Could not read that image.")

        val orientation = try {
            ctx.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val deg = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (deg != 0f) {
            src = Bitmap.createBitmap(src, 0, 0, src.width, src.height, Matrix().apply { postRotate(deg) }, true)
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(AColor.WHITE)
        val scale = if (photo) maxOf(w.toFloat() / src.width, h.toFloat() / src.height)
        else minOf(w.toFloat() / src.width, h.toFloat() / src.height)
        val dw = src.width * scale
        val dh = src.height * scale
        canvas.drawBitmap(src, null, RectF((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f), null)

        var q = 92
        while (q >= 35) {
            val bos = ByteArrayOutputStream()
            out.compress(Bitmap.CompressFormat.JPEG, q, bos)
            val bytes = bos.toByteArray()
            if (bytes.size <= maxBytes) {
                val url = "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
                return Img(url, if (photo) "photo.jpg" else "signature.jpg", "image/jpeg", bytes.size, w, h)
            }
            q -= 7
        }
        throw IllegalStateException("Could not compress the image below ${maxBytes / 1024} KB. Please choose a simpler or smaller source image.")
    }
}
