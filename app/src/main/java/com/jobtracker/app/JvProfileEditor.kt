package com.jobtracker.app

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun decodeImg(img: ApplicantStore.Img?) = try {
    img?.let {
        val b = Base64.decode(it.dataUrl.substringAfter(","), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap()
    }
} catch (e: Exception) {
    null
}

/** Section a validation key belongs to (so sections with a problem can be opened). */
private fun sectionOf(k: String): String = when {
    k == "mobile" || k == "email" -> "contact"
    k == "dob" -> "personal"
    k == "nid_number" || k == "birth_registration_number" || k == "passport_number" -> "ids"
    k.startsWith("present_") -> "present"
    k.startsWith("permanent_") -> "permanent"
    k.startsWith("ssc_") -> "ssc"
    k.startsWith("hsc_") -> "hsc"
    k.startsWith("graduation_") -> "graduation"
    k.startsWith("masters_") -> "masters"
    k.startsWith("experience_") -> "experience"
    else -> "names"
}

/**
 * The Job Vault "Autofill Profile": collapsible sections (Name Information, Personal Details, Identity Documents,
 * Contact Information, Quota & Department, Photo & Signature, Present / Permanent Address, SSC, HSC, Graduation,
 * Masters, Job Experiences, Other Qualifications) with the same fields, lists and validation.
 */
@Composable
fun JvProfileEditor(
    heading: String,
    note: String,
    data: ApplicantStore.Data,
    onSave: (ApplicantStore.Data) -> Unit,
    onDelete: (() -> Unit)?,
    onExport: (ApplicantStore.Data) -> Unit,
    onBack: () -> Unit
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val values = remember(data) {
        mutableStateMapOf<String, String>().also {
            it.putAll(data.profile)
            if (it["nationality"].isNullOrBlank()) it["nationality"] = "Bangladeshi"
        }
    }
    var photo by remember(data) { mutableStateOf(data.photo) }
    var signature by remember(data) { mutableStateOf(data.signature) }
    var status by remember(data) { mutableStateOf(note) }
    var showErrors by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val open = remember { mutableStateListOf("names") }
    val errors: Map<String, String> = if (showErrors) JvProfile.validate(JvProfile.clean(values)) else emptyMap()

    fun pick(isPhoto: Boolean) = { uri: android.net.Uri? ->
        if (uri != null) scope.launch {
            status = "Preparing ${if (isPhoto) "photo" else "signature"}…"
            try {
                val img = withContext(Dispatchers.IO) { ApplicantStore.processImage(ctx, uri, isPhoto) }
                if (isPhoto) photo = img else signature = img
                status = "${if (isPhoto) "Photo" else "Signature"} prepared. Save the profile to keep it."
            } catch (e: Exception) {
                status = e.message ?: "Could not process that image."
            }
        }
        Unit
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent(), pick(true))
    val signPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent(), pick(false))

    fun build(): ApplicantStore.Data? {
        val withName = values.toMutableMap()
        if (withName["name"].isNullOrBlank()) withName["name"] = withName["applicant_name"].orEmpty().trim()
        val cleaned = JvProfile.clean(withName)
        val errs = JvProfile.validate(cleaned)
        if (errs.isNotEmpty()) {
            showErrors = true
            errs.keys.map { sectionOf(it) }.distinct().forEach { if (it !in open) open.add(it) }
            status = "${errs.size} টি ঘরে সমস্যা আছে, লাল ঘরগুলো ঠিক করুন"
            return null
        }
        return ApplicantStore.Data(cleaned, photo, signature, data.custom)
    }

    fun toggle(k: String) { if (k in open) open.remove(k) else open.add(k) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
            Column(Modifier.weight(1f)) {
                Text("Autofill Profile", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(heading, fontSize = 12.sp, color = cs.onSurfaceVariant)
            }
            Text("${JvProfile.filled(values)} filled", fontSize = 12.sp, color = cs.onSurfaceVariant)
        }
        Text(
            "Fill once, then tap Auto-fill on the Teletalk application page. Stored only on this device (and your private Drive backup).",
            fontSize = 12.sp, color = cs.onSurfaceVariant
        )
        if (status.isNotEmpty()) Text(status, color = if (showErrors && errors.isNotEmpty()) cs.error else cs.primary, fontSize = 13.sp)

        TF(values, errors, "name", "Profile name (shown in the list)")

        Section("Name Information", "names", open, ::toggle, errors) {
            TF(values, errors, "applicant_name", "Applicant's Name", caps = true)
            TF(values, errors, "applicant_name_bn", "আবেদনকারীর নাম (বাংলায়)")
            TF(values, errors, "father_name", "Father's Name", caps = true)
            TF(values, errors, "father_name_bn", "পিতার নাম (বাংলায়)")
            TF(values, errors, "mother_name", "Mother's Name", caps = true)
            TF(values, errors, "mother_name_bn", "মাতার নাম (বাংলায়)")
        }
        Section("Personal Details", "personal", open, ::toggle, errors) {
            DateTF(values, errors, "dob", "Date of Birth")
            DD(values, "nationality", "Nationality", JvLists.nationalities)
            DD(values, "religion", "Religion", JvLists.religions)
            DD(values, "gender", "Gender", JvLists.genders)
            DD(values, "marital_status", "Marital Status", JvLists.marital)
            if (values["marital_status"] == "Married") TF(values, errors, "spouse_name", "Spouse Name", caps = true)
        }
        Section("Identity Documents", "ids", open, ::toggle, errors) {
            DD(values, "national_id", "National ID", JvLists.yesNo)
            if (values["national_id"] == "Yes") TF(values, errors, "nid_number", "National ID Number", KeyboardType.Number, digits = true, max = 17)
            DD(values, "birth_registration", "Birth Registration", JvLists.yesNo)
            if (values["birth_registration"] == "Yes") TF(values, errors, "birth_registration_number", "Birth Registration Number", KeyboardType.Number, digits = true, max = 17)
            DD(values, "passport_id", "Passport ID", JvLists.yesNo)
            if (values["passport_id"] == "Yes") TF(values, errors, "passport_number", "Passport Number", caps = true, max = 15)
        }
        Section("Contact Information", "contact", open, ::toggle, errors) {
            TF(values, errors, "mobile", "Mobile Number", KeyboardType.Phone, digits = true, max = 11, placeholder = "01XXXXXXXXX",
                helper = "Confirm Mobile Number ফর্মে একই নম্বর দিয়ে পূরণ হবে।")
            TF(values, errors, "email", "Email", KeyboardType.Email)
        }
        Section("Quota & Department", "quota", open, ::toggle, errors) {
            DD(values, "quota", "Quota", JvLists.quotas)
            if (values["quota"].orEmpty().let { it.isNotEmpty() && it != "Not Applicable" }) {
                TF(values, errors, "quota_details", "Quota Details (নাম, সনদ নং, তারিখ ইত্যাদি)", max = 100)
            }
            if (values["quota"] == "Physically Challenged") DD(values, "is_dictation_required", "Dictation writer (শ্রুতি লেখক) required?", JvLists.yesNo)
            DD(values, "departmental_status", "Departmental Status", JvLists.departmental)
        }
        Section("Photo & Signature", "photo", open, ::toggle, errors) {
            Text(
                "Prepared as JPG: photo 300×300 (≤100 KB), signature 300×80 (≤60 KB). They upload automatically on the Teletalk Preview page.",
                fontSize = 12.sp, color = cs.onSurfaceVariant
            )
            ImageBox("Photo (300×300)", photo, 150.dp, 150.dp, onPick = { photoPicker.launch("image/*") }, onRemove = { photo = null })
            ImageBox("Signature (300×80)", signature, 300.dp, 80.dp, onPick = { signPicker.launch("image/*") }, onRemove = { signature = null })
        }
        Section("Present Address", "present", open, ::toggle, errors) { AddressFields(values, errors, "present", false) }
        Section("Permanent Address", "permanent", open, ::toggle, errors) {
            val same = values["same_address"] == "true"
            CB("Same as present address", same) { on ->
                values["same_address"] = if (on) "true" else ""
                if (on) JvProfile.addrKeys.forEach { values["permanent_$it"] = values["present_$it"].orEmpty() }
            }
            AddressFields(values, errors, "permanent", same)
        }
        SchoolSection(values, errors, "ssc", "SSC / Equivalent Level", JvLists.sscExams, JvLists.boards, JvLists.schoolResults, open, ::toggle)
        SchoolSection(values, errors, "hsc", "HSC / Equivalent Level", JvLists.hscExams, JvLists.hscBoards, JvLists.hscResults, open, ::toggle)
        HigherSection(values, errors, "graduation", "Graduation / Equivalent Level", JvLists.graExams, JvLists.graDurations, JvLists.graResults, open, ::toggle)
        HigherSection(values, errors, "masters", "Masters / Equivalent Level", JvLists.masExams, JvLists.masDurations, JvLists.masResults, open, ::toggle)
        Section("Job Experiences", "experience", open, ::toggle, errors) {
            CB("If Applicable", values["experience_applicable"] == "true") { values["experience_applicable"] = if (it) "true" else "" }
            if (values["experience_applicable"] == "true") {
                val n = JvProfile.count(values)
                for (i in 0 until n) {
                    OutlineBox(Modifier.fillMaxWidth(), 12.dp) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Experience ${i + 1}", fontWeight = FontWeight.SemiBold)
                            DD(values, "experience_${i}_employed_on", "Employed On", JvLists.employedOn)
                            TF(values, errors, "experience_${i}_organization", "Organization")
                            TF(values, errors, "experience_${i}_designation", "Designation")
                            TF(values, errors, "experience_${i}_address", "Address")
                            DateTF(values, errors, "experience_${i}_from", "From")
                            val cur = values["experience_${i}_current"] == "true"
                            DateTF(values, errors, "experience_${i}_to", "To", enabled = !cur)
                            CB("Currently working here", cur) { values["experience_${i}_current"] = if (it) "true" else "" }
                            TF(values, errors, "experience_${i}_description", "Description", lines = 3)
                            if (n > 1) TextButton(onClick = {
                                for (j in i until n - 1) JvProfile.expKeys.forEach { values["experience_${j}_$it"] = values["experience_${j + 1}_$it"].orEmpty() }
                                JvProfile.expKeys.forEach { values.remove("experience_${n - 1}_$it") }
                                values["experience_count"] = (n - 1).toString()
                            }) { Text("Remove") }
                        }
                    }
                }
                if (n < JvProfile.MAX_EXPERIENCE) JvOutlinedButton(onClick = { values["experience_count"] = (n + 1).toString() }) { Text("+ Add more experience") }
            }
        }
        Section("Other Qualifications / Experiences", "other", open, ::toggle, errors) {
            DD(values, "computer_skills", "Do you have Computer Skills?", JvLists.yesNo)
        }

        if (status.isNotEmpty()) Text(status, color = if (showErrors && errors.isNotEmpty()) cs.error else cs.primary, fontSize = 13.sp)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (onDelete != null) Jv3DButton(onClick = { confirmDelete = true }, filled = false, modifier = Modifier.weight(1f)) { Text("Delete") }
            Jv3DButton(onClick = { build()?.let { onSave(it) } }, modifier = Modifier.weight(1f)) { Text("Save Profile") }
        }
        JvOutlinedButton(onClick = { build()?.let { onExport(it) } }) { Text("Export this profile (JSON)") }
        Spacer(Modifier.height(24.dp))
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete profile?") },
            text = { Text("Delete this profile with its photo and signature? This cannot be undone.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
}

// ---------------------------------------------------------------------------------------------- sections

@Composable
private fun Section(
    title: String, key: String, open: List<String>, toggle: (String) -> Unit, errors: Map<String, String>,
    content: @Composable ColumnScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val expanded = key in open
    val bad = errors.keys.any { sectionOf(it) == key }
    OutlineBox(Modifier.fillMaxWidth(), 16.dp, borderColor = if (bad) cs.error else null) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable { toggle(key) }.padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontWeight = FontWeight.SemiBold, color = if (bad) cs.error else cs.onSurface, modifier = Modifier.weight(1f))
                Text(if (expanded) "Collapse" else "Expand", fontSize = 12.sp, color = cs.primary)
            }
            AnimatedVisibility(expanded) {
                Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
            }
        }
    }
}

@Composable
private fun AddressFields(values: MutableMap<String, String>, errors: Map<String, String>, p: String, mirror: Boolean) {
    fun src(k: String) = if (mirror) "present_$k" else "${p}_$k"
    TF(values, errors, "${p}_care_of", "Care Of", enabled = !mirror, src = src("care_of"))
    TF(values, errors, "${p}_village_road", "Village / Road / House / Flat", lines = 2, enabled = !mirror, src = src("village_road"))
    DD(values, "${p}_district", "District", JvLists.districts, enabled = !mirror, src = src("district"))
    TF(values, errors, "${p}_upazila", "Upazila / P.S.", enabled = !mirror, src = src("upazila"))
    TF(values, errors, "${p}_post_office", "Post Office", enabled = !mirror, src = src("post_office"))
    TF(values, errors, "${p}_post_code", "Post Code", KeyboardType.Number, digits = true, max = 4, enabled = !mirror, src = src("post_code"))
}

@Composable
private fun SchoolSection(
    values: MutableMap<String, String>, errors: Map<String, String>, p: String, title: String,
    exams: List<String>, boards: List<String>, results: List<String>, open: List<String>, toggle: (String) -> Unit
) {
    Section(title, p, open, toggle, errors) {
        DD(values, "${p}_exam", "Exam", exams)
        DD(values, "${p}_board", "Board", boards)
        if (values["${p}_board"] == "Other") TF(values, errors, "${p}_board_other", "Board (Other)")
        TF(values, errors, "${p}_roll", "Roll Number", KeyboardType.Number, digits = true, max = 20)
        DD(values, "${p}_group", "Group", JvLists.groups)
        if (values["${p}_group"] == "Other") TF(values, errors, "${p}_group_other", "Group (Other)")
        DD(values, "${p}_result", "Result", results)
        if (values["${p}_result"].orEmpty().startsWith("GPA")) {
            TF(values, errors, "${p}_gpa", if (values["${p}_result"]!!.contains("out of 4")) "GPA (1.00 – 4.00)" else "GPA (1.00 – 5.00)", KeyboardType.Decimal, max = 4)
        }
        DD(values, "${p}_year", "Passing Year", JvLists.years)
    }
}

@Composable
private fun HigherSection(
    values: MutableMap<String, String>, errors: Map<String, String>, p: String, title: String,
    exams: List<String>, durations: List<String>, results: List<String>, open: List<String>, toggle: (String) -> Unit
) {
    Section(title, p, open, toggle, errors) {
        CB("If Applicable", values["${p}_applicable"] == "true") { values["${p}_applicable"] = if (it) "true" else "" }
        if (values["${p}_applicable"] == "true") {
            DD(values, "${p}_exam", "Examination", exams)
            DD(values, "${p}_institution", "University / Institution", JvLists.universities)
            if (values["${p}_institution"] == "Other") TF(values, errors, "${p}_institution_other", "University / Institution (Other)")
            TF(values, errors, "${p}_degree", "Subject / Degree")
            DD(values, "${p}_duration", "Course Duration", durations)
            DD(values, "${p}_result", "Result", results)
            if (values["${p}_result"].orEmpty().startsWith("CGPA")) {
                TF(values, errors, "${p}_gpa", if (values["${p}_result"]!!.contains("out of 4")) "CGPA (1.00 – 4.00)" else "CGPA (1.00 – 5.00)", KeyboardType.Decimal, max = 4)
            }
            DD(values, "${p}_year", "Passing Year", JvLists.years)
        }
    }
}

// ---------------------------------------------------------------------------------------------- fields

@Composable
private fun TF(
    values: MutableMap<String, String>, errors: Map<String, String>, key: String, label: String,
    kb: KeyboardType = KeyboardType.Text, digits: Boolean = false, caps: Boolean = false, max: Int = 0, lines: Int = 1,
    placeholder: String? = null, helper: String? = null, enabled: Boolean = true, src: String = key
) {
    val err = errors[key]
    OutlinedTextField(
        value = values[src].orEmpty(),
        onValueChange = {
            var s = it
            if (digits) s = s.filter { c -> c.isDigit() }
            if (caps) s = s.uppercase()
            if (max > 0) s = s.take(max)
            values[key] = s
        },
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        supportingText = (err ?: helper)?.let { { Text(it) } },
        isError = err != null,
        enabled = enabled,
        singleLine = lines == 1,
        minLines = lines,
        keyboardOptions = KeyboardOptions(keyboardType = kb),
        shape = RoundedCornerShape(12.dp),
        colors = fieldColors(),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun DateTF(values: MutableMap<String, String>, errors: Map<String, String>, key: String, label: String, enabled: Boolean = true) {
    var pick by remember { mutableStateOf(false) }
    val err = errors[key]
    OutlinedTextField(
        value = values[key].orEmpty(),
        onValueChange = { values[key] = it.filter { c -> c.isDigit() || c == '-' }.take(10) },
        label = { Text("$label (DD-MM-YYYY)") },
        supportingText = err?.let { { Text(it) } },
        isError = err != null,
        enabled = enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        trailingIcon = { TextButton(onClick = { pick = true }, enabled = enabled) { Text("Pick") } },
        shape = RoundedCornerShape(12.dp),
        colors = fieldColors(),
        modifier = Modifier.fillMaxWidth()
    )
    if (pick) DateDialog(
        onDate = { iso ->
            val p = iso.split("-")
            if (p.size == 3) values[key] = "${p[2]}-${p[1]}-${p[0]}"
        },
        onDismiss = { pick = false }
    )
}

/** Dropdown; lists longer than 12 entries (districts, universities, years, boards) open a searchable list. */
@Composable
private fun DD(
    values: MutableMap<String, String>, key: String, label: String, options: List<String>,
    enabled: Boolean = true, src: String = key
) {
    val shown = values[src].orEmpty()
    if (options.size > 12) {
        var open by remember { mutableStateOf(false) }
        var q by remember { mutableStateOf("") }
        Box(Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = shown, onValueChange = {}, readOnly = true, enabled = enabled,
                label = { Text(label) },
                trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
                shape = RoundedCornerShape(12.dp), colors = fieldColors(), modifier = Modifier.fillMaxWidth()
            )
            if (enabled) Box(Modifier.matchParentSize().clickable { q = ""; open = true })
        }
        if (open) {
            val list = options.filter { q.isBlank() || it.contains(q.trim(), ignoreCase = true) }
            AlertDialog(
                onDismissRequest = { open = false },
                title = { Text(label) },
                text = {
                    Column {
                        OutlinedTextField(
                            value = q, onValueChange = { q = it }, singleLine = true, label = { Text("Search") },
                            shape = RoundedCornerShape(12.dp), colors = fieldColors(), modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        LazyColumn(Modifier.heightIn(max = 320.dp)) {
                            items(list) { o ->
                                Text(
                                    o, modifier = Modifier.fillMaxWidth().clickable { values[key] = o; open = false }.padding(vertical = 12.dp),
                                    fontWeight = if (o == shown) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } },
                dismissButton = { TextButton(onClick = { values[key] = ""; open = false }) { Text("Clear") } }
            )
        }
    } else {
        DropdownField(label, shown, listOf("Select") + options, 0) { if (enabled) values[key] = if (it == "Select") "" else it }
    }
}

@Composable
private fun CB(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, fontSize = 14.sp)
    }
}

@Composable
private fun ImageBox(
    label: String, img: ApplicantStore.Img?, w: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp,
    onPick: () -> Unit, onRemove: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val bmp = remember(img) { decodeImg(img) }
    OutlineBox(Modifier.fillMaxWidth(), 12.dp) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, fontSize = 13.sp, color = cs.onSurfaceVariant)
            Box(
                Modifier.size(w, h).widthIn(max = 300.dp)
                    .background(cs.surfaceContainerLow, RoundedCornerShape(8.dp))
                    .border(1.dp, cs.outline.copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (bmp != null) Image(bmp, contentDescription = label, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                else Text("None saved", fontSize = 12.sp, color = cs.onSurfaceVariant)
            }
            if (img != null) Text("${img.width}×${img.height} · ${"%.1f".format(img.size / 1024f)} KB · JPG", fontSize = 11.sp, color = cs.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                JvOutlinedButton(onClick = onPick) { Text(if (img == null) "Choose image" else "Replace") }
                if (img != null) TextButton(onClick = onRemove) { Text("Remove") }
            }
        }
    }
}
