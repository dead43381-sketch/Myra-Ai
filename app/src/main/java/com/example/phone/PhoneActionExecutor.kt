package com.example.phone

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.model.DeviceAppInfo
import com.example.model.DeviceCalendarEvent
import com.example.model.DeviceContact
import com.example.model.DeviceFileItem
import com.example.model.PhoneActionRequest
import com.example.model.PhoneActionResult
import com.example.model.PhoneActionType
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class PhoneActionExecutor(private val context: Context) {

    private val appContext = context.applicationContext

    fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            permission
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun readContacts(query: String = "", limit: Int = 20): List<DeviceContact> {
        if (!hasPermission(Manifest.permission.READ_CONTACTS)) return emptyList()
        val contacts = mutableListOf<DeviceContact>()
        val selection = if (query.isNotBlank()) {
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ? OR ${ContactsContract.CommonDataKinds.Phone.NUMBER} LIKE ?"
        } else null
        val selectionArgs = if (query.isNotBlank()) {
            arrayOf("%$query%", "%$query%")
        } else null

        try {
            appContext.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                selection,
                selectionArgs,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val seen = mutableSetOf<String>()
                while (cursor.moveToNext() && contacts.size < limit) {
                    val id = cursor.getString(0) ?: ""
                    val name = cursor.getString(1)?.trim() ?: continue
                    val number = cursor.getString(2)?.trim() ?: continue
                    val key = "$name|$number"
                    if (seen.add(key)) {
                        contacts.add(DeviceContact(id = id, name = name, phoneNumber = number))
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed reading contacts", e)
        }
        return contacts
    }

    fun readUpcomingCalendarEvents(limit: Int = 8): List<DeviceCalendarEvent> {
        if (!hasPermission(Manifest.permission.READ_CALENDAR)) return emptyList()
        val events = mutableListOf<DeviceCalendarEvent>()
        val now = System.currentTimeMillis()
        try {
            appContext.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                arrayOf(
                    CalendarContract.Events._ID,
                    CalendarContract.Events.TITLE,
                    CalendarContract.Events.DTSTART,
                    CalendarContract.Events.EVENT_LOCATION
                ),
                "${CalendarContract.Events.DTSTART} >= ? AND ${CalendarContract.Events.DELETED} = 0",
                arrayOf(now.toString()),
                "${CalendarContract.Events.DTSTART} ASC"
            )?.use { cursor ->
                while (cursor.moveToNext() && events.size < limit) {
                    val id = cursor.getLong(0)
                    val title = cursor.getString(1)?.takeIf { it.isNotBlank() } ?: "Untitled Event"
                    val start = cursor.getLong(2)
                    val location = cursor.getString(3) ?: ""
                    events.add(DeviceCalendarEvent(id, title, start, location))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed reading calendar", e)
        }
        return events
    }

    fun listLaunchableApps(): List<DeviceAppInfo> {
        return try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val pm = appContext.packageManager
            pm.queryIntentActivities(intent, 0)
                .mapNotNull { resolveInfo ->
                    val pkg = resolveInfo.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == appContext.packageName) return@mapNotNull null
                    val label = resolveInfo.loadLabel(pm)?.toString()?.trim() ?: pkg
                    DeviceAppInfo(label = label, packageName = pkg)
                }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase(Locale.getDefault()) }
        } catch (e: Exception) {
            Log.e(TAG, "Failed listing apps", e)
            emptyList()
        }
    }

    fun listSafFiles(treeUriString: String?, query: String = "", limit: Int = 30): List<DeviceFileItem> {
        if (treeUriString.isNullOrBlank()) return emptyList()
        val results = mutableListOf<DeviceFileItem>()
        try {
            val treeUri = Uri.parse(treeUriString)
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE
            )
            appContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext() && results.size < limit) {
                    val docId = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: "Unnamed"
                    val mime = cursor.getString(2) ?: "application/octet-stream"
                    val size = if (!cursor.isNull(3)) cursor.getLong(3) else 0L
                    if (query.isBlank() || name.contains(query, ignoreCase = true)) {
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        results.add(
                            DeviceFileItem(
                                name = name,
                                uriString = docUri.toString(),
                                mimeType = mime,
                                sizeBytes = size
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed listing SAF files", e)
        }
        return results
    }

    fun buildLiveDeviceContextSummary(safFolderUri: String?): String {
        val contactsCount = if (hasPermission(Manifest.permission.READ_CONTACTS)) {
            readContacts(limit = 5).joinToString(", ") { "${it.name} (${it.phoneNumber})" }
        } else {
            "Contacts permission not yet granted"
        }

        val calendarSummary = if (hasPermission(Manifest.permission.READ_CALENDAR)) {
            val upcoming = readUpcomingCalendarEvents(limit = 3)
            if (upcoming.isEmpty()) "No upcoming calendar events."
            else {
                val fmt = SimpleDateFormat("MMM d h:mm a", Locale.getDefault())
                upcoming.joinToString("; ") { "${it.title} at ${fmt.format(Date(it.startMillis))}" }
            }
        } else {
            "Calendar permission not yet granted"
        }

        val folderSummary = if (!safFolderUri.isNullOrBlank()) {
            val files = listSafFiles(safFolderUri, limit = 5)
            "Connected folder (${files.size} top items shown: ${files.joinToString(", ") { it.name }})"
        } else {
            "No folder connected yet"
        }

        return """
- Sample Contacts: $contactsCount
- Upcoming Calendar: $calendarSummary
- Files Folder: $folderSummary
- Installed Apps Count: ${listLaunchableApps().size}
        """.trimIndent()
    }

    fun executeAction(request: PhoneActionRequest, safFolderUri: String?): PhoneActionResult {
        if (request.type == PhoneActionType.NONE) {
            return PhoneActionResult(success = true, summary = "")
        }

        return when (request.type) {
            PhoneActionType.CALL_CONTACT -> callOrDialContact(request.target)
            PhoneActionType.SEARCH_CONTACTS -> {
                val matches = readContacts(request.target, limit = 5)
                if (!hasPermission(Manifest.permission.READ_CONTACTS)) {
                    PhoneActionResult(false, "Contacts permission needed to search contacts")
                } else if (matches.isEmpty()) {
                    PhoneActionResult(false, "No contact found matching '${request.target}'")
                } else {
                    val summary = matches.joinToString(", ") { "${it.name}: ${it.phoneNumber}" }
                    PhoneActionResult(true, "Found ${matches.size} contact(s)", summary)
                }
            }
            PhoneActionType.ADD_CONTACT -> openAddContact(request.title, request.target)
            PhoneActionType.WHATSAPP_MESSAGE -> openWhatsAppMessage(request.target, request.body)
            PhoneActionType.OPEN_INSTAGRAM -> openInstagram(request.target)
            PhoneActionType.OPEN_APP -> openInstalledApp(request.target)
            PhoneActionType.WEB_SEARCH -> openWebSearch(request.target)
            PhoneActionType.OPEN_MAPS -> openMaps(request.target)
            PhoneActionType.OPEN_YOUTUBE -> openYouTube(request.target)
            PhoneActionType.SEND_EMAIL -> openEmailCompose(request.target, request.title, request.body)
            PhoneActionType.READ_CALENDAR -> {
                val events = readUpcomingCalendarEvents(limit = 5)
                if (!hasPermission(Manifest.permission.READ_CALENDAR)) {
                    PhoneActionResult(false, "Calendar permission needed to read schedule")
                } else if (events.isEmpty()) {
                    PhoneActionResult(true, "Your calendar is clear for now")
                } else {
                    val fmt = SimpleDateFormat("EEE MMM d, h:mm a", Locale.getDefault())
                    val details = events.joinToString("\n") { "• ${it.title} (${fmt.format(Date(it.startMillis))})" }
                    PhoneActionResult(true, "Upcoming ${events.size} event(s)", details)
                }
            }
            PhoneActionType.CREATE_CALENDAR_EVENT -> createCalendarEvent(
                title = request.title.ifBlank { "Myra Reminder" },
                description = request.body,
                hint = request.dateTimeHint
            )
            PhoneActionType.OPEN_CAMERA -> openSystemCamera()
            PhoneActionType.TOGGLE_FLASHLIGHT -> toggleFlashlight(request.target)
            PhoneActionType.FIND_FILES -> {
                if (safFolderUri.isNullOrBlank()) {
                    PhoneActionResult(false, "Connect a folder in Phone Control tab to browse files")
                } else {
                    val files = listSafFiles(safFolderUri, request.target, limit = 8)
                    if (files.isEmpty()) {
                        PhoneActionResult(false, "No files found matching '${request.target}'")
                    } else {
                        openDocumentUri(files.first().uriString, files.first().mimeType)
                        PhoneActionResult(
                            true,
                            "Found ${files.size} file(s); opened ${files.first().name}",
                            files.joinToString(", ") { it.name }
                        )
                    }
                }
            }
            PhoneActionType.SET_ALARM -> setAlarm(request.title, request.dateTimeHint)
            PhoneActionType.NONE -> PhoneActionResult(true, "")
        }
    }

    private fun callOrDialContact(target: String): PhoneActionResult {
        val resolvedNumber = resolvePhoneNumber(target) ?: target.trim()
        if (resolvedNumber.isBlank()) {
            return PhoneActionResult(false, "Please specify a contact name or number to call")
        }
        val canCallDirectly = hasPermission(Manifest.permission.CALL_PHONE)
        val action = if (canCallDirectly) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:${Uri.encode(resolvedNumber)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafe(
            intent,
            if (canCallDirectly) "Calling $target" else "Opening dialer for $target"
        )
    }

    private fun openAddContact(name: String, phone: String): PhoneActionResult {
        val intent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
            type = ContactsContract.RawContacts.CONTENT_TYPE
            if (name.isNotBlank()) putExtra(ContactsContract.Intents.Insert.NAME, name)
            if (phone.isNotBlank()) putExtra(ContactsContract.Intents.Insert.PHONE, phone)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafe(intent, "Opened New Contact form for ${name.ifBlank { phone }}")
    }

    fun openWhatsAppMessage(target: String, message: String): PhoneActionResult {
        val number = resolvePhoneNumber(target)?.replace(Regex("[^+0-9]"), "")
        return if (!number.isNullOrBlank()) {
            val encodedMsg = URLEncoder.encode(message, "UTF-8")
            val uri = Uri.parse("https://wa.me/$number?text=$encodedMsg")
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            launchIntentSafe(intent, "Opening WhatsApp chat with $target")
        } else {
            val waIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                setPackage("com.whatsapp")
                putExtra(Intent.EXTRA_TEXT, message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val launched = launchIntentSafe(waIntent, "Opening WhatsApp to send message")
            if (launched.success) launched
            else openInstalledApp("WhatsApp")
        }
    }

    fun openInstagram(username: String = ""): PhoneActionResult {
        val clean = username.trim().removePrefix("@")
        if (clean.isNotBlank()) {
            val uri = Uri.parse("https://instagram.com/_u/$clean")
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage("com.instagram.android")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val direct = launchIntentSafe(intent, "Opening @$clean on Instagram")
            if (direct.success) return direct
        }
        val launchIntent = appContext.packageManager.getLaunchIntentForPackage("com.instagram.android")
        return if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            launchIntentSafe(launchIntent, "Opened Instagram")
        } else {
            openUrl("https://www.instagram.com/${clean}", "Opened Instagram in browser")
        }
    }

    fun openInstalledApp(appNameQuery: String): PhoneActionResult {
        val query = appNameQuery.trim()
        if (query.isBlank()) return PhoneActionResult(false, "No app name specified")
        val apps = listLaunchableApps()
        val match = apps.firstOrNull { it.label.equals(query, ignoreCase = true) }
            ?: apps.firstOrNull { it.label.contains(query, ignoreCase = true) }
            ?: apps.firstOrNull { it.packageName.contains(query, ignoreCase = true) }

        if (match != null) {
            val intent = appContext.packageManager.getLaunchIntentForPackage(match.packageName)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return launchIntentSafe(intent, "Opened ${match.label}")
            }
        }
        return PhoneActionResult(false, "Could not find installed app '$query'")
    }

    fun openWebSearch(query: String): PhoneActionResult {
        val encoded = URLEncoder.encode(query.ifBlank { "Google" }, "UTF-8")
        return openUrl("https://www.google.com/search?q=$encoded", "Searched Google for '$query'")
    }

    fun openMaps(destination: String): PhoneActionResult {
        val q = Uri.encode(destination.ifBlank { "nearby" })
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$q")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafe(intent, "Opened Maps for '$destination'")
    }

    fun openYouTube(query: String): PhoneActionResult {
        val q = URLEncoder.encode(query.ifBlank { "music" }, "UTF-8")
        return openUrl("https://www.youtube.com/results?search_query=$q", "Opened YouTube for '$query'")
    }

    private fun openEmailCompose(to: String, subject: String, body: String): PhoneActionResult {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:${Uri.encode(to)}")
            if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
            if (body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafe(intent, "Opened Email compose")
    }

    private fun createCalendarEvent(title: String, description: String, hint: String): PhoneActionResult {
        val startMillis = parseStartMillisHint(hint)
        val endMillis = startMillis + 60 * 60 * 1000L

        if (hasPermission(Manifest.permission.WRITE_CALENDAR)) {
            try {
                val calendarId = findPrimaryCalendarId()
                if (calendarId != null) {
                    val values = ContentValues().apply {
                        put(CalendarContract.Events.DTSTART, startMillis)
                        put(CalendarContract.Events.DTEND, endMillis)
                        put(CalendarContract.Events.TITLE, title)
                        put(CalendarContract.Events.DESCRIPTION, description)
                        put(CalendarContract.Events.CALENDAR_ID, calendarId)
                        put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                    }
                    val inserted = appContext.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
                    if (inserted != null) {
                        val fmt = SimpleDateFormat("EEE, MMM d 'at' h:mm a", Locale.getDefault())
                        return PhoneActionResult(true, "Added '$title' (${fmt.format(Date(startMillis))})")
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Direct calendar insert failed, falling back to intent", e)
            }
        }

        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.Events.DESCRIPTION, description)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafe(intent, "Opened Calendar to save '$title'")
    }

    private fun findPrimaryCalendarId(): Long? {
        appContext.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            arrayOf(CalendarContract.Calendars._ID),
            "${CalendarContract.Calendars.VISIBLE} = 1",
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getLong(0)
        }
        return null
    }

    private fun parseStartMillisHint(hint: String): Long {
        val cal = Calendar.getInstance()
        if (hint.contains("tomorrow", ignoreCase = true)) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        } else {
            cal.add(Calendar.HOUR_OF_DAY, 1)
        }
        val match = Regex("(\\d{1,2}):(\\d{2})").find(hint)
        if (match != null) {
            val h = match.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: cal.get(Calendar.HOUR_OF_DAY)
            val m = match.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
            cal.set(Calendar.HOUR_OF_DAY, h)
            cal.set(Calendar.MINUTE, m)
            cal.set(Calendar.SECOND, 0)
        }
        return cal.timeInMillis
    }

    fun openSystemCamera(): PhoneActionResult {
        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafe(intent, "Opened Camera")
    }

    fun toggleFlashlight(targetHint: String): PhoneActionResult {
        return try {
            val cameraManager = appContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return PhoneActionResult(false, "No camera flashlight found on device")

            val turnOn = !targetHint.equals("off", ignoreCase = true)
            cameraManager.setTorchMode(cameraId, turnOn)
            PhoneActionResult(true, if (turnOn) "Flashlight turned ON" else "Flashlight turned OFF")
        } catch (e: Exception) {
            Log.e(TAG, "Flashlight toggle failed", e)
            PhoneActionResult(false, "Flashlight unavailable on this device")
        }
    }

    fun openDocumentUri(uriString: String, mimeType: String): PhoneActionResult {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(uriString), mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafe(intent, "Opened file")
    }

    private fun setAlarm(label: String, timeHint: String): PhoneActionResult {
        val match = Regex("(\\d{1,2}):(\\d{2})").find(timeHint)
        val hour = match?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
        val minute = match?.groupValues?.get(2)?.toIntOrNull()?.coerceIn(0, 59) ?: 30
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Myra Wake-Up" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafe(intent, "Setting alarm for %02d:%02d".format(hour, minute))
    }

    private fun openUrl(url: String, successLabel: String): PhoneActionResult {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafe(intent, successLabel)
    }

    private fun resolvePhoneNumber(target: String): String? {
        val cleaned = target.trim()
        if (cleaned.isEmpty()) return null
        if (cleaned.count { it.isDigit() } >= 7) return cleaned
        val contacts = readContacts(cleaned, limit = 1)
        return contacts.firstOrNull()?.phoneNumber
    }

    private fun launchIntentSafe(intent: Intent, successMessage: String): PhoneActionResult {
        return try {
            appContext.startActivity(intent)
            PhoneActionResult(true, successMessage)
        } catch (e: Exception) {
            Log.e(TAG, "Failed launching intent: $successMessage", e)
            PhoneActionResult(false, "No app available for: $successMessage")
        }
    }

    private companion object {
        const val TAG = "PhoneActionExecutor"
    }
}
