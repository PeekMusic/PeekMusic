package com.metrolist.android.widget

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private const val UNLOCK_RECHECK_INTERVAL_MS = 1_000L
private const val UNLOCK_RECHECK_COUNT = 30

internal fun widgetScreenInteractive(context: Context): Flow<Boolean> =
    callbackFlow {
        val power = requireNotNull(context.getSystemService(PowerManager::class.java))
        val keyguard = requireNotNull(context.getSystemService(KeyguardManager::class.java))

        fun interactive() = power.isInteractive && !keyguard.isKeyguardLocked
        var recheck: Job? = null
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    context: Context,
                    intent: Intent,
                ) {
                    trySend(interactive())
                    // PeekMusic: the keyguard can still report locked when SCREEN_ON or USER_PRESENT arrives, and no
                    // later broadcast corrects it, so widgets stayed paused after unlocking. Check again while the
                    // screen is on and locked.
                    recheck?.cancel()
                    recheck =
                        launch {
                            repeat(UNLOCK_RECHECK_COUNT) {
                                delay(UNLOCK_RECHECK_INTERVAL_MS)
                                val now = interactive()
                                trySend(now)
                                if (now || !power.isInteractive) return@launch
                            }
                        }
                }
            }
        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
            }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        trySend(interactive())
        awaitClose { context.unregisterReceiver(receiver) }
    }.distinctUntilChanged()
