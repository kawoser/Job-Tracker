package com.jobtracker.app

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * The Job Vault "Autofill Profile": same keys, same rules and same validation as the Job Vault app, so the
 * ported Job Vault Teletalk script (assets/jv_autofill.js) fills the application form from it unchanged.
 */
object JvProfile {
    val schools = listOf("ssc", "hsc")
    val highers = listOf("graduation", "masters")
    const val MAX_EXPERIENCE = 10

    private val schoolKeys = listOf("exam", "board", "board_other", "roll", "group", "group_other", "result", "gpa", "year")
    private val higherKeys = listOf("exam", "institution", "institution_other", "degree", "result", "gpa", "year", "duration")
    val expKeys = listOf("employed_on", "organization", "designation", "address", "from", "to", "current", "description")
    val addrKeys = listOf("care_of", "village_road", "district", "upazila", "post_office", "post_code")

    /** Every key the profile can hold. */
    val allKeys: Set<String> by lazy {
        val s = mutableSetOf(
            "applicant_name", "applicant_name_bn", "father_name", "father_name_bn", "mother_name", "mother_name_bn",
            "dob", "nationality", "religion", "gender", "marital_status", "spouse_name",
            "national_id", "nid_number", "birth_registration", "birth_registration_number", "passport_id", "passport_number",
            "mobile", "email", "quota", "quota_details", "is_dictation_required", "departmental_status",
            "same_address", "experience_applicable", "experience_count", "computer_skills"
        )
        listOf("present", "permanent").forEach { p -> addrKeys.forEach { s.add(p + "_" + it) } }
        schools.forEach { p -> schoolKeys.forEach { s.add(p + "_" + it) } }
        highers.forEach { p -> higherKeys.forEach { s.add(p + "_" + it) }; s.add(p + "_applicable") }
        for (i in 0 until MAX_EXPERIENCE) expKeys.forEach { s.add("experience_${i}_$it") }
        s
    }

    fun v(m: Map<String, String>, k: String) = m[k].orEmpty().trim()
    fun on(m: Map<String, String>, k: String) = m[k] == "true"
    fun count(m: Map<String, String>) = (m["experience_count"]?.toIntOrNull() ?: 1).coerceIn(1, MAX_EXPERIENCE)

    /** Any real value saved (the switches and the experience counter do not count). */
    fun hasData(m: Map<String, String>) = m.any { (k, x) ->
        x.isNotBlank() && k in allKeys && k != "same_address" && k != "experience_count" && !k.endsWith("_applicable")
    }

    fun filled(m: Map<String, String>) = m.count { (k, x) ->
        x.isNotBlank() && k in allKeys && k != "same_address" && k != "experience_count" && !k.endsWith("_applicable") && x != "false"
    }

    // ------------------------------------------------------------------ validation

    private fun parseDmy(s: String): java.util.Date? = try {
        SimpleDateFormat("dd-MM-yyyy", Locale.US).apply { isLenient = false }.parse(s)
    } catch (e: Exception) { null }

    /** key -> message, same checks and wording as Job Vault. Empty map = valid. */
    fun validate(m: Map<String, String>): Map<String, String> {
        val e = linkedMapOf<String, String>()
        fun x(k: String) = v(m, k)
        if (x("mobile").isNotEmpty() && !Regex("01[3-9]\\d{8}").matches(x("mobile"))) e["mobile"] = "১১ ডিজিটের নম্বর দিন (01XXXXXXXXX)"
        if (x("email").isNotEmpty() && !android.util.Patterns.EMAIL_ADDRESS.matcher(x("email")).matches()) e["email"] = "সঠিক ইমেইল দিন"
        if (x("dob").isNotEmpty() && parseDmy(x("dob")) == null) e["dob"] = "তারিখ DD-MM-YYYY ফরম্যাটে দিন"
        if (x("nid_number").isNotEmpty() && !Regex("\\d{10}|\\d{13}|\\d{17}").matches(x("nid_number"))) e["nid_number"] = "NID ১০, ১৩ বা ১৭ ডিজিটের হতে হবে"
        if (x("birth_registration_number").isNotEmpty() && !Regex("\\d{17}").matches(x("birth_registration_number"))) e["birth_registration_number"] = "জন্মনিবন্ধন ১৭ ডিজিটের হতে হবে"
        if (x("passport_number").isNotEmpty() && !Regex("[A-Za-z0-9]{6,15}").matches(x("passport_number"))) e["passport_number"] = "পাসপোর্ট নম্বর ৬-১৫ অক্ষরের হতে হবে"
        listOf("present", "permanent").forEach { p ->
            val k = p + "_post_code"
            if (x(k).isNotEmpty() && !Regex("\\d{4}").matches(x(k))) e[k] = "পোস্ট কোড ৪ ডিজিটের"
        }
        val levels = schools + highers.filter { on(m, it + "_applicable") }
        levels.forEach { p ->
            val max = if (x(p + "_result").contains("out of 4")) 4.0 else 5.0
            val g = x(p + "_gpa")
            if (g.isNotEmpty()) {
                val d = g.toDoubleOrNull()
                if (d == null || d < 1.0 || d > max) e[p + "_gpa"] = if (max == 4.0) "১.০০ থেকে ৪.০০ এর মধ্যে দিন" else "১.০০ থেকে ৫.০০ এর মধ্যে দিন"
            }
        }
        schools.forEach { p ->
            val k = p + "_roll"
            if (x(k).isNotEmpty() && !Regex("\\d{1,20}").matches(x(k))) e[k] = "রোল নম্বর শুধু সংখ্যা হতে হবে"
        }
        if (on(m, "experience_applicable")) for (i in 0 until count(m)) {
            val f = x("experience_${i}_from"); val t = x("experience_${i}_to")
            val current = on(m, "experience_${i}_current")
            if (f.isNotEmpty() && parseDmy(f) == null) e["experience_${i}_from"] = "DD-MM-YYYY ফরম্যাটে দিন"
            if (!current && t.isNotEmpty() && parseDmy(t) == null) e["experience_${i}_to"] = "DD-MM-YYYY ফরম্যাটে দিন"
            val df = parseDmy(f); val dt = parseDmy(t)
            if (!current && df != null && dt != null && dt.before(df)) e["experience_${i}_to"] = "শেষের তারিখ শুরুর আগে হতে পারে না"
        }
        return e
    }

    // ------------------------------------------------------------------ cleaning and script data

    /** Drops values of fields that are hidden by the current choices, so they are never filled by mistake. */
    fun clean(raw: Map<String, String>): Map<String, String> {
        val m = raw.mapValues { it.value.trim() }.toMutableMap()
        fun drop(vararg ks: String) = ks.forEach { m.remove(it) }
        if (v(m, "national_id") != "Yes") drop("nid_number")
        if (v(m, "birth_registration") != "Yes") drop("birth_registration_number")
        if (v(m, "passport_id") != "Yes") drop("passport_number")
        if (v(m, "marital_status") != "Married") drop("spouse_name")
        if (v(m, "quota").let { it.isEmpty() || it == "Not Applicable" }) drop("quota_details")
        if (v(m, "quota") != "Physically Challenged") drop("is_dictation_required")
        schools.forEach { p ->
            if (v(m, p + "_board") != "Other") drop(p + "_board_other")
            if (v(m, p + "_group") != "Other") drop(p + "_group_other")
            if (!v(m, p + "_result").startsWith("GPA")) drop(p + "_gpa")
        }
        highers.forEach { p ->
            if (!on(m, p + "_applicable")) higherKeys.forEach { drop(p + "_" + it) }
            else {
                if (!v(m, p + "_result").startsWith("CGPA")) drop(p + "_gpa")
                if (v(m, p + "_institution") != "Other") drop(p + "_institution_other")
            }
        }
        if (!on(m, "experience_applicable")) {
            for (i in 0 until MAX_EXPERIENCE) expKeys.forEach { drop("experience_${i}_$it") }
        } else {
            val n = count(m)
            for (i in n until MAX_EXPERIENCE) expKeys.forEach { drop("experience_${i}_$it") }
            for (i in 0 until n) if (on(m, "experience_${i}_current")) drop("experience_${i}_to")
            m["experience_count"] = n.toString()
        }
        if (on(m, "same_address")) addrKeys.forEach { m["permanent_$it"] = v(m, "present_$it") }
        return m.filterValues { it.isNotEmpty() }
    }

    /** Values the Job Vault script reads (text values + photo_image / signature_image as base64). */
    fun scriptData(d: ApplicantStore.Data, imagesOnly: Boolean): JSONObject = JSONObject().also { o ->
        if (imagesOnly) o.put("__images_only", true)
        else d.profile.forEach { (k, x) -> if (k in allKeys && x.isNotBlank()) o.put(k, x) }
        d.photo?.let { o.put("photo_image", it.dataUrl.substringAfter(",")) }
        d.signature?.let { o.put("signature_image", it.dataUrl.substringAfter(",")) }
    }

    // ------------------------------------------------------------------ profiles saved by earlier versions

    private fun legacyDate(s: String): String {
        val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$").find(s.trim()) ?: return s.trim()
        return "${m.groupValues[3]}-${m.groupValues[2]}-${m.groupValues[1]}"
    }

    /**
     * Profiles saved by 2.4 - 2.8 used the browser-extension keys. Fill the Job Vault keys from them (only where the
     * Job Vault key is still empty). The old keys stay in the file, untouched.
     */
    fun fromLegacy(old: Map<String, String>): Map<String, String> {
        if (old.keys.none { it !in allKeys && it in legacyMap.keys }) return old
        val m = old.toMutableMap()
        fun put(k: String, v: String?) { if (!v.isNullOrBlank() && m[k].isNullOrBlank()) m[k] = v.trim() }
        legacyMap.forEach { (from, to) -> put(to, old[from]) }
        put("dob", old["dateOfBirth"]?.let { legacyDate(it) })
        if (!old["nidNo"].isNullOrBlank() || old["nidType"] == "NID") put("national_id", "Yes")
        if (!old["birthRegNo"].isNullOrBlank()) put("birth_registration", "Yes")
        if (!old["passportNo"].isNullOrBlank()) put("passport_id", "Yes")
        if (m["gender"] !in JvLists.genders) m.remove("gender")
        if (m["marital_status"] !in JvLists.marital) m.remove("marital_status")
        if (m["nationality"] !in JvLists.nationalities) m.remove("nationality")
        if (m["religion"] !in JvLists.religions) m.remove("religion")
        if (m["quota"] !in JvLists.quotas) m.remove("quota")
        if (m["departmental_status"] !in JvLists.departmental) m.remove("departmental_status")
        listOf("present", "permanent").forEach { p ->
            if (m[p + "_district"] !in JvLists.districts) m.remove(p + "_district")
        }
        put("same_address", if (old["sameAsPresent"] == "true") "true" else null)
        schools.forEach { p ->
            val g = old[p + "Group"].orEmpty()
            if (g.isNotBlank() && g !in JvLists.groups) { m[p + "_group"] = "Other"; m[p + "_group_other"] = g }
            val b = old[p + "Board"].orEmpty()
            if (b.isNotBlank() && b !in JvLists.hscBoards) { m[p + "_board"] = "Other"; m[p + "_board_other"] = b }
            val rt = old[p + "ResultType"].orEmpty()
            val res = old[p + "Result"].orEmpty()
            if (rt.startsWith("GPA")) { m[p + "_result"] = if (rt.contains("4")) "GPA(out of 4)" else "GPA(out of 5)"; put(p + "_gpa", res) }
            else if (rt.isNotBlank()) m[p + "_result"] = rt
        }
        listOf("gra" to "graduation", "mas" to "masters").forEach { (a, p) ->
            val any = listOf("Exam", "Institute", "Subject", "Result", "Year").any { !old[a + it].isNullOrBlank() }
            if (any) m[p + "_applicable"] = "true"
            val rt = old[a + "ResultType"].orEmpty(); val res = old[a + "Result"].orEmpty()
            if (rt.isNotBlank()) { m[p + "_result"] = rt; if (rt.startsWith("CGPA")) put(p + "_gpa", res) }
            val dur = old[a + "Duration"].orEmpty().trim()
            if (dur.isNotBlank()) {
                val c = durationsOf(p).firstOrNull { it.startsWith(dur.padStart(2, '0')) || it == dur }
                if (c != null) put(p + "_duration", c)
            }
            val inst = old[a + "Institute"].orEmpty()
            if (inst.isNotBlank() && inst !in JvLists.universities) { m[p + "_institution"] = "Other"; m[p + "_institution_other"] = inst }
        }
        if (old["experienceComputer"] == "Yes" || old["experienceComputer"] == "No") put("computer_skills", old["experienceComputer"])
        return m
    }

    private fun durationsOf(p: String) = if (p == "graduation") JvLists.graDurations else JvLists.masDurations

    private val legacyMap = mapOf(
        "fullName" to "applicant_name", "nameBn" to "applicant_name_bn", "fatherName" to "father_name", "fatherBn" to "father_name_bn",
        "motherName" to "mother_name", "motherBn" to "mother_name_bn", "gender" to "gender", "nationality" to "nationality",
        "religion" to "religion", "maritalStatus" to "marital_status", "spouseName" to "spouse_name",
        "nidNo" to "nid_number", "birthRegNo" to "birth_registration_number", "passportNo" to "passport_number",
        "mobile" to "mobile", "email" to "email", "quota" to "quota", "quotaDetails" to "quota_details", "depStatus" to "departmental_status",
        "presentCareOf" to "present_care_of", "presentAddress" to "present_village_road", "presentDistrict" to "present_district",
        "presentUpazila" to "present_upazila", "presentPost" to "present_post_office", "presentPostcode" to "present_post_code",
        "permanentCareOf" to "permanent_care_of", "permanentAddress" to "permanent_village_road", "permanentDistrict" to "permanent_district",
        "permanentUpazila" to "permanent_upazila", "permanentPost" to "permanent_post_office", "permanentPostcode" to "permanent_post_code",
        "sscExam" to "ssc_exam", "sscRoll" to "ssc_roll", "sscGroup" to "ssc_group", "sscBoard" to "ssc_board", "sscYear" to "ssc_year",
        "hscExam" to "hsc_exam", "hscRoll" to "hsc_roll", "hscGroup" to "hsc_group", "hscBoard" to "hsc_board", "hscYear" to "hsc_year",
        "graExam" to "graduation_exam", "graInstitute" to "graduation_institution", "graSubject" to "graduation_degree", "graYear" to "graduation_year",
        "masExam" to "masters_exam", "masInstitute" to "masters_institution", "masSubject" to "masters_degree", "masYear" to "masters_year"
    )
}
