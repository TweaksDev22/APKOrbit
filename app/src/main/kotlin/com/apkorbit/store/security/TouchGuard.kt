package com.apkorbit.store.security

import android.view.MotionEvent
import android.widget.Toast
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalContext
import com.apkorbit.store.R

/**
 * Tapjacking guard for buttons that install, approve or remove: a tap that went through another
 * app's window drawn on top of ours (a see-through overlay tricking the user) is refused, the way
 * Android's own install screen does it. On Android 12+ MainActivity also hides such overlays.
 */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.rejectObscuredTouches(): Modifier = composed {
    val context = LocalContext.current
    pointerInteropFilter { event ->
        val obscured = event.flags and (MotionEvent.FLAG_WINDOW_IS_OBSCURED or MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED) != 0
        if (obscured && event.actionMasked == MotionEvent.ACTION_DOWN) {
            Toast.makeText(context, R.string.security_obscured, Toast.LENGTH_LONG).show()
        }
        obscured // true swallows the tap; false lets the button handle it
    }
}
