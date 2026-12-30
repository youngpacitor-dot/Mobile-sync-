package com.mobilesync.app.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

class ContactLookup(private val context: Context) {

    fun hasContactsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Resolves a phone number to the device's saved contact display name.
     * Always returns the original phone number verbatim if permission is missing
     * or no contact matches — never invents names.
     */
    fun resolveNameOrNumber(phoneNumber: String): String {
        val original = phoneNumber.trim()
        if (original.isEmpty() || !hasContactsPermission()) return original

        return runCatching {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(original)
            )
            val projection = arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME)
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(ContactsContract.PhoneLookup.DISPLAY_NAME)
                    val displayName = if (idx >= 0) cursor.getString(idx)?.trim() else null
                    if (!displayName.isNullOrEmpty()) {
                        return@runCatching displayName
                    }
                }
                original
            } ?: original
        }.getOrDefault(original)
    }
}
