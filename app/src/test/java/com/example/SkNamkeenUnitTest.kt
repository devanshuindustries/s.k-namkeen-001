package com.example

import com.example.data.local.AttendanceEntity
import com.example.data.local.AttendanceStatus
import com.example.data.local.LeaveEntity
import com.example.data.local.LeaveStatus
import com.example.data.local.StaffEntity
import com.example.reports.ReportGenerator
import com.example.reports.ShiftCalculator
import com.example.security.SecurityUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkNamkeenUnitTest {

    @Test
    fun pinHashingAndVerificationWorks() {
        val salt = "staticTestSalt123"
        val hash = SecurityUtils.hashPin("4829", salt)
        assertTrue(hash.startsWith("v2$"))
        assertNotEquals("4829", hash)
        assertTrue(SecurityUtils.verifyPin("4829", salt, hash))
        assertFalse(SecurityUtils.verifyPin("0000", salt, hash))
        assertTrue(SecurityUtils.isValidPinFormat("4829"))
        assertFalse(SecurityUtils.isValidPinFormat("12"))
        assertFalse(SecurityUtils.isValidPinFormat("abcd"))
    }

    @Test
    fun staffPasswordHashingAndValidationWorks() {
        val salt = "staffSalt987"
        val hash = SecurityUtils.hashPassword("sk@2026", salt)
        assertTrue(hash.startsWith("v2$"))
        assertNotEquals("sk@2026", hash)
        assertTrue(SecurityUtils.verifyPassword("sk@2026", salt, hash))
        assertTrue(SecurityUtils.verifyPassword("  sk@2026 ", salt, hash))
        assertFalse(SecurityUtils.verifyPassword("wrongPass", salt, hash))
        assertTrue(SecurityUtils.isValidPassword("sk@2026"))
        assertFalse(SecurityUtils.isValidPassword("123"))
    }

    @Test
    fun urlAndHostValidationBlocksUnsafeTargets() {
        assertTrue(SecurityUtils.isValidUrl("https://script.google.com/macros/s/AKfycbx123/exec"))
        assertFalse(SecurityUtils.isValidUrl("http://script.google.com/macros/s/AKfycbx123/exec"))
        assertFalse(SecurityUtils.isValidUrl("https://localhost/steal"))
        assertFalse(SecurityUtils.isValidUrl("https://127.0.0.1/steal"))
        assertFalse(SecurityUtils.isValidUrl("https://192.168.1.10/api"))
        assertFalse(SecurityUtils.isValidUrl("https://169.254.169.254/latest/meta-data/"))
        assertFalse(SecurityUtils.isValidUrl("https://user:pass@script.google.com/exec"))
        assertFalse(SecurityUtils.isValidUrl("javascript:alert(1)"))
    }

    @Test
    fun companySheetsLinkRoundTripAndRejectionWork() {
        val url = "https://script.google.com/macros/s/AKfycbxTest123/exec"
        val token = "sk-secret-9988"
        val code = SecurityUtils.encodeCompanyConnectCode(url, token)
        val link = SecurityUtils.encodeCompanyDeepLink(url, token)

        val parsedFromCode = SecurityUtils.parseCompanyConnectInput(code)
        assertEquals(url, parsedFromCode?.url)
        assertEquals(token, parsedFromCode?.token)

        val whatsappMsg = "SK Namkeen Setup\nTap here: $link\nOr paste: $code"
        val parsedFromWhatsapp = SecurityUtils.parseCompanyConnectInput(whatsappMsg)
        assertEquals(url, parsedFromWhatsapp?.url)
        assertEquals(token, parsedFromWhatsapp?.token)

        val maliciousCode = SecurityUtils.encodeCompanyConnectCode("http://127.0.0.1/evil", "tok")
        assertNull(SecurityUtils.parseCompanyConnectInput(maliciousCode))
        assertNull(SecurityUtils.parseCompanyConnectInput("SKLINK:not_valid_base64!!!"))
        assertNull(SecurityUtils.parseCompanyConnectInput("random text without link"))
    }

    @Test
    fun inputAndFormulaSanitizationBlocksInjection() {
        val xss = SecurityUtils.sanitizeInput("<script>alert(1)</script>Ramesh")
        assertFalse(xss.contains("<"))
        assertFalse(xss.contains(">"))

        val formula = SecurityUtils.sanitizeSpreadsheetCell("=CMD|'/C calc'!A0")
        assertTrue(formula.startsWith("'="))
    }

    @Test
    fun dayAndNightShiftCalculationsHandleMidnightAndOvertime() {
        // Day shift 09:00 - 18:00 (540 mins)
        assertFalse(ShiftCalculator.isNightShift("09:00", "18:00", "DAY"))
        assertEquals(540, ShiftCalculator.computeShiftDurationMinutes("09:00", "18:00"))
        assertEquals(0, ShiftCalculator.computeLateMinutes(9 * 60 + 10, "09:00", "18:00", 15))
        assertEquals(25, ShiftCalculator.computeLateMinutes(9 * 60 + 25, "09:00", "18:00", 15))
        assertEquals(60, ShiftCalculator.computeEarlyExitMinutes(17 * 60, "09:00", "18:00"))

        // Night shift 21:00 - 06:00 (540 mins crossing midnight)
        assertTrue(ShiftCalculator.isNightShift("21:00", "06:00", "NIGHT"))
        assertTrue(ShiftCalculator.isNightShift("21:00", "06:00", "DAY"))
        assertEquals(540, ShiftCalculator.computeShiftDurationMinutes("21:00", "06:00"))
        assertEquals(0, ShiftCalculator.computeLateMinutes(20 * 60 + 55, "21:00", "06:00", 15))
        assertEquals(25, ShiftCalculator.computeLateMinutes(21 * 60 + 25, "21:00", "06:00", 15))
        assertEquals(190, ShiftCalculator.computeLateMinutes(0 * 60 + 10, "21:00", "06:00", 15))
        assertEquals(60, ShiftCalculator.computeEarlyExitMinutes(5 * 60, "21:00", "06:00"))
        assertEquals(0, ShiftCalculator.computeEarlyExitMinutes(6 * 60 + 15, "21:00", "06:00"))

        // Overtime with 15-min grace threshold
        assertEquals(0, ShiftCalculator.computeOvertimeMinutes(550, 540, otGraceMinutes = 15))
        assertEquals(120, ShiftCalculator.computeOvertimeMinutes(660, 540, otGraceMinutes = 15))
    }

    @Test
    fun dateRangeValidationAndExpansionWorks() {
        assertTrue(ReportGenerator.isValidIsoDate("2026-12-20"))
        assertFalse(ReportGenerator.isValidIsoDate("2026-02-30"))
        assertFalse(ReportGenerator.isValidIsoDate("20-12-2026"))

        val crossMonth = ReportGenerator.expandDatesInMonth("2026-12-30", "2027-01-02", "2026-12")
        assertEquals(listOf("2026-12-30", "2026-12-31"), crossMonth)

        val reversed = ReportGenerator.expandDateRange("2026-12-10", "2026-12-05")
        assertEquals(listOf("2026-12-10"), reversed)
    }

    @Test
    fun salarySummaryCalculatesMultiDayLeavesAndOvertimeAccurately() {
        val staff = listOf(
            StaffEntity(
                empId = "SK-101",
                name = "Suresh Kumar",
                department = "Frying",
                dailyWage = 800.0,
                shiftStart = "21:00",
                shiftEnd = "06:00",
                shiftType = "NIGHT",
                otHourlyRate = 120.0,
                isActive = true
            ),
            StaffEntity(
                empId = "SK-102",
                name = "Mahesh Patel",
                department = "Packing",
                dailyWage = 800.0,
                shiftStart = "09:00",
                shiftEnd = "18:00",
                shiftType = "DAY",
                otHourlyRate = 0.0, // Auto rate = 800 / 8 = ₹100/hr
                isActive = true
            )
        )
        val attendance = listOf(
            AttendanceEntity("SK-101_2026-12-01", "SK-101", "Suresh Kumar", "2026-12-01", status = AttendanceStatus.PRESENT, overtimeMinutes = 120, shiftType = "NIGHT"),
            AttendanceEntity("SK-101_2026-12-02", "SK-101", "Suresh Kumar", "2026-12-02", status = AttendanceStatus.LATE, isLate = true, overtimeMinutes = 60, shiftType = "NIGHT"),
            AttendanceEntity("SK-101_2026-12-03", "SK-101", "Suresh Kumar", "2026-12-03", status = AttendanceStatus.HALF_DAY, shiftType = "NIGHT"),
            AttendanceEntity("SK-101_2026-12-04", "SK-101", "Suresh Kumar", "2026-12-04", status = AttendanceStatus.ABSENT, shiftType = "NIGHT"),
            // Overlapping ON_LEAVE row for 2026-12-05 should NOT double count with LeaveEntity 2026-12-05..2026-12-06
            AttendanceEntity("SK-101_2026-12-05", "SK-101", "Suresh Kumar", "2026-12-05", status = AttendanceStatus.ON_LEAVE, shiftType = "NIGHT"),
            AttendanceEntity("SK-102_2026-12-01", "SK-102", "Mahesh Patel", "2026-12-01", status = AttendanceStatus.PRESENT, overtimeMinutes = 90, shiftType = "DAY")
        )
        val leaves = listOf(
            // 2-day PAID leave (12-05, 12-06)
            LeaveEntity("LV-1", "SK-101", "Suresh Kumar", "2026-12-05", "2026-12-06", leaveType = "PAID", status = LeaveStatus.APPROVED),
            // 2-day UNPAID leave (12-07, 12-08)
            LeaveEntity("LV-2", "SK-101", "Suresh Kumar", "2026-12-07", "2026-12-08", leaveType = "UNPAID", status = LeaveStatus.APPROVED)
        )

        val rows = ReportGenerator.computeSalarySummary(staff, attendance, leaves, "2026-12")
        assertEquals(2, rows.size)

        val nightRow = rows.first { it.empId == "SK-101" }
        assertEquals("NIGHT", nightRow.shiftType)
        assertEquals(1, nightRow.presentDays)
        assertEquals(1, nightRow.lateDays)
        assertEquals(1, nightRow.halfDays)
        assertEquals(4, nightRow.leaveDays) // 2 paid + 2 unpaid
        // 1 present + 1 late + 0.5 half + 2 paid leave = 4.5 payable days -> ₹3600
        assertEquals(4.5, nightRow.payableDays, 0.01)
        assertEquals(3600.0, nightRow.estimatedSalary, 0.01)
        // 180m = 3.0 OT hours @ ₹120/hr = ₹360
        assertEquals(180, nightRow.overtimeMinutes)
        assertEquals(3.0, nightRow.overtimeHours, 0.01)
        assertEquals(360.0, nightRow.overtimePay, 0.01)
        assertEquals(3960.0, nightRow.totalPay, 0.01)

        val dayRow = rows.first { it.empId == "SK-102" }
        assertEquals("DAY", dayRow.shiftType)
        assertEquals(800.0, dayRow.estimatedSalary, 0.01)
        // 90m = 1.5 OT hours @ auto rate ₹100/hr = ₹150
        assertEquals(1.5, dayRow.overtimeHours, 0.01)
        assertEquals(150.0, dayRow.overtimePay, 0.01)
        assertEquals(950.0, dayRow.totalPay, 0.01)
    }
}
