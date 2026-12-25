package com.jobtracker.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun InfoRow(index: Int, label: String, value: String) {
    GBox(index, Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(label, fontSize = 12.sp, color = tileSub)
            Text(value, fontSize = 16.sp, color = tileText, fontWeight = FontWeight.Medium)
        }
    }
}

/** Read-only view of a saved job. The pencil icon opens the editable form. */
@Composable
fun JobPreview(job: Job, onBack: () -> Unit, onEdit: () -> Unit, onOpenInBrowser: () -> Unit = {}) {
    var showPass by remember { mutableStateOf(false) }
    val days = Alerts.daysLeft(job)
    var n = 0

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onEdit) {
                Icon(PhIcons.Pencil, contentDescription = "Edit", tint = MaterialTheme.colorScheme.primary)
            }
        }

        InfoRow(n++, "Job Title", job.title)
        if (job.url.isNotBlank()) {
            GBox(n++, Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Apply Link", fontSize = 12.sp, color = tileSub)
                        Text(job.url, fontSize = 14.sp, color = tileText, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(8.dp))
                    Jv3DButton(onClick = onOpenInBrowser) { Text("Open in Browser") }
                }
            }
        }
        if (job.position.isNotBlank()) InfoRow(n++, "Position", job.position)
        if (job.payGrade.isNotBlank()) InfoRow(n++, "Pay Grade", job.payGrade)
        if (job.vacancy.isNotBlank()) InfoRow(n++, "Total Vacancy", job.vacancy)
        if (job.appDate.isNotBlank()) InfoRow(n++, "Application Date", Alerts.fmtDate(job.appDate))
        if (job.deadline.isNotBlank()) {
            val left = when {
                days == null -> ""
                days < 0 -> "  •  expired"
                days == 0L -> "  •  due today"
                days == 1L -> "  •  1 day left"
                else -> "  •  $days days left"
            }
            InfoRow(
                n++, "Deadline",
                "${Alerts.fmtDate(job.deadline)}, ${Alerts.fmtTime(job.deadlineTime)}$left"
            )
        }
        if (job.alertDate.isNotBlank()) {
            InfoRow(n++, "Early Alert ⏰", "${Alerts.fmtDate(job.alertDate)}, ${Alerts.fmtTime(job.alertTime)}")
        }
        if (job.fee.isNotBlank()) InfoRow(n++, "Job Application Fee", "$CURRENCY ${job.fee}")

        if (job.examStatus == "not_appeared") InfoRow(n++, "Exam", "Not Appeared")
        if (job.examStatus == "appeared") {
            val parts = listOfNotNull(
                job.examTotal.takeIf { it.isNotBlank() }?.let { "Total: $it" },
                job.examRight.takeIf { it.isNotBlank() }?.let { "Right: $it" },
                job.examWrong.takeIf { it.isNotBlank() }?.let { "Wrong: $it" },
                job.examObtained.takeIf { it.isNotBlank() }?.let { "Obtained: $it" }
            )
            val res = when (job.examResult) { "pass" -> "Pass"; "fail" -> "Fail"; else -> "" }
            InfoRow(n++, "Exam – Appeared", (listOf(parts.joinToString("  •  ")).filter { it.isNotBlank() } + listOf(res).filter { it.isNotBlank() }).joinToString("\n").ifBlank { "Appeared" })
            if (job.examResult == "pass" && job.examDate.isNotBlank()) InfoRow(n++, "Written Exam Date", Alerts.fmtDate(job.examDate))
        }

        if (job.username.isNotBlank()) InfoRow(n++, "User Name", job.username)
        if (job.password.isNotEmpty()) {
            GBox(n++, Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Password", fontSize = 12.sp, color = tileSub)
                        Text(
                            if (showPass) job.password else "••••••••",
                            fontSize = 16.sp, color = tileText, fontWeight = FontWeight.Medium
                        )
                    }
                    TextButton(onClick = { showPass = !showPass }) { Text(if (showPass) "Hide" else "Show") }
                }
            }
        }

        if (job.admitFile.isNotEmpty()) {
            AttachRow(index = n++, label = "Admit Card (PDF)", uploadText = "", name = job.admitName, file = job.admitFile, readOnly = true)
        }
        if (job.applicantFile.isNotEmpty()) {
            AttachRow(index = n++, label = "Applicant's Copy (PDF)", uploadText = "", name = job.applicantName, file = job.applicantFile, readOnly = true)
        }
        if (job.circularFile.isNotEmpty()) {
            AttachRow(index = n++, label = "Job Circular (PDF)", uploadText = "", name = job.circularName, file = job.circularFile, readOnly = true)
        }
        if (job.receiptFile.isNotEmpty()) {
            AttachRow(index = n++, label = "Payment Receipt (JPG / PNG)", uploadText = "", name = job.receiptName, file = job.receiptFile, readOnly = true)
        }
        Spacer(Modifier.height(8.dp))
    }
}
