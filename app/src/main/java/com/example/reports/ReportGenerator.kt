package com.example.reports

import android.content.Context
import android.content.Intent
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.FileProvider
import com.example.data.local.AttendanceEntity
import com.example.data.local.AttendanceStatus
import com.example.data.local.LeaveEntity
import com.example.data.local.LeaveStatus
import com.example.data.local.StaffEntity
import com.example.security.SecurityUtils
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class SalaryRow(
    val empId: String,
    val name: String,
    val department: String,
    val shiftType: String = "DAY",
    val presentDays: Int,
    val lateDays: Int,
    val halfDays: Int,
    val leaveDays: Int,
    val absentDays: Int,
    val payableDays: Double,
    val dailyRate: Double,
    val estimatedSalary: Double,
    val overtimeMinutes: Int = 0,
    val overtimeHours: Double = 0.0,
    val overtimePay: Double = 0.0,
    val totalPay: Double = estimatedSalary
)

object ShiftCalculator {
    fun parseMinutesOfDay(hhmm: String, defaultHour: Int = 9): Int {
        val parts = hhmm.trim().split(":")
        val h = (parts.getOrNull(0)?.toIntOrNull() ?: defaultHour).coerceIn(0, 23)
        val m = (parts.getOrNull(1)?.toIntOrNull() ?: 0).coerceIn(0, 59)
        return (h * 60) + m
    }

    fun isNightShift(shiftStart: String, shiftEnd: String, shiftType: String = ""): Boolean {
        if (shiftType.equals("NIGHT", ignoreCase = true)) return true
        val startMins = parseMinutesOfDay(shiftStart, 9)
        val endMins = parseMinutesOfDay(shiftEnd, 18)
        return endMins <= startMins
    }

    fun computeShiftDurationMinutes(shiftStart: String, shiftEnd: String): Int {
        val startMins = parseMinutesOfDay(shiftStart, 9)
        val endMins = parseMinutesOfDay(shiftEnd, 18)
        return if (endMins > startMins) {
            endMins - startMins
        } else {
            (endMins + 24 * 60) - startMins
        }.coerceAtLeast(60)
    }

    /**
     * Computes how many minutes late a check-in is, handling Day shifts AND Night shifts
     * that cross midnight cleanly.
     */
    fun computeLateMinutes(
        checkInMinutesOfDay: Int,
        shiftStart: String,
        shiftEnd: String,
        graceMinutes: Int
    ): Int {
        val startMins = parseMinutesOfDay(shiftStart, 9)
        val endMins = parseMinutesOfDay(shiftEnd, 18)
        val adjustedCheckIn = if (endMins <= startMins && checkInMinutesOfDay < startMins - 360) {
            // Checked in after midnight during an overnight shift
            checkInMinutesOfDay + 24 * 60
        } else {
            checkInMinutesOfDay
        }
        val diff = adjustedCheckIn - startMins
        return if (diff > graceMinutes) diff else 0
    }

    fun computeEarlyExitMinutes(
        checkOutMinutesOfDay: Int,
        shiftStart: String,
        shiftEnd: String
    ): Int {
        val startMins = parseMinutesOfDay(shiftStart, 9)
        val endMins = parseMinutesOfDay(shiftEnd, 18)
        val targetEnd = if (endMins <= startMins) endMins + 24 * 60 else endMins
        val adjustedOut = if (endMins <= startMins && checkOutMinutesOfDay < startMins) {
            checkOutMinutesOfDay + 24 * 60
        } else {
            checkOutMinutesOfDay
        }
        return (targetEnd - adjustedOut).coerceAtLeast(0)
    }

    fun computeOvertimeMinutes(
        workedMinutes: Int,
        shiftDurationMinutes: Int,
        otGraceMinutes: Int = 15
    ): Int {
        val extra = workedMinutes - shiftDurationMinutes
        return if (extra > otGraceMinutes) extra else 0
    }
}

object ReportGenerator {

    fun todayString(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }

    fun currentMonthPrefix(): String {
        return SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
    }

    fun weekStartString(): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -6)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    fun currentTimeString(): String {
        return SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
    }

    fun expandDatesInMonth(
        startDate: String,
        endDate: String,
        monthPrefix: String
    ): List<String> {
        if (!isValidIsoDate(startDate) || !isValidIsoDate(endDate) || endDate < startDate) {
            return if (startDate.startsWith(monthPrefix)) listOf(startDate) else emptyList()
        }
        return expandDateRange(startDate, endDate).filter { it.startsWith(monthPrefix) }
    }

    fun expandDateRange(startDate: String, endDate: String, maxDays: Int = 31): List<String> {
        if (!isValidIsoDate(startDate) || !isValidIsoDate(endDate) || endDate < startDate) {
            return if (isValidIsoDate(startDate)) listOf(startDate) else emptyList()
        }
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            val start = fmt.parse(startDate) ?: return emptyList()
            val end = fmt.parse(endDate) ?: return emptyList()
            val cal = Calendar.getInstance().apply { time = start }
            val out = ArrayList<String>()
            var count = 0
            while (!cal.time.after(end) && count < maxDays) {
                out.add(fmt.format(cal.time))
                cal.add(Calendar.DAY_OF_YEAR, 1)
                count++
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun isValidIsoDate(date: String): Boolean {
        if (!Regex("""^\d{4}-\d{2}-\d{2}$""").matches(date.trim())) return false
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            fmt.parse(date.trim()) != null
        } catch (_: Exception) {
            false
        }
    }

    fun computeSalarySummary(
        staffList: List<StaffEntity>,
        attendanceList: List<AttendanceEntity>,
        leavesList: List<LeaveEntity>,
        monthPrefix: String
    ): List<SalaryRow> {
        val monthAttendance = attendanceList.filter { it.date.startsWith(monthPrefix) }
        val approvedLeaves = leavesList.filter { it.status == LeaveStatus.APPROVED }

        return staffList.filter { it.isActive }.map { staff ->
            val records = monthAttendance.filter { it.empId == staff.empId }
            val present = records.count { it.status == AttendanceStatus.PRESENT }
            val late = records.count { it.status == AttendanceStatus.LATE }
            val half = records.count { it.status == AttendanceStatus.HALF_DAY }
            val absent = records.count { it.status == AttendanceStatus.ABSENT }

            val workedOrAbsentDates = records
                .filter { it.status != AttendanceStatus.ON_LEAVE }
                .map { it.date }
                .toSet()
            val onLeaveAttDates = records
                .filter { it.status == AttendanceStatus.ON_LEAVE }
                .map { it.date }
                .toSet()

            val staffApprovedLeaves = approvedLeaves.filter { it.empId == staff.empId }
            val paidLeaveDates = HashSet<String>()
            val unpaidLeaveDates = HashSet<String>()
            staffApprovedLeaves.forEach { lv ->
                val dates = expandDatesInMonth(lv.startDate, lv.endDate, monthPrefix)
                if (lv.leaveType.equals("UNPAID", ignoreCase = true)) {
                    unpaidLeaveDates.addAll(dates)
                } else {
                    paidLeaveDates.addAll(dates)
                }
            }

            val allLeaveDates = (onLeaveAttDates + paidLeaveDates + unpaidLeaveDates) - workedOrAbsentDates
            val payableLeaveDates = (onLeaveAttDates + paidLeaveDates) - unpaidLeaveDates - workedOrAbsentDates
            val leaveDays = allLeaveDates.size

            val payableDays = present + late + (half * 0.5) + payableLeaveDates.size
            val effectiveDailyRate = if (staff.dailyWage > 0.0) {
                staff.dailyWage
            } else {
                staff.monthlySalary / 30.0
            }
            val estimatedPay = payableDays * effectiveDailyRate
            val totalOtMins = records.sumOf { it.overtimeMinutes.coerceAtLeast(0) }
            val otHours = totalOtMins / 60.0
            val effectiveOtRate = if (staff.otHourlyRate > 0.0) staff.otHourlyRate else (effectiveDailyRate / 8.0)
            val otPay = otHours * effectiveOtRate
            val totalPay = estimatedPay + otPay

            SalaryRow(
                empId = staff.empId,
                name = staff.name,
                department = staff.department,
                shiftType = staff.shiftType,
                presentDays = present,
                lateDays = late,
                halfDays = half,
                leaveDays = leaveDays,
                absentDays = absent,
                payableDays = payableDays,
                dailyRate = effectiveDailyRate,
                estimatedSalary = estimatedPay,
                overtimeMinutes = totalOtMins,
                overtimeHours = otHours,
                overtimePay = otPay,
                totalPay = totalPay
            )
        }
    }

    fun exportCsvAndShare(
        context: Context,
        title: String,
        attendanceList: List<AttendanceEntity>,
        salaryRows: List<SalaryRow>
    ) {
        val sb = StringBuilder()
        // UTF-8 BOM so Microsoft Excel opens Hindi & Rupee symbols cleanly
        sb.append('\uFEFF')
        sb.appendLine("SK Namkeen - $title")
        sb.appendLine("Date,Employee ID,Staff Name,Shift,Status,Check In,Check Out,Worked Mins,OT Mins,Late Mins,GPS Verified,Face Verified,Sync Status")
        attendanceList.forEach { r ->
            sb.appendLine(
                listOf(
                    csvCell(r.date),
                    csvCell(r.empId),
                    csvCell(r.staffName),
                    csvCell(r.shiftType),
                    csvCell(r.status),
                    csvCell(r.checkInTime),
                    csvCell(r.checkOutTime),
                    r.workedMinutes.toString(),
                    r.overtimeMinutes.toString(),
                    r.lateMinutes.toString(),
                    r.gpsVerified.toString(),
                    r.faceVerified.toString(),
                    csvCell(r.syncStatus)
                ).joinToString(",")
            )
        }
        if (salaryRows.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("Salary Summary")
            sb.appendLine("Employee ID,Staff Name,Department,Shift,Present,Late,Half Day,Leave,Absent,Payable Days,Daily Rate,Base Salary,OT Hours,OT Pay,Total Pay")
            salaryRows.forEach { s ->
                sb.appendLine(
                    listOf(
                        csvCell(s.empId),
                        csvCell(s.name),
                        csvCell(s.department),
                        csvCell(s.shiftType),
                        s.presentDays.toString(),
                        s.lateDays.toString(),
                        s.halfDays.toString(),
                        s.leaveDays.toString(),
                        s.absentDays.toString(),
                        String.format(Locale.US, "%.1f", s.payableDays),
                        String.format(Locale.US, "%.2f", s.dailyRate),
                        String.format(Locale.US, "%.2f", s.estimatedSalary),
                        String.format(Locale.US, "%.1f", s.overtimeHours),
                        String.format(Locale.US, "%.2f", s.overtimePay),
                        String.format(Locale.US, "%.2f", s.totalPay)
                    ).joinToString(",")
                )
            }
        }

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val fileName = "SK_Namkeen_Report_${todayString()}.csv"
        val csvFile = File(exportDir, fileName)
        csvFile.writeText(sb.toString(), Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(
            context,
            "com.aistudio.sknamkeen.attndz.fileprovider",
            csvFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_SUBJECT, "SK Namkeen Attendance Report (${todayString()})")
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Export CSV Report"))
    }

    fun printAttendanceReport(
        context: Context,
        title: String,
        attendanceList: List<AttendanceEntity>,
        salaryRows: List<SalaryRow>
    ) {
        val html = buildString {
            append(
                """
                <!DOCTYPE html>
                <html>
                <head>
                <meta charset="utf-8"/>
                <style>
                body { font-family: sans-serif; color: #222; padding: 20px; }
                h1 { color: #C85A00; margin-bottom: 4px; }
                p.sub { color: #555; margin-top: 0; font-size: 13px; }
                table { width: 100%; border-collapse: collapse; margin-top: 16px; font-size: 12px; }
                th, td { border: 1px solid #DDD; padding: 6px 8px; text-align: left; }
                th { background-color: #FFF3E6; color: #3B2314; }
                .badge-P { color: #15803D; font-weight: bold; }
                .badge-L { color: #D97706; font-weight: bold; }
                .badge-A { color: #B91C1C; font-weight: bold; }
                </style>
                </head>
                <body>
                <h1>SK Namkeen — ${escapeHtml(title)}</h1>
                <p class="sub">Generated on ${todayString()} ${currentTimeString()}</p>
                <table>
                <tr><th>Date</th><th>ID</th><th>Name</th><th>Shift</th><th>Status</th><th>In</th><th>Out</th><th>Mins</th><th>OT</th><th>GPS</th><th>Face</th></tr>
                """.trimIndent()
            )
            attendanceList.take(200).forEach { r ->
                val cls = when (r.status) {
                    AttendanceStatus.PRESENT -> "badge-P"
                    AttendanceStatus.LATE -> "badge-L"
                    AttendanceStatus.ABSENT -> "badge-A"
                    else -> ""
                }
                append("<tr>")
                append("<td>${escapeHtml(r.date)}</td>")
                append("<td>${escapeHtml(r.empId)}</td>")
                append("<td>${escapeHtml(r.staffName)}</td>")
                append("<td>${escapeHtml(r.shiftType)}</td>")
                append("<td class='$cls'>${escapeHtml(r.status)}</td>")
                append("<td>${escapeHtml(r.checkInTime.ifBlank { "-" })}</td>")
                append("<td>${escapeHtml(r.checkOutTime.ifBlank { "-" })}</td>")
                append("<td>${r.workedMinutes}</td>")
                append("<td>${r.overtimeMinutes}m</td>")
                append("<td>${if (r.gpsVerified) "Yes" else "No"}</td>")
                append("<td>${if (r.faceVerified) "Yes" else "No"}</td>")
                append("</tr>")
            }
            append("</table>")

            if (salaryRows.isNotEmpty()) {
                append("<h2>Salary Summary</h2><table>")
                append("<tr><th>ID</th><th>Name</th><th>Shift</th><th>Present</th><th>Late</th><th>Half</th><th>Leave</th><th>Payable</th><th>OT Hrs</th><th>OT Pay</th><th>Total Pay (₹)</th></tr>")
                salaryRows.forEach { s ->
                    append("<tr>")
                    append("<td>${escapeHtml(s.empId)}</td>")
                    append("<td>${escapeHtml(s.name)}</td>")
                    append("<td>${escapeHtml(s.shiftType)}</td>")
                    append("<td>${s.presentDays}</td>")
                    append("<td>${s.lateDays}</td>")
                    append("<td>${s.halfDays}</td>")
                    append("<td>${s.leaveDays}</td>")
                    append("<td>${String.format(Locale.US, "%.1f", s.payableDays)}</td>")
                    append("<td>${String.format(Locale.US, "%.1f", s.overtimeHours)}</td>")
                    append("<td>₹${String.format(Locale.US, "%.0f", s.overtimePay)}</td>")
                    append("<td>₹${String.format(Locale.US, "%.0f", s.totalPay)}</td>")
                    append("</tr>")
                }
                append("</table>")
            }
            append("</body></html>")
        }

        val webView = WebView(context).apply {
            settings.javaScriptEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true
            override fun onPageFinished(view: WebView, url: String) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
                val adapter = view.createPrintDocumentAdapter("SK_Namkeen_Report_${todayString()}")
                printManager.print(
                    "SK_Namkeen_Attendance_Report",
                    adapter,
                    PrintAttributes.Builder().build()
                )
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/HTML", "UTF-8", null)
    }

    private fun csvCell(raw: String): String {
        val safe = SecurityUtils.sanitizeSpreadsheetCell(raw).replace("\"", "\"\"")
        return "\"$safe\""
    }

    private fun escapeHtml(raw: String): String {
        return raw
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }
}
