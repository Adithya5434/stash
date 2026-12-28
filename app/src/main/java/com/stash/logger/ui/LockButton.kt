package com.stash.logger.ui

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/** Locks Stash now; null while no app lock is set. */
val LocalQuickLock = staticCompositionLocalOf<(() -> Unit)?> { null }

/** The padlock in the top right corner of a screen. */
@Composable
fun LockButton() {
    val lock = LocalQuickLock.current ?: return
    IconButton(lock) { Icon(Ic.Lock, "Lock Stash") }
}
