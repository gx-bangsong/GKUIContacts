package com.android.contacts.list;

import android.content.Context;
import android.database.Cursor;
import android.provider.ContactsContract.CommonDataKinds.Organization;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.ContactsContract.Data;
import android.text.TextUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the second line of a contact row: "company · title · phone". Results are cached for a
 * short time so scrolling does not query the provider again. Main thread only.
 */
public final class ContactRowDetails {
    private static final long TTL_MS = 10000L;
    private static final int MAX_ENTRIES = 500;
    private static final String SEPARATOR = " \u00B7 ";

    private static final Map<Long, Entry> CACHE = new HashMap<>();

    private static final class Entry {
        final String text;
        final long time;

        Entry(final String text, final long time) {
            this.text = text;
            this.time = time;
        }
    }

    private ContactRowDetails() {}

    public static String lookup(final Context context, final long contactId) {
        final long now = System.currentTimeMillis();
        final Entry cached = CACHE.get(contactId);
        if (cached != null && now - cached.time < TTL_MS) {
            return cached.text;
        }
        final String text = query(context, contactId);
        if (CACHE.size() >= MAX_ENTRIES) {
            CACHE.clear();
        }
        CACHE.put(contactId, new Entry(text, now));
        return text;
    }

    private static String query(final Context context, final long contactId) {
        String company = null;
        String title = null;
        String phone = null;
        String primaryPhone = null;
        try (Cursor cursor = context.getContentResolver().query(Data.CONTENT_URI,
                new String[] {Data.MIMETYPE, Data.DATA1, Data.DATA4, Data.IS_PRIMARY},
                Data.CONTACT_ID + "=?", new String[] {String.valueOf(contactId)}, null)) {
            if (cursor == null) {
                return null;
            }
            while (cursor.moveToNext()) {
                final String mimeType = cursor.getString(0);
                final String data1 = cursor.getString(1);
                final String data4 = cursor.getString(2);
                final boolean isPrimary = cursor.getInt(3) != 0;
                if (Organization.CONTENT_ITEM_TYPE.equals(mimeType)) {
                    if (company == null && !TextUtils.isEmpty(data1)) {
                        company = data1;
                    }
                    if (title == null && !TextUtils.isEmpty(data4)) {
                        title = data4;
                    }
                } else if (Phone.CONTENT_ITEM_TYPE.equals(mimeType) && !TextUtils.isEmpty(data1)) {
                    if (phone == null) {
                        phone = data1;
                    }
                    if (isPrimary && primaryPhone == null) {
                        primaryPhone = data1;
                    }
                }
            }
        } catch (final RuntimeException exception) {
            return null;
        }
        if (primaryPhone != null) {
            phone = primaryPhone;
        }
        final List<String> parts = new ArrayList<>();
        if (company != null) {
            parts.add(company);
        }
        if (title != null) {
            parts.add(title);
        }
        if (phone != null) {
            parts.add(phone);
        }
        return parts.isEmpty() ? null : TextUtils.join(SEPARATOR, parts);
    }
}