package com.example.salim_handson

import android.content.Context
import android.content.res.ColorStateList
import android.util.Log
import android.view.LayoutInflater
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FirebaseFirestoreException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

private var current: Toast? = null

@Suppress("DEPRECATION")
fun Context.showMessage(message: String?, success: Boolean = false, length: Int = Toast.LENGTH_LONG) {
    val themed = ContextThemeWrapper(applicationContext, R.style.Theme_Salim_HandsOn)
    val view = LayoutInflater.from(themed).inflate(R.layout.toast_message, null)
    view.findViewById<TextView>(R.id.txtToastAJS).text = message ?: "Something went wrong"
    val icon = view.findViewById<ImageView>(R.id.imgToastAJS)
    icon.setImageResource(if (success) R.drawable.ic_check else R.drawable.ic_cross)
    val color = if (success) R.color.tt_success else R.color.tt_hibiscus
    icon.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(themed, color))
    ImageViewCompat.setImageTintList(icon, ColorStateList.valueOf(ContextCompat.getColor(themed, R.color.white)))
    current?.cancel()
    current = Toast(applicationContext).apply {
        duration = length
        this.view = view
        show()
    }
}

fun Context.showError(action: String, error: Exception?) {
    Log.w("TripTala", "Couldn't $action", error)
    val denied = (error as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
    if (denied && Session.CURRENT_USER_ID.isEmpty() && this !is SignIn && this !is SignUp) return
    showMessage("Couldn't $action. ${reason(error)}")
}

private fun reason(error: Exception?): String = when (error) {
    is FirebaseNetworkException,
    is UnknownHostException,
    is ConnectException,
    is SocketTimeoutException -> OFFLINE
    is UploadRejected -> "The photo was refused. Try a smaller one."
    is FirebaseTooManyRequestsException -> "Too many tries. Wait a moment."
    is FirebaseAuthWeakPasswordException -> "Use a stronger password."
    is FirebaseAuthInvalidCredentialsException -> "Check your details and try again."
    is FirebaseAuthInvalidUserException -> "This account is unavailable."
    is FirebaseAuthUserCollisionException -> "That email is already in use."
    is FirebaseFirestoreException -> when (error.code) {
        FirebaseFirestoreException.Code.UNAVAILABLE,
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> OFFLINE
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> "You don't have permission."
        FirebaseFirestoreException.Code.NOT_FOUND -> "It may have been deleted."
        FirebaseFirestoreException.Code.UNAUTHENTICATED -> "Please sign in again."
        else -> TRY_AGAIN
    }
    else -> TRY_AGAIN
}

private const val OFFLINE = "Check your internet connection."
private const val TRY_AGAIN = "Please try again."
