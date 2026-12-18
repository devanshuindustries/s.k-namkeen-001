/**
 * SK Namkeen — Google Apps Script Backend (Code.gs)
 *
 * Setup:
 * 1. Create a Google Sheet with any name (e.g., "SK Namkeen Attendance DB").
 * 2. Open Extensions -> Apps Script, replace Code.gs with this file.
 * 3. Go to Project Settings -> Script Properties -> Add property:
 *      API_TOKEN = <your-strong-secret-token>
 * 4. Click Deploy -> New deployment -> Web app:
 *      Execute as: Me
 *      Who has access: Anyone
 * 5. Copy the Web App URL and paste it + API_TOKEN inside the SK Namkeen Android App -> Settings.
 */

var SHEET_HEADERS = {
  Staff: [
    "empId", "name", "phone", "department", "designation",
    "dailyWage", "monthlySalary", "shiftStart", "shiftEnd",
    "faceRegistered", "isActive", "updatedAt"
  ],
  Attendance: [
    "attendanceId", "empId", "staffName", "date", "checkInTime", "checkOutTime",
    "checkInEpoch", "checkOutEpoch", "status", "isLate", "lateMinutes",
    "isEarlyExit", "earlyExitMinutes", "workedMinutes", "gpsVerified",
    "checkInLat", "checkInLng", "checkInDistanceMeters",
    "checkOutLat", "checkOutLng", "checkOutDistanceMeters",
    "faceVerified", "notes", "updatedAt"
  ],
  Leaves: [
    "leaveId", "empId", "staffName", "startDate", "endDate",
    "leaveType", "reason", "status", "approvedBy", "createdAt", "updatedAt"
  ],
  Audit: [
    "auditId", "timestamp", "actorRole", "actorId", "actorName",
    "action", "targetId", "details"
  ],
  Settings: [
    "workplaceName", "workplaceLat", "workplaceLng", "geofenceRadiusMeters",
    "shiftStartTime", "shiftEndTime", "lateGraceMinutes", "halfDayMinutes",
    "requireGpsVerification", "requireFaceVerification", "updatedAt"
  ]
};

function doPost(e) {
  var lock = LockService.getScriptLock();
  lock.waitLock(15000);
  try {
    var raw = (e && e.postData && e.postData.contents) ? e.postData.contents : "{}";
    var payload = JSON.parse(raw);

    var expectedToken = PropertiesService.getScriptProperties().getProperty("API_TOKEN");
    if (!expectedToken || !payload.token || payload.token !== expectedToken) {
      return jsonOut({ ok: false, error: "Unauthorized: Invalid API token" });
    }

    var ss = SpreadsheetApp.getActiveSpreadsheet();
    ensureAllSheets(ss);

    if (payload.action === "push") {
      upsertByKey(ss.getSheetByName("Staff"), SHEET_HEADERS.Staff, payload.staff || [], "empId");
      upsertByKey(ss.getSheetByName("Attendance"), SHEET_HEADERS.Attendance, payload.attendance || [], "attendanceId");
      upsertByKey(ss.getSheetByName("Leaves"), SHEET_HEADERS.Leaves, payload.leaves || [], "leaveId");
      appendUniqueAudit(ss.getSheetByName("Audit"), SHEET_HEADERS.Audit, payload.audit || []);
      if (payload.settings) {
        saveSettingsRow(ss.getSheetByName("Settings"), SHEET_HEADERS.Settings, payload.settings);
      }
      return jsonOut({
        ok: true,
        message: "Synced to Google Sheets",
        serverTime: Date.now()
      });
    }

    if (payload.action === "pull") {
      return jsonOut({
        ok: true,
        message: "Pulled from Google Sheets",
        staff: readRowsAsObjects(ss.getSheetByName("Staff"), SHEET_HEADERS.Staff),
        attendance: readRowsAsObjects(ss.getSheetByName("Attendance"), SHEET_HEADERS.Attendance),
        leaves: readRowsAsObjects(ss.getSheetByName("Leaves"), SHEET_HEADERS.Leaves),
        audit: readRowsAsObjects(ss.getSheetByName("Audit"), SHEET_HEADERS.Audit).slice(-150),
        settings: readSettingsRow(ss.getSheetByName("Settings"), SHEET_HEADERS.Settings),
        serverTime: Date.now()
      });
    }

    return jsonOut({ ok: false, error: "Unknown action: " + payload.action });
  } catch (err) {
    return jsonOut({ ok: false, error: String(err) });
  } finally {
    lock.releaseLock();
  }
}

function doGet() {
  return jsonOut({ ok: true, message: "SK Namkeen Attendance Backend Active", serverTime: Date.now() });
}

function ensureAllSheets(ss) {
  Object.keys(SHEET_HEADERS).forEach(function (name) {
    var sheet = ss.getSheetByName(name);
    if (!sheet) {
      sheet = ss.insertSheet(name);
    }
    var headers = SHEET_HEADERS[name];
    if (sheet.getLastRow() === 0) {
      sheet.getRange(1, 1, 1, headers.length).setValues([headers]).setFontWeight("bold");
      sheet.setFrozenRows(1);
    }
  });
}

function sanitizeCell(val) {
  if (val === null || val === undefined) return "";
  if (typeof val === "string") {
    var trimmed = val.replace(/[<>]/g, "");
    if (/^[=+\-@\t\r]/.test(trimmed)) return "'" + trimmed;
    return trimmed;
  }
  return val;
}

function upsertByKey(sheet, headers, items, keyField) {
  if (!items || items.length === 0) return;
  var data = sheet.getDataRange().getValues();
  var keyIndex = headers.indexOf(keyField);
  var updatedAtIndex = headers.indexOf("updatedAt");
  var rowMap = {};

  for (var r = 1; r < data.length; r++) {
    var existingKey = String(data[r][keyIndex] || "");
    if (existingKey) rowMap[existingKey] = r + 1; // 1-based sheet row
  }

  var toAppend = [];
  items.forEach(function (item) {
    var keyVal = String(item[keyField] || "");
    if (!keyVal) return;
    var rowValues = headers.map(function (h) { return sanitizeCell(item[h]); });
    var existingRow = rowMap[keyVal];
    if (existingRow) {
      var existingUpdatedAt = Number(data[existingRow - 1][updatedAtIndex] || 0);
      var incomingUpdatedAt = Number(item.updatedAt || 0);
      if (incomingUpdatedAt >= existingUpdatedAt) {
        sheet.getRange(existingRow, 1, 1, headers.length).setValues([rowValues]);
      }
    } else {
      toAppend.push(rowValues);
    }
  });

  if (toAppend.length > 0) {
    sheet.getRange(sheet.getLastRow() + 1, 1, toAppend.length, headers.length).setValues(toAppend);
  }
}

function appendUniqueAudit(sheet, headers, items) {
  if (!items || items.length === 0) return;
  var data = sheet.getDataRange().getValues();
  var seen = {};
  for (var r = 1; r < data.length; r++) {
    seen[String(data[r][0])] = true;
  }
  var toAppend = [];
  items.forEach(function (item) {
    if (item.auditId && !seen[item.auditId]) {
      seen[item.auditId] = true;
      toAppend.push(headers.map(function (h) { return sanitizeCell(item[h]); }));
    }
  });
  if (toAppend.length > 0) {
    sheet.getRange(sheet.getLastRow() + 1, 1, toAppend.length, headers.length).setValues(toAppend);
  }
}

function saveSettingsRow(sheet, headers, settings) {
  var rowValues = headers.map(function (h) { return sanitizeCell(settings[h]); });
  sheet.getRange(2, 1, 1, headers.length).setValues([rowValues]);
}

function readRowsAsObjects(sheet, headers) {
  var lastRow = sheet.getLastRow();
  if (lastRow <= 1) return [];
  var values = sheet.getRange(2, 1, lastRow - 1, headers.length).getValues();
  return values.map(function (row) {
    var obj = {};
    headers.forEach(function (h, idx) { obj[h] = row[idx]; });
    return obj;
  });
}

function readSettingsRow(sheet, headers) {
  if (sheet.getLastRow() < 2) return null;
  var row = sheet.getRange(2, 1, 1, headers.length).getValues()[0];
  var obj = {};
  headers.forEach(function (h, idx) { obj[h] = row[idx]; });
  return obj;
}

function jsonOut(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
