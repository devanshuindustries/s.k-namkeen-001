# SK Namkeen — Google Sheets Setup, Deployment & Usage Guide

## 1. Google Sheets & Apps Script Setup
1. Open Google Sheets and create a new spreadsheet named **SK Namkeen Attendance DB**.
2. Click **Extensions -> Apps Script**.
3. Copy the full contents of `docs/google-apps-script/Code.gs` (or tap **View Google Apps Script (Code.gs)** inside the app's Owner Settings) and paste it into `Code.gs`.
4. Go to **Project Settings -> Script Properties -> Add script property**:
   - Property: `API_TOKEN`
   - Value: Choose a strong secret token (e.g., `SKN-9842-PROD-TOKEN`).
5. Click **Deploy -> New deployment -> Web app**:
   - **Execute as**: `Me`
   - **Who has access**: `Anyone`
   - Click **Deploy** and authorize permissions.
6. Copy the generated `https://script.google.com/macros/s/.../exec` URL.

## 2. First-Time App Configuration (Owner)
1. Open **SK Namkeen** on Android -> **Owner / Admin** tab.
2. Create your 4–6 digit **Owner Security PIN** (stored as salted SHA-256 hash; 3 failed attempts lock login for 60s, 5 failed attempts lock for 5m).
3. Go to **Settings**:
   - Paste your **Apps Script Web App URL** and **Secret API Token** -> tap **Save**.
   - Under **Workplace GPS Geofence**, stand at your SK Namkeen factory/unit and tap **Set Current Location**, set radius (default `150 m`), set Shift Start/End & Late Grace minutes, and tap **Save**.
4. Go to **Staff** -> tap **+** to add employees (ID, Name, Department, Daily Wage, Shift, and capture their Face Photo via Camera or Photo Picker).

## 3. Staff Daily Attendance Flow
1. Staff opens the **Staff Login** tab and enters their **Employee ID** and **Full Name**.
2. Taps **Check In** (or **Check Out**):
   - App checks if the staff's face is registered (blocks if not registered).
   - Verifies live **GPS location** against the workplace geofence.
   - Captures a front-camera selfie and verifies it on-device against the registered face signature.
   - Saves locally in Room immediately and syncs automatically to Google Sheets every **30 seconds** (or immediately on reconnect if offline).

## 4. Reports, Salary & Migration
- **Reports** tab provides Daily, Weekly, Monthly, Employee-wise, and Salary Summary views.
- Export to Excel-compatible **CSV** (with formula-injection protection) or **Print Report** directly.
- Use **Export Local Backup** / **Restore Backup** in Settings to migrate local data safely across devices without losing records.
