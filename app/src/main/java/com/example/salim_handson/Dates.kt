package com.example.salim_handson

import android.content.Context
import android.text.format.DateUtils
import com.google.firebase.firestore.DocumentSnapshot

fun Context.timeAgo(document: DocumentSnapshot): CharSequence {
    val time = document.getTimestamp("timestamp", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        ?.toDate()?.time
    val now = System.currentTimeMillis()
    return when {
        time == null -> ""
        now - time < DateUtils.MINUTE_IN_MILLIS -> getString(R.string.just_now)
        else -> DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS)
    }
}

fun Context.dateLine(document: DocumentSnapshot): CharSequence {
    val time = timeAgo(document)
    return if (document.contains("edited_at")) getString(R.string.edited_label, time) else time
}
