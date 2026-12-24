package com.metrolist.shared.peek

import com.metrolist.shared.utils.OsUtil
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.WinNT
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions

/**
 * Ends helper processes together with the app on Windows, even after a crash or a forced close.
 *
 * Windows closes the job's only handle when the app process ends and then terminates every process in the job.
 */
internal object WindowsChildProcesses {
    private const val EXTENDED_LIMIT_INFORMATION_CLASS = 9
    private const val KILL_ON_JOB_CLOSE = 0x2000

    // JOBOBJECT_EXTENDED_LIMIT_INFORMATION on 64-bit Windows, the only kind the app ships for.
    private const val EXTENDED_LIMIT_INFORMATION_SIZE = 144L
    private const val LIMIT_FLAGS_OFFSET = 16L

    @Suppress("ktlint:standard:function-naming")
    private interface JobApi : StdCallLibrary {
        fun CreateJobObject(
            attributes: Pointer?,
            name: String?,
        ): WinNT.HANDLE?

        fun SetInformationJobObject(
            job: WinNT.HANDLE,
            informationClass: Int,
            information: Pointer,
            length: Int,
        ): Boolean

        fun AssignProcessToJobObject(
            job: WinNT.HANDLE,
            process: WinNT.HANDLE,
        ): Boolean
    }

    private val api by lazy { Native.load("kernel32", JobApi::class.java, W32APIOptions.DEFAULT_OPTIONS) }

    // Never closed on purpose: closing it would end the helpers.
    private val job by lazy {
        val handle = checkNotNull(api.CreateJobObject(null, null)) { "CreateJobObject failed: ${Native.getLastError()}" }
        Memory(EXTENDED_LIMIT_INFORMATION_SIZE).use { limits ->
            limits.clear()
            limits.setInt(LIMIT_FLAGS_OFFSET, KILL_ON_JOB_CLOSE)
            check(api.SetInformationJobObject(handle, EXTENDED_LIMIT_INFORMATION_CLASS, limits, limits.size().toInt())) {
                "SetInformationJobObject failed: ${Native.getLastError()}"
            }
        }
        handle
    }

    /** Does nothing on other systems. A failure leaves [process] running as before. */
    fun endWithApp(process: Process): Result<Unit> =
        runCatching {
            if (!OsUtil.isWindows) return@runCatching
            val access = WinNT.PROCESS_SET_QUOTA or WinNT.PROCESS_TERMINATE
            val handle =
                checkNotNull(Kernel32.INSTANCE.OpenProcess(access, false, process.pid().toInt())) {
                    "OpenProcess failed: ${Native.getLastError()}"
                }
            try {
                check(api.AssignProcessToJobObject(job, handle)) { "AssignProcessToJobObject failed: ${Native.getLastError()}" }
            } finally {
                Kernel32.INSTANCE.CloseHandle(handle)
            }
        }
}
