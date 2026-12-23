package com.example.app_blocking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.TaskLockLocalDb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val active = TaskLockLocalDb.getInstance(context).activeFocusDao().getActive()
                if (active != null && active.strictLockActive) {
                    FocusGuardService.start(context, active.taskTitle)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
