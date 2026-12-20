package com.example.salim_handson

import android.graphics.Rect
import android.graphics.Typeface
import android.text.InputFilter
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.style.ClickableSpan
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.QuerySnapshot
import java.util.Locale

private val mentionPattern = Regex("(?<!\\S)@([A-Za-z0-9][A-Za-z0-9_.]*[A-Za-z0-9_])(?![\\p{L}\\p{N}_])")
private val typingPattern = Regex("(?<!\\S)@([A-Za-z0-9_.]{0,20})$")

private fun findMentions(text: CharSequence) =
    mentionPattern.findAll(text).filter { Usernames.isValid(it.groupValues[1].lowercase(Locale.ROOT)) }

fun DocumentSnapshot.mentions(): Map<String, String> =
    (get("mentions") as? Map<*, *>)?.entries
        ?.mapNotNull { (name, userId) -> if (name is String && userId is String) name to userId else null }
        ?.toMap()
        .orEmpty()

fun DocumentSnapshot.mentionedIds(): List<String> =
    (get("mentioned_ids") as? List<*>)?.filterIsInstance<String>().orEmpty()

class Mentions(private val input: EditText, private val list: LinearLayout) {
    private val conn = FirebaseFirestore.getInstance()
    private val known = mutableMapOf<String, String>()
    private var pending: Runnable? = null

    init {
        input.doAfterTextChanged {
            val typed = typed()
            if (typed == null) {
                hide()
                return@doAfterTextChanged
            }
            pending?.let { input.removeCallbacks(it) }
            pending = Runnable { search(typed) }.also { input.postDelayed(it, 250) }
        }
    }

    fun remember(username: String, userId: String) {
        known[username] = userId
    }

    fun resolve(content: String, stored: Map<String, String> = emptyMap(), onDone: (Map<String, String>) -> Unit) {
        val names = findMentions(content).map { it.groupValues[1] }.distinct().toList()

        fun found(name: String) = stored[name] ?: known[name.lowercase(Locale.ROOT)]

        fun finish() = onDone(names.mapNotNull { name -> found(name)?.let { name to it } }.toMap())

        val missing = names.filter { found(it) == null }.map { it.lowercase(Locale.ROOT) }.distinct()
        if (missing.isEmpty()) {
            finish()
            return
        }
        val lookups = missing.map { conn.collection("tbl_usernames").document(it).get() }
        Tasks.whenAllComplete(lookups).addOnCompleteListener {
            missing.zip(lookups).forEach { (name, lookup) ->
                if (lookup.isSuccessful) lookup.result.getString("user_id")?.let { known[name] = it }
            }
            finish()
        }
    }

    private fun typed(): String? {
        val cursor = input.selectionStart
        if (cursor <= 0 || cursor != input.selectionEnd) return null
        val match = typingPattern.find(input.text.substring(0, cursor)) ?: return null
        return match.groupValues[1].lowercase(Locale.ROOT)
    }

    private fun hide() {
        pending?.let { input.removeCallbacks(it) }
        pending = null
        list.removeAllViews()
        list.visibility = View.GONE
    }

    private fun search(typed: String) {
        conn.collection("tbl_users")
            .orderBy("username")
            .startAt(typed)
            .endAt(typed + "")
            .limit(5)
            .get()
            .addOnSuccessListener { if (typed() == typed) show(it) }
    }

    private fun show(found: QuerySnapshot) {
        list.removeAllViews()
        found.forEach { user ->
            val userId = user.getString("user_id").orEmpty()
            val username = user.getString("username").orEmpty()
            if (userId.isEmpty() || username.isEmpty() || userId == Session.CURRENT_USER_ID) return@forEach
            val name = user.getString("name")?.takeIf { it.isNotBlank() } ?: username
            val row = LayoutInflater.from(list.context).inflate(R.layout.item_mention, list, false)
            user.rememberPhoto()
            row.findViewById<TextView>(R.id.txtInitialsAJS).showAvatar(name, userId)
            row.findViewById<TextView>(R.id.txtUsernameAJS).text = name
            row.findViewById<TextView>(R.id.txtHandleAJS).text = list.context.getString(R.string.at_handle, username)
            row.setOnClickListener { pick(username, userId) }
            list.addView(row)
        }
        list.visibility = if (list.childCount == 0) View.GONE else View.VISIBLE
        if (list.childCount > 0) showCursor()
    }

    private fun showCursor() {
        input.post {
            val layout = input.layout ?: return@post
            val line = layout.getLineForOffset(input.selectionStart.coerceAtLeast(0))
            val top = input.totalPaddingTop + layout.getLineTop(line)
            val bottom = input.totalPaddingTop + layout.getLineBottom(line)
            input.requestRectangleOnScreen(Rect(0, top, input.width, bottom))
        }
    }

    private fun pick(username: String, userId: String) {
        val cursor = input.selectionStart
        val text = input.text
        val match = if (cursor > 0) typingPattern.find(text.substring(0, cursor)) else null
        if (match == null) {
            hide()
            return
        }
        var end = cursor
        while (end < text.length && (text[end].isLetterOrDigit() || text[end] == '_' || text[end] == '.')) end++
        val spaced = end < text.length && text[end] == ' '
        val insert = if (spaced) "@$username" else "@$username "
        val max = input.filters.filterIsInstance<InputFilter.LengthFilter>().firstOrNull()?.max
        if (max == null || text.length - (end - match.range.first) + insert.length <= max) {
            known[username] = userId
            text.replace(match.range.first, end, insert)
            input.setSelection((match.range.first + username.length + 2).coerceAtMost(input.length()))
        }
        hide()
    }
}

fun TextView.showMentions(document: DocumentSnapshot, skipId: String? = null) {
    val content = document.getString("content").orEmpty()
    val mentions = document.mentions()
    val styled = SpannableString(content)
    val color = ContextCompat.getColor(context, R.color.tt_lagoon)
    var linked = false
    findMentions(content).forEach { match ->
        val userId = mentions[match.groupValues[1]] ?: return@forEach
        val start = match.range.first
        val end = match.range.last + 1
        styled.setSpan(MentionSpan(userId, skipId, color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        styled.setSpan(StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        linked = true
    }
    text = styled
    setOnTouchListener(if (linked) mentionTouch else null)
}

private val mentionTouch = View.OnTouchListener { view, event ->
    val span = (view as TextView).mentionAt(event.x, event.y) ?: return@OnTouchListener false
    if (event.action == MotionEvent.ACTION_UP) span.onClick(view)
    true
}

private fun TextView.mentionAt(eventX: Float, eventY: Float): MentionSpan? {
    val lines = layout ?: return null
    val x = eventX - totalPaddingLeft + scrollX
    val y = (eventY - totalPaddingTop + scrollY).toInt()
    if (y < 0 || y >= lines.height) return null
    val line = lines.getLineForVertical(y)
    if (x < lines.getLineLeft(line) || x > lines.getLineRight(line)) return null
    val offset = lines.getOffsetForHorizontal(line, x)
    return (text as? Spanned)?.getSpans(offset, offset, MentionSpan::class.java)?.firstOrNull()
}

private class MentionSpan(private val userId: String, private val skipId: String?, private val color: Int) :
    ClickableSpan() {
    override fun onClick(widget: View) {
        if (userId != skipId) Profile.open(widget.context, userId)
    }

    override fun updateDrawState(ds: TextPaint) {
        ds.color = color
    }
}
